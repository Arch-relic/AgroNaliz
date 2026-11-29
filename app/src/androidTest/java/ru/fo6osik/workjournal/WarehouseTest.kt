package ru.fo6osik.workjournal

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
class WarehouseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun guard() {
        check(context.packageName == "ru.fo6osik.workjournal.debugtest")
        check(android.os.Build.HARDWARE in setOf("ranchu", "goldfish"))
    }

    @Test fun migration25To26KeepsFieldsAndPersistsWarehouses() = runBlocking(Dispatchers.IO) {
        val name = "synthetic-warehouse-" + UUID.randomUUID()
        val before = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            val id = before.fieldDao().insert(FieldEntity(name = "retain", areaHa = 5.0)).toInt()
            before.close()
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("DROP TABLE warehouses")
                it.version = 25
            }
            val migrated = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(DatabaseProvider.MIGRATION_25_26).build()
            val item = Warehouse(name = "Склад", status = WarehouseRules.MAIN, resources = 5)
            try {
                assertEquals(26, migrated.openHelper.readableDatabase.version)
                assertEquals("retain", migrated.fieldDao().getById(id)?.name)
                assertTrue(migrated.warehouseDao().all().isEmpty())
                migrated.warehouseDao().insert(item)
            } finally { migrated.close() }
            val reopened = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            try {
                assertEquals(listOf(item), reopened.warehouseDao().all())
                val updated = item.copy(name = "Резерв", status = WarehouseRules.RESERVE, resources = 31)
                assertEquals(1, reopened.warehouseDao().update(updated))
                assertEquals(listOf(updated), reopened.warehouseDao().all())
                assertEquals(1, reopened.warehouseDao().delete(item.uid))
                assertTrue(reopened.warehouseDao().all().isEmpty())
            } finally { reopened.close() }
        } finally { before.close(); context.deleteDatabase(name) }
    }

    @Test fun backupRestoreMergeAndRejectInvalidData() = runBlocking(Dispatchers.IO) {
        val source = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val target = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val item = Warehouse(name = "Урожай", status = WarehouseRules.MAIN, resources = 1)
            source.warehouseDao().insert(item)
            val uri = PrivateTestBackups.createDestination(context)
            assertTrue(DatabaseBackupManager.exportBackup(context, uri, source).isSuccess)
            assertTrue(DatabaseBackupManager.importBackup(context, uri, target).isSuccess)
            assertEquals(listOf(item), target.warehouseDao().all())
            val local = item.copy(name = "Местное название")
            target.warehouseDao().update(local)
            repeat(2) { assertTrue(DataImportManager.importData(context, uri, target).isSuccess) }
            assertEquals(listOf(local), target.warehouseDao().all())
            val json = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { JSONObject(it.readText()) }
            val legacy = JSONObject(json.toString()).put("databaseVersion", 25)
            legacy.getJSONObject("tables").remove("warehouses")
            context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(legacy.toString()) }
            assertTrue(DataImportManager.importData(context, uri, target).isSuccess)
            assertEquals(listOf(local), target.warehouseDao().all())
            assertTrue(DatabaseBackupManager.importBackup(context, uri, target).isSuccess)
            assertTrue(target.warehouseDao().all().isEmpty())
            target.warehouseDao().insert(local)
            json.getJSONObject("tables").getJSONArray("warehouses").getJSONObject(0).put("resources", 32)
            context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(json.toString()) }
            assertTrue(DatabaseBackupManager.importBackup(context, uri, target).isFailure)
            assertTrue(DataImportManager.importData(context, uri, target).isFailure)
            assertEquals(listOf(local), target.warehouseDao().all())
        } finally { source.close(); target.close() }
    }
}
