package com.lcdcode.moodcairns.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.lcdcode.moodcairns.data.assessment.AssessmentAnswer
import com.lcdcode.moodcairns.data.assessment.AssessmentScore
import com.lcdcode.moodcairns.data.assessment.AssessmentSession
import com.lcdcode.moodcairns.data.assessment.DefinitionRow
import com.lcdcode.moodcairns.data.assessment.SessionStatus
import com.lcdcode.moodcairns.data.db.MoodDatabaseHolder
import com.lcdcode.moodcairns.security.LockRepository
import com.lcdcode.moodcairns.questionnaire.FrozenInstrument
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.Writer
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class ResearchRecord(
    val instrumentId: String,
    val definitionVersion: String,
    val scoringVersion: String,
    val locale: String,
    val translationVersion: String,
    val session: AssessmentSession,
    val answers: List<AssessmentAnswer>,
    val scores: List<AssessmentScore>,
    val protocolDay: String?,
    val tagIds: List<Long>,
)

class AssessmentResearchExport @Inject constructor(
    @ApplicationContext private val context: Context,
    private val holder: MoodDatabaseHolder,
    private val lock: LockRepository,
) {
    private val exportJson = Json { encodeDefaults = true }
    suspend fun readLocalPack(uri: Uri): FrozenInstrument = withContext(Dispatchers.IO) {
        val input = checkNotNull(context.contentResolver.openInputStream(uri))
        val bytes = LimitedInputStream(input, FrozenInstrument.MAX_BYTES.toLong()) {
            ImportError.Malformed(MalformedReason.CONTENTS_INVALID)
        }.use { it.readBytes() }
        val raw = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        FrozenInstrument.read(raw)
    }

    suspend fun write(uri: Uri, csv: Boolean, id: String? = null) = withContext(Dispatchers.IO) {
        check(lock.allowUnsafeExports)
        val database = holder.database()
        val records = database.withTransaction {
            val dao = database.assessmentDao()
            val definitions = dao.definitions().associateBy(DefinitionRow::hash)
            val answers = dao.answers().groupBy(AssessmentAnswer::sessionId)
            val scores = dao.scores().groupBy(AssessmentScore::sessionId)
            val tags = dao.tags().groupBy { it.sessionId }
            val occurrences = dao.occurrences().associateBy { it.id }
            dao.sessions().filter { it.status != SessionStatus.DRAFT && (id == null || it.id == id) }.map { row ->
                val definition = definitions.getValue(row.definitionHash)
                ResearchRecord(definition.instrumentId, definition.definitionVersion, definition.scoringVersion,
                    definition.locale, definition.translationVersion, row, answers[row.id].orEmpty(),
                    scores[row.id].orEmpty(), row.occurrenceId?.let { occurrences[it]?.protocolDay },
                    tags[row.id].orEmpty().map { it.tagId })
            }
        }
        val stream = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
            if (csv) writer.writeAssessmentCsv(records)
            else writer.write(exportJson.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(ResearchRecord.serializer()), records,
            ))
        }
    }
}

private fun Writer.writeAssessmentCsv(records: List<ResearchRecord>) {
    write("session_id,instrument,definition_version,scoring_version,locale,translation_version,definition_hash," +
        "created_utc,started_utc,reference_utc,completed_utc,zone,reference_offset_seconds,local_date,completion_zone,completion_offset_seconds,completion_local_date,recall_start_utc,recall_end_utc," +
        "source,original_source,occurrence_id,protocol_day,status,late_reference,revision,note,tag_ids,kind,item_or_metric,value,lower,upper\r\n")
    for (record in records) {
        val session = record.session
        val prefix = listOf(session.id, record.instrumentId, record.definitionVersion, record.scoringVersion,
            record.locale, record.translationVersion, session.definitionHash,
            Instant.ofEpochMilli(session.createdAt), Instant.ofEpochMilli(session.startedAt), Instant.ofEpochMilli(session.referenceAt),
            session.completedAt?.let(Instant::ofEpochMilli), session.zone, session.offsetSeconds, session.localDate,
            session.completionZone, session.completionOffsetSeconds, session.completionLocalDate,
            session.recallStart?.let(Instant::ofEpochMilli), session.recallEnd?.let(Instant::ofEpochMilli),
            session.source, session.originalSource, session.occurrenceId, record.protocolDay, session.status,
            session.referenceConfirmed, session.revision, session.note, record.tagIds.joinToString("|"))
        fun row(values: List<Any?>) {
            write((prefix + values).joinToString(",") { value ->
                assessmentCsvCell(value?.toString().orEmpty(), value is Number)
            })
            write("\r\n")
        }
        for (answer in record.answers) row(listOf(if (answer.value == null) "skipped" else "answer", answer.itemId, answer.value, null, null))
        for (score in record.scores) row(listOf("score", score.metricId, score.value, score.min, score.max))
        if (session.pattern != null) row(listOf("pattern", "iss_bauer_2000", session.pattern, null, null))
    }
}

internal fun assessmentCsvCell(value: String, numeric: Boolean = false): String {
    val first = value.trimStart().firstOrNull()
    val safe = if (!numeric && (first in listOf('=', '+', '-', '@') ||
            value.firstOrNull() in listOf('\t', '\r', '\n'))) "'$value" else value
    return "\"" + safe.replace("\"", "\"\"") + "\""
}
