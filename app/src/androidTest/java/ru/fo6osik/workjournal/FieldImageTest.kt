package ru.fo6osik.workjournal

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FieldImageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun guard() {
        check(context.packageName == "ru.fo6osik.workjournal.debugtest")
        check(android.os.Build.HARDWARE in setOf("ranchu", "goldfish"))
    }

    private fun image(color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return try { FieldImageCodec.encodeSquare(bitmap, false) } finally { bitmap.recycle() }
    }

    private inline fun <T> withDb(block: (AppDatabase) -> T): T {
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        return try { block(database) } finally { database.close() }
    }
    private fun read(uri: Uri) = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { JSONObject(it.readText()) }
    private fun write(uri: Uri, json: JSONObject) =
        context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(json.toString()) }

    @Test fun squareFitCropAndValidation() {
        val source = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.GREEN)
        try {
            for (crop in listOf(false, true)) {
                val bytes = FieldImageCodec.encodeSquare(source, crop)
                FieldImageCodec.requireValid(bytes)
                val square = FieldImageCodec.decodeStored(bytes, false)!!
                try {
                    assertEquals(if (crop) 60 else 120, square.width)
                    assertEquals(square.width, square.height)
                    assertTrue(Color.green(square.getPixel(square.width / 2, square.height / 2)) > 180)
                    assertEquals(crop, Color.green(square.getPixel(square.width / 2, 1)) > 180)
                } finally { square.recycle() }
            }
        } finally { source.recycle() }
        assertTrue(runCatching { FieldImageCodec.requireValid(byteArrayOf(1,2,3)) }.isFailure)
    }

    @Test fun migration24To25PreservesFieldsAndCascade() = runBlocking(Dispatchers.IO) {
        val name = "synthetic-field-image-" + UUID.randomUUID()
        val file = context.getDatabasePath(name)
        val before = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            val id = before.fieldDao().insert(FieldEntity(name = "synthetic", areaHa = 10.0, note = "retain")).toInt()
            before.close()
            // Synthetic Room24 schema: only the new table is removed; old columns are unchanged.
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("DROP TABLE field_images")
                it.execSQL("DROP TABLE warehouses")
                it.version = 24
            }
            val migrated = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(DatabaseProvider.MIGRATION_24_25, DatabaseProvider.MIGRATION_25_26).build()
            try {
                assertEquals(26, migrated.openHelper.readableDatabase.version)
                assertEquals("retain", migrated.fieldDao().getById(id)?.note)
                assertNull(migrated.fieldImageDao().get(id))
                val jpeg = image(Color.GREEN)
                migrated.fieldImageDao().save(FieldImage(id, jpeg))
                assertArrayEquals(jpeg, migrated.fieldImageDao().get(id))
                migrated.fieldDao().deleteById(id)
                assertNull(migrated.fieldImageDao().get(id))
            } finally { migrated.close() }
        } finally { before.close(); context.deleteDatabase(name) }
    }

    @Test fun backupRestoreAndMergeRemapImageAndPreserveExisting() = runBlocking(Dispatchers.IO) {
        withDb { source -> withDb { restored -> withDb { merged ->
            val id = source.fieldDao().insert(FieldEntity(name = "synthetic image", areaHa = null)).toInt()
            val jpeg = image(Color.GREEN)
            source.fieldImageDao().save(FieldImage(id, jpeg))
            val uri = PrivateTestBackups.createDestination(context)
            val result = DatabaseBackupManager.exportBackup(context, uri, source)
            assertTrue(result.exceptionOrNull()?.stackTraceToString(), result.isSuccess)
            assertTrue(DatabaseBackupManager.importBackup(context, uri, restored).isSuccess)
            assertArrayEquals(jpeg, restored.fieldImageDao().get(id))
            val unrelated = merged.fieldDao().insert(FieldEntity(name = "unrelated", areaHa = 1.0)).toInt()
            val local = image(Color.RED)
            merged.fieldImageDao().save(FieldImage(unrelated, local))
            val imported = DataImportManager.importData(context, uri, merged)
            assertTrue(imported.exceptionOrNull()?.stackTraceToString(), imported.isSuccess)
            val newId = merged.fieldDao().getAllFields().single { it.name == "synthetic image" }.id
            assertNotEquals(unrelated, newId)
            assertArrayEquals(jpeg, merged.fieldImageDao().get(newId))
            assertArrayEquals(local, merged.fieldImageDao().get(unrelated))
            merged.fieldImageDao().save(FieldImage(newId, local))
            assertTrue(DataImportManager.importData(context, uri, merged).isSuccess)
            assertArrayEquals(local, merged.fieldImageDao().get(newId))
            val json = read(uri)
            json.put("databaseVersion", 24)
            json.getJSONObject("tables").remove("field_images")
            json.getJSONObject("tables").remove("warehouses")
            write(uri, json)
            assertTrue(DatabaseBackupManager.importBackup(context, uri, restored).isSuccess)
            assertNull(restored.fieldImageDao().get(id))
            assertEquals("synthetic image", restored.fieldDao().getById(id)?.name)
            assertTrue(DataImportManager.importData(context, uri, merged).isSuccess)
            assertArrayEquals(local, merged.fieldImageDao().get(newId))
        } } }
    }

    @Test fun invalidPhotoRejectsRestoreAndMergeBeforeWrites() = runBlocking(Dispatchers.IO) {
        withDb { source -> withDb { target ->
            val id = source.fieldDao().insert(FieldEntity(name = "synthetic image", areaHa = 10.0)).toInt()
            source.fieldImageDao().save(FieldImage(id, image(Color.GREEN)))
            val retained = target.fieldDao().insert(FieldEntity(name = "retained", areaHa = 2.0)).toInt()
            val jpeg = image(Color.RED)
            target.fieldImageDao().save(FieldImage(retained, jpeg))
            val uri = PrivateTestBackups.createDestination(context)
            assertTrue(DatabaseBackupManager.exportBackup(context, uri, source).isSuccess)
            val json = read(uri)
            json.getJSONObject("tables").getJSONArray("field_images").getJSONObject(0).put("fieldId", 999999)
            write(uri, json)
            assertTrue(DatabaseBackupManager.importBackup(context, uri, target).isFailure)
            assertTrue(DataImportManager.importData(context, uri, target).isFailure)
            assertEquals("retained", target.fieldDao().getById(retained)?.name)
            assertArrayEquals(jpeg, target.fieldImageDao().get(retained))
        } }
    }
}
