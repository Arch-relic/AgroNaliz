package ru.fo6osik.workjournal

import android.util.Base64
import org.json.JSONObject

/** Validate photo rows, including rows a merge would skip, before changing any data. */
internal object FieldImageBackup {
    fun read(tables: JSONObject, version: Int): Map<Long, ByteArray> {
        if (version < 25) {
            require(!tables.has("field_images")) { "Неожиданные изображения в старой резервной копии" }
            return emptyMap()
        }
        val fields = tables.getJSONArray("fields")
        val ids = mutableSetOf<Long>()
        for (i in 0 until fields.length()) {
            val id = fields.getJSONObject(i).getLong("id")
            require(id > 0 && ids.add(id)) { "Повторяющийся ID поля" }
        }
        val rows = tables.getJSONArray("field_images")
        val result = mutableMapOf<Long, ByteArray>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            require(row.keys().asSequence().toSet() == setOf("fieldId", "jpeg")) { "Неверная структура изображения поля" }
            val value = row.get("fieldId")
            require(value is Number && value.toDouble() == value.toLong().toDouble()) { "Неверный ID изображения" }
            val id = value.toLong()
            require(id in ids && !result.containsKey(id)) { "Изображение без поля или повтор изображения" }
            val blob = row.getJSONObject("jpeg")
            require(blob.keys().asSequence().toSet() == setOf("__type", "value") && blob.getString("__type") == "blob")
            val encoded = blob.getString("value")
            require(encoded.length <= ((FieldImageCodec.MAX_BYTES + 2) / 3) * 4) { "Слишком большое изображение поля" }
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            FieldImageCodec.requireValid(bytes)
            result[id] = bytes
        }
        return result
    }
}
