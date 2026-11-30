package com.lcdcode.moodcairns.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.lcdcode.moodcairns.data.db.Seed
import com.lcdcode.moodcairns.data.entity.Scale
import kotlinx.coroutines.flow.Flow

object ScaleSql {
    /** Per used scale: how many entries record it and the extremes of their values. */
    const val USAGE_STATS =
        "SELECT scaleId, COUNT(DISTINCT entryId) AS entryCount, " +
            "MIN(value) AS minValue, MAX(value) AS maxValue " +
            "FROM entry_value GROUP BY scaleId"
}

/** A row of [ScaleSql.USAGE_STATS]. */
data class ScaleUsageRow(
    val scaleId: Long,
    val entryCount: Int,
    val minValue: Float,
    val maxValue: Float,
)

@Dao
interface ScaleDao {
    @Query("SELECT * FROM scale ORDER BY archived, sortOrder, name")
    fun observeAll(): Flow<List<Scale>>

    @Query("SELECT * FROM scale ORDER BY archived, sortOrder, name")
    suspend fun all(): List<Scale>

    @Query(ScaleSql.USAGE_STATS)
    suspend fun usageStats(): List<ScaleUsageRow>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(scale: Scale): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(scales: List<Scale>): List<Long>

    @Update
    suspend fun update(scale: Scale)

    @Query("SELECT COUNT(DISTINCT entryId) FROM entry_value WHERE scaleId = :id")
    suspend fun countEntriesUsing(id: Long): Int

    @Query("DELETE FROM scale WHERE id = :id")
    suspend fun deleteScaleRow(id: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM scale")
    suspend fun maxSortOrder(): Int

    /**
     * Appends the built-in Sleep scale for paths that rebuild the scale table from rows
     * predating it (legacy migration, backup restore). Skipped on a name clash.
     */
    @Transaction
    suspend fun insertSleepScaleIfMissing() {
        insertAllIgnore(listOf(Seed.sleepScale.copy(sortOrder = maxSortOrder() + 1)))
    }

}
