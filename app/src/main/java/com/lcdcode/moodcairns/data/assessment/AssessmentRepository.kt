package com.lcdcode.moodcairns.data.assessment

import androidx.room.withTransaction
import com.lcdcode.moodcairns.data.db.MoodDatabaseHolder
import com.lcdcode.moodcairns.questionnaire.FrozenInstrument
import com.lcdcode.moodcairns.questionnaire.InstrumentRegistry
import com.lcdcode.moodcairns.questionnaire.Recall
import com.lcdcode.moodcairns.questionnaire.ReleaseStatus
import com.lcdcode.moodcairns.questionnaire.Scoring
import com.lcdcode.moodcairns.questionnaire.planWindow
import com.lcdcode.moodcairns.questionnaire.permittedAlarm
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AssessmentRepository @Inject constructor(
    private val holder: MoodDatabaseHolder,
    private val registry: InstrumentRegistry,
    private val clock: Clock,
) {
    private val db get() = holder.database()
    private val dao get() = db.assessmentDao()

    fun sessions() = dao.observeSessions()
    fun session(id: String) = dao.observeSession(id)
    fun answers(id: String) = dao.observeAnswers(id)
    fun scores() = dao.observeScores()
    fun tags() = dao.observeTags()
    fun preferences() = dao.observePreferences()
    fun schedules() = dao.observeSchedules()
    fun occurrences() = dao.observeOccurrences()

    suspend fun definitions(): Map<String, FrozenInstrument> =
        dao.definitions().associate { it.hash to FrozenInstrument.read(it.snapshot) }

    suspend fun installLocal(frozen: FrozenInstrument) = db.withTransaction {
        require(isLocalPack(frozen))
        val id = frozen.instrument.instrumentId
        val row = frozen.toRow()
        val previous = dao.preference(id)
        dao.insertDefinition(row)
        check(dao.definition(row.hash) == row)
        dao.savePreference((previous ?: InstrumentPreference(id, false, false, false)).copy(localDefinitionHash = row.hash))
    }

    suspend fun removeLocal(id: String) = db.withTransaction {
        val hash = requireNotNull(dao.preference(id)?.localDefinitionHash)
        require(dao.definitionUseCount(hash) == 0)
        dao.deletePreference(id)
        dao.deleteDefinition(hash)
    }

    private suspend fun activeDefinition(id: String): FrozenInstrument? {
        registry.available.firstOrNull { it.instrument.instrumentId == id }?.let { return it }
        val pointer = dao.preference(id)?.localDefinitionHash ?: return null
        return dao.definition(pointer)?.let { FrozenInstrument.read(it.snapshot) }
            ?.takeIf { isLocalPack(it) && it.instrument.instrumentId == id }
    }

    fun now(): Instant = clock.instant()
    fun zone(): ZoneId = ZoneId.systemDefault()
    fun today(): LocalDate = now().atZone(zone()).toLocalDate()

    suspend fun setPreference(instrumentId: String, edit: (InstrumentPreference) -> InstrumentPreference) =
        db.withTransaction {
            val instrument = requireNotNull(activeDefinition(instrumentId)).instrument
            val old = dao.preference(instrumentId) ?: InstrumentPreference(instrumentId, false, false, false)
            val preference = edit(old)
            if (preference.enabled && dao.schedules().none { it.instrumentId == instrumentId } && instrument.cadence == 1) {
                dao.insertSchedule(AssessmentSchedule(
                    UUID.randomUUID().toString(), instrumentId, 1, true, 127,
                    19 * 60, 23 * 60, false,
                ))
            }
            dao.savePreference(preference)
        }

    suspend fun setMasterReminders(enabled: Boolean) = db.withTransaction {
        val previous = dao.preference(MASTER_REMINDERS) ?: InstrumentPreference(MASTER_REMINDERS, true, false, true)
        dao.savePreference(previous.copy(reminders = enabled))
    }

    suspend fun setQuietHours(start: Int?, end: Int?) = db.withTransaction {
        validateQuietHours(start, end)
        val previous = dao.preference(MASTER_REMINDERS) ?: InstrumentPreference(MASTER_REMINDERS, true, false, true)
        dao.savePreference(previous.copy(quietStartMinute = start, quietEndMinute = end))
    }

    suspend fun saveSchedule(schedule: AssessmentSchedule) = db.withTransaction {
        validateSchedule(schedule)
        require(!schedule.archived)
        requireNotNull(activeDefinition(schedule.instrumentId))
        val old = dao.schedule(schedule.id)
        require(old?.archived != true)
        if (old == null) {
            dao.insertSchedule(schedule.copy(revision = 1))
        } else if (old.copy(revision = schedule.revision) != schedule) {
            require(old.revision == schedule.revision && old.instrumentId == schedule.instrumentId)
            dao.updateSchedule(schedule.copy(revision = old.revision + 1))
        }
        if (!schedule.enabled) dao.cancelUnfinishedOccurrences(schedule.id, now().toEpochMilli())
    }

    /** Keep the schedule identity for historical occurrences and backup restores. */
    suspend fun deleteSchedule(id: String) = db.withTransaction {
        val schedule = dao.schedule(id) ?: return@withTransaction
        if (!schedule.archived) {
            dao.updateSchedule(schedule.copy(enabled = false, archived = true, revision = schedule.revision + 1))
        }
        dao.cancelUnfinishedOccurrences(id, now().toEpochMilli())
    }

    suspend fun start(instrumentId: String, occurrenceId: String? = null): String? =
        db.withTransaction {
            if (occurrenceId != null) dao.forOccurrence(occurrenceId)?.let { return@withTransaction it.id }
            val instant = now()
            val nowMs = instant.toEpochMilli()
            val occurrence = occurrenceId?.let { dao.occurrence(it) ?: return@withTransaction null }
            if (occurrence != null) {
                val schedule = dao.schedule(occurrence.scheduleId) ?: return@withTransaction null
                if (schedule.instrumentId != instrumentId || !schedule.enabled || schedule.archived ||
                    !occurrence.status.active ||
                    nowMs !in occurrence.windowStart until occurrence.windowEnd
                ) return@withTransaction null
            }
            if (dao.preference(instrumentId)?.enabled != true) return@withTransaction null
            val frozen = activeDefinition(instrumentId) ?: return@withTransaction null
            val row = frozen.toRow()
            dao.insertDefinition(row)
            check(dao.definition(frozen.hash) == row)
            val reference = instant.atZone(zone())
            val session = AssessmentSession(
                id = UUID.randomUUID().toString(), definitionHash = frozen.hash, createdAt = nowMs,
                referenceAt = nowMs, zone = reference.zone.id, offsetSeconds = reference.offset.totalSeconds,
                localDate = reference.toLocalDate().toString(),
                recallStart = recallStart(frozen.instrument.recall, instant),
                recallEnd = nowMs.takeUnless { frozen.instrument.recall == Recall.UNKNOWN },
                occurrenceId = occurrenceId, source = if (occurrence == null) SessionSource.MANUAL else SessionSource.SCHEDULED,
            )
            dao.insertSession(session)
            session.id
        }

    suspend fun openOccurrence(id: String): String? {
        dao.forOccurrence(id)?.let { return it.id }
        val occurrence = dao.occurrence(id) ?: return null
        val schedule = dao.schedule(occurrence.scheduleId) ?: return null
        return start(schedule.instrumentId, id)
    }

    suspend fun answer(id: String, itemId: String, value: Int?) = db.withTransaction {
        val session = requireDraft(id)
        val definition = frozen(session)
        val item = definition.instrument.items.first { it.id == itemId }
        require(value == null || definition.instrument.format(item).accepts(value))
        dao.saveAnswer(AssessmentAnswer(id, itemId, value, now().toEpochMilli()))
    }

    suspend fun updateContext(id: String, note: String?, tagIds: Set<Long>) = db.withTransaction {
        val session = requireDraft(id)
        dao.updateSession(session.copy(note = note?.trim()?.take(4000)?.ifEmpty { null }))
        dao.clearTags(id)
        dao.insertTags(tagIds.sorted().map { AssessmentTag(id, it) })
    }

    suspend fun restart(id: String) = db.withTransaction {
        val session = requireDraft(id)
        val instant = now()
        dao.clearAnswers(id)
        val local = instant.atZone(zone())
        val recall = frozen(session).instrument.recall
        val occurrence = session.occurrenceId?.let { dao.occurrence(it) }
        val detach = occurrence != null && (!occurrence.status.active || instant.toEpochMilli() >= occurrence.windowEnd)
        dao.updateSession(session.copy(
            startedAt = instant.toEpochMilli(), referenceAt = instant.toEpochMilli(), zone = local.zone.id,
            offsetSeconds = local.offset.totalSeconds, localDate = local.toLocalDate().toString(),
            recallStart = recallStart(recall, instant),
            recallEnd = instant.toEpochMilli().takeUnless { recall == Recall.UNKNOWN }, referenceConfirmed = false,
            occurrenceId = session.occurrenceId.takeUnless { detach },
            source = if (detach) SessionSource.MANUAL else session.source,
            originalSource = session.originalSource.takeUnless { detach },
        ))
    }

    suspend fun submit(id: String, allowPartial: Boolean, confirmReference: Boolean): SubmitResult =
        db.withTransaction {
            val session = requireNotNull(dao.session(id))
            if (session.status != SessionStatus.DRAFT) return@withTransaction SubmitResult.Saved
            val frozen = frozen(session)
            val instrument = frozen.instrument
            val answers = dao.answers(id).associate { it.itemId to it.value }
            val complete = instrument.items.all { !it.required || answers[it.id] != null }
            if (!complete && !allowPartial) return@withTransaction SubmitResult.ConfirmPartial
            val now = now()
            val occurrence = session.occurrenceId?.let { dao.occurrence(it) }
            val age = Duration.between(Instant.ofEpochMilli(session.referenceAt), now)
            val stale = when (instrument.recall) {
                Recall.MOMENTARY -> age >= Duration.ofMinutes(15)
                Recall.PAST_24_HOURS -> age >= Duration.ofHours(24)
                Recall.UNKNOWN -> false
            }
            val late = occurrence != null && (!occurrence.status.active || now.toEpochMilli() >= occurrence.windowEnd)
            if ((stale || late) && !confirmReference) return@withTransaction SubmitResult.ConfirmReference
            val results = Scoring.calculate(instrument, answers)
            val optIn = dao.preference(instrument.instrumentId)?.showPattern == true
            val pattern = if (complete && optIn && registry.isTrusted(frozen)) Scoring.classify(instrument, results) else null
            dao.insertScores(results.map { (metric, value) ->
                AssessmentScore(id, instrument.scoringVersion, metric.id, session.definitionHash,
                    value, metric.min, metric.max)
            })
            val localCompletion = now.atZone(zone())
            dao.updateSession(session.copy(
                status = if (complete) SessionStatus.COMPLETE else SessionStatus.PARTIAL,
                completedAt = now.toEpochMilli(), completionZone = localCompletion.zone.id,
                completionOffsetSeconds = localCompletion.offset.totalSeconds,
                completionLocalDate = localCompletion.toLocalDate().toString(),
                pattern = pattern, referenceConfirmed = stale || late,
            ))
            if (occurrence != null && !late) dao.updateOccurrence(occurrence.copy(status = OccurrenceStatus.COMPLETED))
            SubmitResult.Saved
        }

    suspend fun revise(id: String, answers: Map<String, Int?>, allowPartial: Boolean): SubmitResult =
        db.withTransaction {
            val session = requireNotNull(dao.session(id))
            require(session.status != SessionStatus.DRAFT)
            val instrument = frozen(session)
            val results = Scoring.calculate(instrument.instrument, answers)
            val complete = instrument.instrument.items.all { !it.required || answers[it.id] != null }
            if (!complete && !allowPartial) return@withTransaction SubmitResult.ConfirmPartial
            val previousAnswers = dao.answers(id)
            if (previousAnswers.associate { it.itemId to it.value } == answers) return@withTransaction SubmitResult.Saved
            val now = now().toEpochMilli()
            val serializer = ListSerializer(PreviousAssessmentRevision.serializer())
            val trail = session.revisionTrail?.let { Json.decodeFromString(serializer, it) }.orEmpty()
            val old = PreviousAssessmentRevision(session.revision, now, previousAnswers, dao.scores(id), session.status, session.pattern)
            val showPattern = registry.isTrusted(instrument) &&
                (session.pattern != null || dao.preference(instrument.instrument.instrumentId)?.showPattern == true)
            val pattern = if (complete && showPattern) Scoring.classify(instrument.instrument, results) else null
            dao.clearAnswers(id)
            for ((itemId, value) in answers) {
                val prior = previousAnswers.firstOrNull { it.itemId == itemId }
                dao.saveAnswer(if (prior != null && prior.value == value) prior else AssessmentAnswer(id, itemId, value, now))
            }
            dao.clearScores(id)
            dao.insertScores(results.map { (metric, value) ->
                AssessmentScore(id, instrument.instrument.scoringVersion, metric.id, instrument.hash, value, metric.min, metric.max)
            })
            dao.updateSession(session.copy(
                revision = session.revision + 1,
                revisionTrail = Json.encodeToString(serializer, trail + old),
                status = if (complete) SessionStatus.COMPLETE else SessionStatus.PARTIAL,
                pattern = pattern,
            ))
            SubmitResult.Saved
        }

    suspend fun skipOccurrence(id: String) = db.withTransaction {
        val occurrence = dao.occurrence(id) ?: return@withTransaction
        if (occurrence.status.active) dao.updateOccurrence(occurrence.copy(status = OccurrenceStatus.SKIPPED))
    }

    suspend fun snooze(id: String): Boolean = db.withTransaction {
        val occurrence = dao.occurrence(id) ?: return@withTransaction false
        val nowMs = now().toEpochMilli()
        val target = nowMs + Duration.ofMinutes(10).toMillis()
        if (!occurrence.status.active || nowMs < occurrence.windowStart || target >= occurrence.windowEnd) {
            return@withTransaction false
        }
        dao.updateOccurrence(occurrence.copy(fireAt = target, status = OccurrenceStatus.PLANNED))
        true
    }

    suspend fun delete(id: String) = db.withTransaction { dao.deleteSession(id) }

    suspend fun reconcile(fired: Map<String, Long>): List<PromptOccurrence>? {
        if (!holder.isOpen()) return null
        return db.withTransaction {
            val instant = now()
            val nowMs = instant.toEpochMilli()
            val zone = zone()
            val today = instant.atZone(zone).toLocalDate()
            val preferences = dao.preferences().associateBy(InstrumentPreference::instrumentId)
            val global = preferences[MASTER_REMINDERS]
            val master = global?.reminders != false
            val quietFrom = global?.quietStartMinute?.let { LocalTime.ofSecondOfDay(it * 60L) }
            val quietTo = global?.quietEndMinute?.let { LocalTime.ofSecondOfDay(it * 60L) }
            fun alarmWindow(row: PromptOccurrence): PromptOccurrence? {
                val window = permittedAlarm(Instant.ofEpochMilli(row.fireAt), Instant.ofEpochMilli(row.windowEnd),
                    quietFrom, quietTo, ZoneId.of(row.zone)) ?: return null
                return row.copy(fireAt = window.first.toEpochMilli(), windowEnd = window.second.toEpochMilli())
            }
            val scheduleById = dao.schedules().associateBy(AssessmentSchedule::id)
            val byIdentity = dao.occurrences().associateBy { Triple(it.scheduleId, it.revision, it.protocolDay) }
            val latestByDay = byIdentity.values.groupBy { it.scheduleId to it.protocolDay }
            val output = mutableListOf<PromptOccurrence>()
            for (record in byIdentity.values) {
                if (!record.status.active) continue
                val schedule = scheduleById.getValue(record.scheduleId)
                val enabled = schedule.enabled && !schedule.archived && preferences[schedule.instrumentId]?.enabled == true
                val eligible = enabled && schedule.revision == record.revision
                val state = when {
                    nowMs >= record.windowEnd -> OccurrenceStatus.EXPIRED
                    !enabled || (!eligible && nowMs < record.windowStart) -> OccurrenceStatus.CANCELLED
                    fired[record.id] != null && fired[record.id] == alarmWindow(record)?.fireAt -> OccurrenceStatus.FIRED
                    else -> record.status
                }
                val next = record.copy(status = state)
                if (next != record) dao.updateOccurrence(next)
                if (state == OccurrenceStatus.PLANNED && eligible && master &&
                    preferences[schedule.instrumentId]?.reminders == true
                ) alarmWindow(next)?.let(output::add)
            }
            for (schedule in scheduleById.values) {
                val preference = preferences[schedule.instrumentId]
                if (!schedule.enabled || schedule.archived || preference?.enabled != true) continue
                for (offset in -1L..14L) {
                    val day = today.plusDays(offset)
                    if (schedule.days and (1 shl (day.dayOfWeek.value - 1)) == 0) continue
                    val key = Triple(schedule.id, schedule.revision, day.toString())
                    val previous = byIdentity[key]
                    if (previous != null) {
                        val preserve = !previous.status.active || previous.zone == zone.id ||
                            previous.windowStart <= nowMs || fired.containsKey(previous.id)
                        if (preserve) continue
                    }
                    val olderWindowStarted = latestByDay[schedule.id to day.toString()].orEmpty().any { row ->
                        row.status != OccurrenceStatus.CANCELLED && row.windowStart <= nowMs &&
                            row.revision != schedule.revision
                    }
                    if (olderWindowStarted) continue
                    val window = planWindow(
                        schedule.id, schedule.revision, day,
                        LocalTime.ofSecondOfDay(schedule.startMinute * 60L),
                        LocalTime.ofSecondOfDay(schedule.endMinute * 60L), zone, schedule.randomize,
                    ) ?: continue
                    if (window.end <= instant) continue
                    val record = PromptOccurrence(window.id, schedule.id, schedule.revision, day.toString(), zone.id,
                        window.start.toEpochMilli(), window.end.toEpochMilli(), window.fire.toEpochMilli(), OccurrenceStatus.PLANNED)
                    if (previous == null) dao.insertOccurrence(record) else dao.updateOccurrence(record)
                    output.removeAll { it.id == record.id }
                    if (master && preference.reminders) alarmWindow(record)?.let(output::add)
                }
            }
            output
        }
    }

    private suspend fun requireDraft(id: String): AssessmentSession =
        requireNotNull(dao.session(id)).also { require(it.status == SessionStatus.DRAFT) }

    private suspend fun frozen(session: AssessmentSession) =
        FrozenInstrument.read(requireNotNull(dao.definition(session.definitionHash)).snapshot)

    companion object {
        const val MASTER_REMINDERS = "app-reminders"
    }
}

enum class SubmitResult { Saved, ConfirmPartial, ConfirmReference }

val OccurrenceStatus.active get() = this == OccurrenceStatus.PLANNED || this == OccurrenceStatus.FIRED

internal fun FrozenInstrument.toRow(): DefinitionRow = with(instrument) {
    DefinitionRow(hash, instrumentId, definitionVersion, scoringVersion, locale, translationVersion, snapshot)
}

internal fun recallStart(recall: Recall, instant: Instant): Long? = when (recall) {
    Recall.PAST_24_HOURS -> instant.minus(Duration.ofHours(24)).toEpochMilli()
    Recall.MOMENTARY -> instant.toEpochMilli()
    Recall.UNKNOWN -> null
}

internal fun validateSchedule(schedule: AssessmentSchedule) {
    require(UUID.fromString(schedule.id).toString() == schedule.id)
    require(schedule.revision > 0 && schedule.days in 1..127)
    require(!schedule.archived || !schedule.enabled)
    require(schedule.startMinute in 0..1439 && schedule.endMinute in 0..1439 && schedule.startMinute != schedule.endMinute)
}

internal fun isLocalPack(frozen: FrozenInstrument): Boolean =
    frozen.instrument.instrumentId.startsWith("local.") &&
        frozen.instrument.releaseStatus == ReleaseStatus.EXPERIMENTAL && frozen.instrument.classifier == null

internal fun validateQuietHours(start: Int?, end: Int?) {
    require((start == null && end == null) ||
        (start != null && end != null && start in 0..1439 && end in 0..1439 && start != end))
}
