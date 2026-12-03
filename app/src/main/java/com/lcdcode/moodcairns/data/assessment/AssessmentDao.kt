package com.lcdcode.moodcairns.data.assessment

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AssessmentDao {
    @Query("DELETE FROM instrument_definition WHERE hash = :hash") suspend fun deleteDefinition(hash: String)
    @Query("SELECT COUNT(*) FROM assessment_session WHERE definitionHash = :hash") suspend fun definitionUseCount(hash: String): Int
    @Query("DELETE FROM instrument_preference WHERE instrumentId = :id") suspend fun deletePreference(id: String)
    @Query("SELECT * FROM instrument_definition") suspend fun definitions(): List<DefinitionRow>
    @Query("SELECT * FROM instrument_definition WHERE hash = :hash") suspend fun definition(hash: String): DefinitionRow?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertDefinition(row: DefinitionRow)

    @Query("SELECT * FROM assessment_session ORDER BY referenceAt DESC, id") fun observeSessions(): Flow<List<AssessmentSession>>
    @Query("SELECT * FROM assessment_session ORDER BY id") suspend fun sessions(): List<AssessmentSession>
    @Query("SELECT * FROM assessment_session WHERE id = :id") fun observeSession(id: String): Flow<AssessmentSession?>
    @Query("SELECT * FROM assessment_session WHERE id = :id") suspend fun session(id: String): AssessmentSession?
    @Query("SELECT * FROM assessment_session WHERE occurrenceId = :id") suspend fun forOccurrence(id: String): AssessmentSession?
    @Insert suspend fun insertSession(row: AssessmentSession)
    @Update suspend fun updateSession(row: AssessmentSession)
    @Query("DELETE FROM assessment_session WHERE id = :id") suspend fun deleteSession(id: String)

    @Query("SELECT * FROM assessment_answer ORDER BY sessionId, itemId") suspend fun answers(): List<AssessmentAnswer>
    @Query("SELECT * FROM assessment_answer WHERE sessionId = :id") suspend fun answers(id: String): List<AssessmentAnswer>
    @Query("SELECT * FROM assessment_answer WHERE sessionId = :id") fun observeAnswers(id: String): Flow<List<AssessmentAnswer>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveAnswer(row: AssessmentAnswer)
    @Query("DELETE FROM assessment_answer WHERE sessionId = :id") suspend fun clearAnswers(id: String)

    @Query("SELECT * FROM assessment_score WHERE sessionId = :id ORDER BY metricId") suspend fun scores(id: String): List<AssessmentScore>
    @Query("DELETE FROM assessment_score WHERE sessionId = :id") suspend fun clearScores(id: String)
    @Query("SELECT * FROM assessment_score ORDER BY sessionId, metricId") suspend fun scores(): List<AssessmentScore>
    @Query("SELECT * FROM assessment_score") fun observeScores(): Flow<List<AssessmentScore>>
    @Insert suspend fun insertScores(rows: List<AssessmentScore>)

    @Query("SELECT * FROM assessment_tag ORDER BY sessionId, tagId") suspend fun tags(): List<AssessmentTag>
    @Query("SELECT * FROM assessment_tag") fun observeTags(): Flow<List<AssessmentTag>>
    @Query("DELETE FROM assessment_tag WHERE sessionId = :id") suspend fun clearTags(id: String)
    @Insert suspend fun insertTags(rows: List<AssessmentTag>)

    @Query("SELECT * FROM instrument_preference") suspend fun preferences(): List<InstrumentPreference>
    @Query("SELECT * FROM instrument_preference") fun observePreferences(): Flow<List<InstrumentPreference>>
    @Query("SELECT * FROM instrument_preference WHERE instrumentId = :id") suspend fun preference(id: String): InstrumentPreference?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun savePreference(row: InstrumentPreference)

    @Query("SELECT * FROM assessment_schedule") suspend fun schedules(): List<AssessmentSchedule>
    @Query("SELECT * FROM assessment_schedule") fun observeSchedules(): Flow<List<AssessmentSchedule>>
    @Query("SELECT * FROM assessment_schedule WHERE id = :id") suspend fun schedule(id: String): AssessmentSchedule?
    @Insert suspend fun insertSchedule(row: AssessmentSchedule)
    @Update suspend fun updateSchedule(row: AssessmentSchedule)

    @Query("SELECT * FROM prompt_occurrence ORDER BY fireAt, id") suspend fun occurrences(): List<PromptOccurrence>
    @Query("SELECT * FROM prompt_occurrence ORDER BY fireAt, id") fun observeOccurrences(): Flow<List<PromptOccurrence>>
    @Query("SELECT * FROM prompt_occurrence WHERE id = :id") suspend fun occurrence(id: String): PromptOccurrence?
    @Insert suspend fun insertOccurrence(row: PromptOccurrence)
    @Update suspend fun updateOccurrence(row: PromptOccurrence)

    @Query("""
        UPDATE prompt_occurrence SET status = 'CANCELLED'
        WHERE scheduleId = :scheduleId AND status IN ('PLANNED', 'FIRED') AND windowEnd > :now
    """)
    suspend fun cancelUnfinishedOccurrences(scheduleId: String, now: Long)
}
