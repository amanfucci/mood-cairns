package com.lcdcode.moodcairns.backup

import com.lcdcode.moodcairns.data.assessment.*
import com.lcdcode.moodcairns.questionnaire.FrozenInstrument
import com.lcdcode.moodcairns.questionnaire.Recall
import com.lcdcode.moodcairns.questionnaire.ReleaseStatus
import com.lcdcode.moodcairns.questionnaire.Scoring
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class AssessmentBackup(
    val definitions: List<DefinitionRow> = emptyList(),
    val preferences: List<InstrumentPreference> = emptyList(),
    val schedules: List<AssessmentSchedule> = emptyList(),
    val occurrences: List<PromptOccurrence> = emptyList(),
    val sessions: List<AssessmentSession> = emptyList(),
    val answers: List<AssessmentAnswer> = emptyList(),
    val scores: List<AssessmentScore> = emptyList(),
    val tags: List<AssessmentTag> = emptyList(),
) {
    internal fun validate(tagIds: Set<Long>) {
        val frozen = definitions.uniqueBy { it.hash }.mapValues { (_, row) ->
            FrozenInstrument.read(row.snapshot).also {
                require(it.toRow() == row && it.instrument.releaseStatus != ReleaseStatus.TEST_ONLY)
            }
        }
        definitions.uniqueBy { listOf(it.instrumentId, it.definitionVersion, it.scoringVersion, it.locale, it.translationVersion) }
        preferences.uniqueBy { it.instrumentId }
        for (preference in preferences) {
            validateQuietHours(preference.quietStartMinute, preference.quietEndMinute)
            if (preference.instrumentId != AssessmentRepository.MASTER_REMINDERS) {
                require(preference.quietStartMinute == null && preference.quietEndMinute == null)
            }
            preference.localDefinitionHash?.let { hash ->
                val definition = frozen.getValue(hash)
                require(definition.instrument.instrumentId == preference.instrumentId && isLocalPack(definition))
                require(!preference.showPattern)
            }
        }
        val scheduleById = schedules.uniqueBy { it.id }
        schedules.forEach(::validateSchedule)
        val occurrenceById = occurrences.uniqueBy { it.id }
        occurrences.uniqueBy { Triple(it.scheduleId, it.revision, it.protocolDay) }
        for (row in occurrences) {
            requireUuid(row.id)
            require(row.revision in 1..scheduleById.getValue(row.scheduleId).revision)
            LocalDate.parse(row.protocolDay)
            ZoneId.of(row.zone)
            require(row.fireAt in row.windowStart until row.windowEnd)
        }
        val sessionById = sessions.uniqueBy { it.id }
        sessions.mapNotNull { it.occurrenceId }.also { require(it.size == it.distinct().size) }
        answers.uniqueBy { it.sessionId to it.itemId }
        scores.uniqueBy { Triple(it.sessionId, it.scoringVersion, it.metricId) }
        tags.uniqueBy { it.sessionId to it.tagId }
        require(answers.all { it.sessionId in sessionById } && scores.all { it.sessionId in sessionById })
        require(tags.all { it.sessionId in sessionById && it.tagId in tagIds })
        val answersBySession = answers.groupBy { it.sessionId }
        val scoresBySession = scores.groupBy { it.sessionId }
        for (session in sessions) {
            requireUuid(session.id)
            val instrument = frozen.getValue(session.definitionHash).instrument
            val reference = Instant.ofEpochMilli(session.referenceAt)
            ZoneId.of(session.zone)
            val recordedDate = reference.atOffset(ZoneOffset.ofTotalSeconds(session.offsetSeconds)).toLocalDate()
            require(recordedDate.toString() == session.localDate)
            require(session.recallStart == recallStart(instrument.recall, reference))
            require(session.recallEnd == session.referenceAt.takeUnless { instrument.recall == Recall.UNKNOWN })
            require(session.revision > 0 && (session.note?.length ?: 0) <= 4000)
            val audit = session.revisionTrail?.let {
                Json.decodeFromString(ListSerializer(PreviousAssessmentRevision.serializer()), it)
            }.orEmpty()
            require(audit.size == session.revision - 1)
            for ((index, revision) in audit.withIndex()) {
                require(revision.revision == index + 1 && revision.status != SessionStatus.DRAFT)
                require(revision.answers.all { it.sessionId == session.id })
                require(revision.answers.map { it.itemId }.distinct().size == revision.answers.size)
                validateSavedScores(session.copy(status = revision.status, pattern = revision.pattern), instrument,
                    revision.answers.associate { it.itemId to it.value }, revision.scores)
            }
            val provenance = session.originalSource ?: session.source
            require((session.source == SessionSource.IMPORT) == (session.originalSource != null))
            require(provenance != SessionSource.IMPORT && (provenance == SessionSource.SCHEDULED) == (session.occurrenceId != null))
            session.occurrenceId?.let { id ->
                require(scheduleById.getValue(occurrenceById.getValue(id).scheduleId).instrumentId == instrument.instrumentId)
            }
            val savedAnswers = answersBySession[session.id].orEmpty().associate { it.itemId to it.value }
            val savedScores = scoresBySession[session.id].orEmpty().sortedBy { it.metricId }
            if (session.status == SessionStatus.DRAFT) {
                Scoring.calculate(instrument, savedAnswers)
                require(session.revision == 1)
                require(session.completedAt == null && savedScores.isEmpty() && session.pattern == null)
                require(session.completionZone == null && session.completionLocalDate == null && session.completionOffsetSeconds == null)
                continue
            }
            val completion = Instant.ofEpochMilli(requireNotNull(session.completedAt))
            ZoneId.of(requireNotNull(session.completionZone))
            val completionOffset = ZoneOffset.ofTotalSeconds(requireNotNull(session.completionOffsetSeconds))
            require(completion.atOffset(completionOffset).toLocalDate().toString() == session.completionLocalDate)
            validateSavedScores(session, instrument, savedAnswers, savedScores)
        }
    }

    private fun validateSavedScores(
        session: AssessmentSession,
        instrument: com.lcdcode.moodcairns.questionnaire.Instrument,
        answers: Map<String, Int?>,
        savedScores: List<AssessmentScore>,
    ) {
        val calculated = Scoring.calculate(instrument, answers)
        val complete = instrument.items.all { !it.required || answers[it.id] != null }
        require((session.status == SessionStatus.COMPLETE) == complete)
        val expected = calculated.map { (metric, value) ->
            AssessmentScore(session.id, instrument.scoringVersion, metric.id, session.definitionHash,
                value, metric.min, metric.max)
        }.sortedBy { it.metricId }
        require(savedScores.sortedBy { it.metricId } == expected)
        require(session.pattern == null || (complete && session.pattern == Scoring.classify(instrument, calculated)))
    }

    private fun requireUuid(id: String) = require(UUID.fromString(id).toString() == id)

    private fun <T, K> List<T>.uniqueBy(key: (T) -> K): Map<K, T> =
        associateBy(key).also { require(it.size == size) }
}

internal suspend fun AssessmentDao.backup() = AssessmentBackup(
    definitions(), preferences(), schedules(), occurrences(), sessions(), answers(), scores(), tags(),
)

internal suspend fun AssessmentDao.restore(payload: AssessmentBackup, now: Long) {
    payload.definitions.forEach { insertDefinition(it) }
    payload.preferences.forEach { savePreference(it) }
    payload.schedules.forEach { insertSchedule(it) }
    payload.occurrences.forEach {
        val status = when {
            it.status.active && it.fireAt <= now -> OccurrenceStatus.EXPIRED
            else -> it.status
        }
        insertOccurrence(it.copy(status = status))
    }
    payload.sessions.forEach {
        insertSession(it.copy(source = SessionSource.IMPORT, originalSource = it.originalSource ?: it.source))
    }
    payload.answers.forEach { saveAnswer(it) }
    insertScores(payload.scores)
    insertTags(payload.tags)
}
