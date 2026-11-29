package ru.fo6osik.workjournal

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONObject

/** Stable warehouse UIDs avoid overwriting unrelated data during backup merge. */
internal object WarehouseBackup {
    fun read(tables: JSONObject, version: Int): List<Warehouse> {
        if (version < 26) {
            require(!tables.has("warehouses")) { "Неожиданная таблица складов" }
            return emptyList()
        }
        val rows = tables.getJSONArray("warehouses")
        val seen = mutableSetOf<String>()
        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            require(row.keys().asSequence().toSet() == setOf("uid", "name", "status", "resources", "createdAt"))
            val uid = row.get("uid")
            val name = row.get("name")
            val status = row.get("status")
            val resources = row.get("resources")
            val createdAt = row.get("createdAt")
            require(uid is String && name is String && status is String)
            require(resources is Number && resources.toDouble() in 0.0..31.0 && resources.toDouble() == resources.toInt().toDouble())
            require(createdAt is Int || createdAt is Long)
            Warehouse(uid, name, status, resources.toInt(), (createdAt as Number).toLong()).also {
                WarehouseRules.validate(it)
                require(seen.add(it.uid)) { "Повторяющийся склад" }
            }
        }
    }

    fun merge(database: SupportSQLiteDatabase, item: Warehouse): Boolean {
        database.query("SELECT 1 FROM warehouses WHERE uid = ?", arrayOf<Any>(item.uid)).use {
            if (it.moveToFirst()) return false
        }
        val values = ContentValues().apply {
            put("uid", item.uid)
            put("name", item.name)
            put("status", item.status)
            put("resources", item.resources)
            put("createdAt", item.createdAt)
        }
        check(database.insert("warehouses", SQLiteDatabase.CONFLICT_ABORT, values) != -1L)
        return true
    }
}
