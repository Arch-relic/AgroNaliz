package ru.fo6osik.workjournal

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import java.util.UUID

@Entity(tableName = "warehouses")
data class Warehouse(
    @PrimaryKey val uid: String = UUID.randomUUID().toString(),
    val name: String,
    val status: String,
    val resources: Int,
    val createdAt: Long = System.currentTimeMillis()
)

object WarehouseRules {
    const val MAIN = "MAIN"
    const val RESERVE = "RESERVE"
    const val RESOURCE_MASK = 31
    const val MAX_NAME = 100
    fun columns(count: Int): Int = if (count > 4) 2 else 1
    fun validate(item: Warehouse) {
        require(runCatching { UUID.fromString(item.uid).toString() == item.uid }.getOrDefault(false))
        require(item.name.isNotBlank() && item.name == item.name.trim() && item.name.length <= MAX_NAME)
        require(item.status == MAIN || item.status == RESERVE)
        require(item.resources in 0..RESOURCE_MASK && item.createdAt >= 0)
    }
}

@Dao
interface WarehouseDao {
    @Query("SELECT * FROM warehouses ORDER BY createdAt, uid")
    suspend fun all(): List<Warehouse>

    @Insert
    suspend fun insert(item: Warehouse)

    @Update
    suspend fun update(item: Warehouse): Int

    @Query("DELETE FROM warehouses WHERE uid = :uid")
    suspend fun delete(uid: String): Int
}
