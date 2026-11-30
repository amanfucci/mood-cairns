package com.lcdcode.moodcairns.data.assessment

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lcdcode.moodcairns.data.entity.Tag
import com.lcdcode.moodcairns.questionnaire.Pattern
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "instrument_definition",
    indices = [Index(value = ["instrumentId", "definitionVersion", "scoringVersion", "locale", "translationVersion"], unique = true)],
)
data class DefinitionRow(
    @PrimaryKey val hash: String,
    val instrumentId: String,
    val definitionVersion: String,
    val scoringVersion: String,
    val locale: String,
    val translationVersion: String,
    val snapshot: String,
)

@Serializable
@Entity(tableName = "instrument_preference")
data class InstrumentPreference(
    @PrimaryKey val instrumentId: String,
    val enabled: Boolean,
    val showPattern: Boolean,
    val reminders: Boolean,
    val localDefinitionHash: String? = null,
    val quietStartMinute: Int? = null,
    val quietEndMinute: Int? = null,
)

@Serializable
@Entity(tableName = "assessment_schedule", indices = [Index("instrumentId")])
data class AssessmentSchedule(
    @PrimaryKey val id: String,
    val instrumentId: String,
    val revision: Int,
    val enabled: Boolean,
    val days: Int,
    val startMinute: Int,
    val endMinute: Int,
    val randomize: Boolean,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
)

@Serializable
enum class OccurrenceStatus { PLANNED, FIRED, COMPLETED, SKIPPED, EXPIRED, CANCELLED }

@Serializable
@Entity(
    tableName = "prompt_occurrence",
    foreignKeys = [ForeignKey(entity = AssessmentSchedule::class, parentColumns = ["id"], childColumns = ["scheduleId"])],
    indices = [Index(value = ["scheduleId", "revision", "protocolDay"], unique = true), Index("fireAt", "status")],
)
data class PromptOccurrence(
    @PrimaryKey val id: String,
    val scheduleId: String,
    val revision: Int,
    val protocolDay: String,
    val zone: String,
    val windowStart: Long,
    val windowEnd: Long,
    val fireAt: Long,
    val status: OccurrenceStatus,
)

@Serializable
enum class SessionStatus { DRAFT, COMPLETE, PARTIAL }

@Serializable
enum class SessionSource { MANUAL, SCHEDULED, IMPORT }

@Serializable
@Entity(
    tableName = "assessment_session",
    foreignKeys = [
        ForeignKey(entity = DefinitionRow::class, parentColumns = ["hash"], childColumns = ["definitionHash"]),
        ForeignKey(entity = PromptOccurrence::class, parentColumns = ["id"], childColumns = ["occurrenceId"]),
    ],
    indices = [
        Index(value = ["occurrenceId"], unique = true),
        Index("definitionHash", "referenceAt"), Index("localDate"),
    ],
)
data class AssessmentSession(
    @PrimaryKey val id: String,
    val definitionHash: String,
    val createdAt: Long,
    val referenceAt: Long,
    val startedAt: Long = createdAt,
    val completedAt: Long? = null,
    val completionZone: String? = null,
    val completionOffsetSeconds: Int? = null,
    val completionLocalDate: String? = null,
    val zone: String,
    val offsetSeconds: Int,
    val localDate: String,
    val recallStart: Long?,
    val recallEnd: Long?,
    val occurrenceId: String?,
    val source: SessionSource,
    val originalSource: SessionSource? = null,
    val status: SessionStatus = SessionStatus.DRAFT,
    val referenceConfirmed: Boolean = false,
    val revision: Int = 1,
    val note: String? = null,
    val pattern: Pattern? = null,
    val revisionTrail: String? = null,
)

@Serializable
@Entity(
    tableName = "assessment_answer", primaryKeys = ["sessionId", "itemId"],
    foreignKeys = [ForeignKey(entity = AssessmentSession::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
data class AssessmentAnswer(val sessionId: String, val itemId: String, val value: Int?, val editedAt: Long)

@Serializable
@Entity(
    tableName = "assessment_score", primaryKeys = ["sessionId", "scoringVersion", "metricId"],
    foreignKeys = [ForeignKey(entity = AssessmentSession::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
data class AssessmentScore(
    val sessionId: String,
    val scoringVersion: String,
    val metricId: String,
    val definitionHash: String,
    val value: Double?,
    val min: Double,
    val max: Double,
)

@Serializable
@Entity(
    tableName = "assessment_tag", primaryKeys = ["sessionId", "tagId"],
    foreignKeys = [
        ForeignKey(entity = AssessmentSession::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Tag::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tagId")],
)
data class AssessmentTag(val sessionId: String, val tagId: Long)

@Serializable
internal data class PreviousAssessmentRevision(
    val revision: Int,
    val replacedAt: Long,
    val answers: List<AssessmentAnswer>,
    val scores: List<AssessmentScore>,
    val status: SessionStatus,
    val pattern: Pattern?,
)
