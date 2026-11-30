package com.lcdcode.moodcairns.data.abc

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import java.util.UUID

/** Stable keys for the picker. Display names are resolved from app resources. */
enum class AbcEmotion {
    JOY, CALM, RELIEF, HOPE, SADNESS, LONELINESS, FEAR, ANXIETY,
    ANGER, FRUSTRATION, SHAME, GUILT, JEALOUSY, DISGUST, SURPRISE,
}

@Entity(tableName = "abc_entry", indices = [Index("createdAt")])
@Serializable
data class AbcEntry(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val activation: String = "",
    val thought: String = "",
    val emotionKeys: String = "",
    val otherEmotion: String = "",
    val consequence: String = "",
    val thoughtEmotionLink: String = "",
    val supportingEvidence: String = "",
    val conflictingEvidence: String = "",
    val balancedResponse: String = "",
) {
    val emotions: Set<AbcEmotion>
        get() {
            val keys = emotionKeys.split(',')
            return AbcEmotion.entries.filterTo(linkedSetOf()) { it.name in keys }
        }

    fun toggle(emotion: AbcEmotion): AbcEntry {
        val selected = emotions
        val updated = if (emotion in selected) selected - emotion else selected + emotion
        return copy(emotionKeys = AbcEmotion.entries.filter { it in updated }.joinToString(",") { it.name })
    }

    private fun notes() = listOf(
        activation, thought, consequence, thoughtEmotionLink,
        supportingEvidence, conflictingEvidence, balancedResponse,
    )

    fun hasContent(): Boolean =
        emotionKeys.isNotEmpty() || otherEmotion.isNotBlank() || notes().any(String::isNotBlank)

    fun validate() {
        require(UUID.fromString(id).toString() == id && createdAt > 0)
        require(hasContent() && notes().all { it.length <= NOTE_LIMIT } && otherEmotion.length <= EMOTION_LIMIT)
        require(emotionKeys == emotions.joinToString(",") { it.name })
    }

    companion object {
        const val NOTE_LIMIT = 2_000
        const val EMOTION_LIMIT = 120
    }
}

@Dao
interface AbcEntryDao {
    @Query("SELECT * FROM abc_entry ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<AbcEntry>>

    @Query("SELECT * FROM abc_entry ORDER BY createdAt DESC, id DESC")
    suspend fun all(): List<AbcEntry>

    @Query("SELECT * FROM abc_entry WHERE id = :id")
    suspend fun find(id: String): AbcEntry?

    @Insert
    suspend fun insert(entry: AbcEntry)

    @Insert
    suspend fun insertAll(entries: List<AbcEntry>)

    @Update
    suspend fun update(entry: AbcEntry): Int

    @Query("DELETE FROM abc_entry WHERE id = :id")
    suspend fun delete(id: String)
}
