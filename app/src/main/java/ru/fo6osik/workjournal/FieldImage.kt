package ru.fo6osik.workjournal

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** Small private JPEG, linked by a foreign key; never depends on a gallery URI. */
@Entity(tableName = "field_images", foreignKeys = [
    ForeignKey(entity = FieldEntity::class, parentColumns = ["id"],
        childColumns = ["fieldId"], onDelete = ForeignKey.CASCADE)
])
data class FieldImage(@PrimaryKey val fieldId: Int, val jpeg: ByteArray)

@Dao
interface FieldImageDao {
    @Query("SELECT fieldId FROM field_images")
    suspend fun fieldIds(): List<Int>

    @Query("SELECT jpeg FROM field_images WHERE fieldId = :fieldId")
    suspend fun get(fieldId: Int): ByteArray?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(image: FieldImage)

    @Query("DELETE FROM field_images WHERE fieldId = :fieldId")
    suspend fun delete(fieldId: Int)
}
