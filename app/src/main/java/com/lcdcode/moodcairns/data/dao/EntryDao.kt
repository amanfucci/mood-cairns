package com.lcdcode.moodcairns.data.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.lcdcode.moodcairns.data.entity.Entry
import com.lcdcode.moodcairns.data.entity.EntryTag
import com.lcdcode.moodcairns.data.entity.EntryValue
import com.lcdcode.moodcairns.data.entity.Tag
import kotlinx.coroutines.flow.Flow

data class EntryWithValues(
    @Embedded val entry: Entry,
    @Relation(parentColumn = "id", entityColumn = "entryId")
    val values: List<EntryValue>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(EntryTag::class, parentColumn = "entryId", entityColumn = "tagId"),
    )
    val tags: List<Tag> = emptyList(),
)

@Dao
interface EntryDao {

    @Transaction
    @Query("SELECT * FROM entry ORDER BY recordedAt DESC")
    fun observeAll(): Flow<List<EntryWithValues>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(entry: Entry): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertValues(values: List<EntryValue>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntryTags(links: List<EntryTag>)

}
