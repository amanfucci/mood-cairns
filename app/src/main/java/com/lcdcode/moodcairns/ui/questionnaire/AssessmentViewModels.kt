package com.lcdcode.moodcairns.ui.questionnaire

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lcdcode.moodcairns.backup.AssessmentResearchExport
import com.lcdcode.moodcairns.data.assessment.*
import com.lcdcode.moodcairns.data.db.MoodDatabaseHolder
import com.lcdcode.moodcairns.data.entity.Tag
import com.lcdcode.moodcairns.questionnaire.FrozenInstrument
import com.lcdcode.moodcairns.questionnaire.InstrumentRegistry
import com.lcdcode.moodcairns.work.PromptScheduler
import com.lcdcode.moodcairns.security.LockManager
import com.lcdcode.moodcairns.security.LockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AssessmentOverview(
    val sessions: List<AssessmentSession> = emptyList(),
    val definitions: Map<String, FrozenInstrument> = emptyMap(),
    val preferences: List<InstrumentPreference> = emptyList(),
    val schedules: List<AssessmentSchedule> = emptyList(),
    val occurrences: List<PromptOccurrence> = emptyList(),
    val scores: List<AssessmentScore> = emptyList(),
    val tagLinks: List<AssessmentTag> = emptyList(),
    val tags: List<Tag> = emptyList(),
) {
    fun available(registry: InstrumentRegistry) = registry.available + preferences.mapNotNull {
        definitions[it.localDefinitionHash]?.takeIf(::isLocalPack)
    }
    fun preference(id: String) = preferences.firstOrNull { it.instrumentId == id }
}

@HiltViewModel
class AssessmentOverviewModel @Inject constructor(
    private val repository: AssessmentRepository,
    val registry: InstrumentRegistry,
    private val holder: MoodDatabaseHolder,
    @ApplicationContext context: Context,
    private val scheduler: PromptScheduler,
    private val researchExport: AssessmentResearchExport,
    private val lock: LockRepository,
    private val lockManager: LockManager,
) : ViewModel() {
    val plaintextAllowed get() = lock.allowUnsafeExports

    fun prepareFilePicker() = lockManager.suppressLockForFilePicker()
    private val actions = Mutex()
    val error = MutableStateFlow(false)
    val time = flow {
        while (true) {
            emit(repository.now())
            delay(30_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), repository.now())

    private val onboarding = context.getSharedPreferences("assessment_onboarding", Context.MODE_PRIVATE)
    val showIntroduction = MutableStateFlow(!onboarding.getBoolean("intro_dismissed", false))
    private val migrationSeen = MutableStateFlow(onboarding.getBoolean("legacy_notice_dismissed", false))
    val showLegacyNotice = combine(holder.entryDao().observeHasEntries(), migrationSeen) { hasEntries, seen ->
        hasEntries && !seen
    }.handleErrors(error).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun dismissIntroduction() {
        onboarding.edit().putBoolean("intro_dismissed", true).apply()
        showIntroduction.value = false
    }

    fun dismissLegacyNotice() {
        onboarding.edit().putBoolean("legacy_notice_dismissed", true).apply()
        migrationSeen.value = true
    }

    val now get() = repository.now()
    val zone get() = repository.zone()

    private val data = combine(
        repository.sessions(), repository.preferences(), repository.schedules(),
        repository.occurrences(), repository.scores(),
    ) { sessions, preferences, schedules, occurrences, scores ->
        AssessmentOverview(sessions, repository.definitions(), preferences, schedules, occurrences, scores)
    }
    val overview = combine(data, repository.tags(), holder.tagDao().observeAll()) { state, links, tags ->
        state.copy(tagLinks = links, tags = tags)
    }.handleErrors(error).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssessmentOverview())

    fun enable(id: String, enabled: Boolean) = change {
        repository.setPreference(id) { it.copy(enabled = enabled) }
    }
    fun setPattern(id: String, enabled: Boolean) = change {
        repository.setPreference(id) { it.copy(showPattern = enabled) }
    }
    fun setReminder(id: String, enabled: Boolean) = change {
        repository.setPreference(id) { it.copy(reminders = enabled) }
    }
    fun masterReminders(enabled: Boolean) = change { repository.setMasterReminders(enabled) }
    fun quietHours(start: Int?, end: Int?) = change { repository.setQuietHours(start, end) }
    fun saveSchedule(schedule: AssessmentSchedule) = change { repository.saveSchedule(schedule) }
    fun deleteSchedule(id: String) = change { repository.deleteSchedule(id) }
    fun skip(id: String) = change { repository.skipOccurrence(id) }
    fun snooze(id: String) = change { check(repository.snooze(id)) }

    fun newSchedule(id: String) = AssessmentSchedule(
        UUID.randomUUID().toString(), id, 1, true, 127, 19 * 60, 23 * 60, false,
    )

    fun start(instrument: String, open: (String) -> Unit) = action {
        open(checkNotNull(repository.start(instrument)))
    }
    fun openOccurrence(id: String, open: (String) -> Unit) = action {
        open(checkNotNull(repository.openOccurrence(id)))
    }
    fun export(uri: Uri, csv: Boolean) = action { researchExport.write(uri, csv) }
    fun importPack(uri: Uri) = change { repository.installLocal(researchExport.readLocalPack(uri)) }
    fun removePack(id: String) = change { repository.removeLocal(id) }

    fun refresh() = change {}

    private fun change(block: suspend () -> Unit) = action {
        block()
        scheduler.reconcileAssessments()
    }

    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            actions.withLock {
                try {
                    error.value = false
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error.value = true
                }
            }
        }
    }
}

data class AssessmentDetail(
    val session: AssessmentSession,
    val frozen: FrozenInstrument,
    val answers: Map<String, Int?>,
    val scores: List<AssessmentScore>,
    val patternEnabled: Boolean,
    val trusted: Boolean,
    val hasOverlap: Boolean = false,
    val tagIds: Set<Long> = emptySet(),
    val tags: List<Tag> = emptyList(),
)

@HiltViewModel
class AssessmentDetailModel @Inject constructor(
    savedState: SavedStateHandle,
    registry: InstrumentRegistry,
    private val repository: AssessmentRepository,
    holder: MoodDatabaseHolder,
    private val scheduler: PromptScheduler,
    private val researchExport: AssessmentResearchExport,
    private val lock: LockRepository,
    private val lockManager: LockManager,
) : ViewModel() {
    val id = checkNotNull(savedState.get<String>("sessionId"))
    val plaintextAllowed get() = lock.allowUnsafeExports

    fun prepareFilePicker() = lockManager.suppressLockForFilePicker()
    private val actions = Mutex()
    val error = MutableStateFlow(false)
    val busy = MutableStateFlow(false)
    val confirmation = MutableStateFlow<SubmitResult?>(null)
    private var allowPartial = false
    private var referenceConfirmed = false

    private val detail = combine(
        repository.session(id), repository.answers(id), repository.scores(), repository.preferences(),
    ) { session, answers, scores, preferences ->
        session?.let {
            val definition = repository.definitions().getValue(it.definitionHash)
            AssessmentDetail(it, definition, answers.associate { answer -> answer.itemId to answer.value },
                scores.filter { score -> score.sessionId == id },
                registry.isTrusted(definition) &&
                    preferences.any { pref -> pref.instrumentId == definition.instrument.instrumentId && pref.showPattern },
                registry.isTrusted(definition))
        }
    }
    val state = combine(detail, repository.tags(), holder.tagDao().observeAll(), repository.sessions()) { row, links, tags, sessions ->
        row?.let {
            val start = it.session.recallStart
            val end = it.session.recallEnd
            val overlap = start != null && end != null && start < end && sessions.any { other ->
                other.id != id && other.definitionHash == it.session.definitionHash && other.status != SessionStatus.DRAFT &&
                    other.recallStart != null && other.recallEnd != null && start < other.recallEnd && other.recallStart < end
            }
            it.copy(tagIds = links.filter { link -> link.sessionId == id }.mapTo(HashSet()) { link -> link.tagId },
                tags = tags, hasOverlap = overlap)
        }
    }.handleErrors(error).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun answer(item: String, value: Int?) = action { repository.answer(id, item, value) }

    fun saveContext(note: String?, tags: Set<Long>) = action { repository.updateContext(id, note, tags) }

    fun restart() = action {
        resetSubmission()
        repository.restart(id)
    }

    fun saveRevision(answers: Map<String, Int?>, confirmPartial: Boolean, done: () -> Unit) = action {
        val result = repository.revise(id, answers, confirmPartial)
        if (result == SubmitResult.Saved) done() else confirmation.value = result
    }

    fun submit() = action {
        val result = repository.submit(id, allowPartial, referenceConfirmed)
        if (result == SubmitResult.Saved) {
            resetSubmission()
            scheduler.reconcileAssessments()
        } else {
            confirmation.value = result
        }
    }

    fun acceptConfirmation() {
        when (confirmation.value) {
            SubmitResult.ConfirmReference -> referenceConfirmed = true
            SubmitResult.ConfirmPartial -> allowPartial = true
            else -> return
        }
        confirmation.value = null
        submit()
    }

    fun resetSubmission() {
        allowPartial = false
        referenceConfirmed = false
        confirmation.value = null
    }

    fun export(uri: Uri, csv: Boolean) = action { researchExport.write(uri, csv, id) }

    fun delete(done: () -> Unit) = action {
        repository.delete(id)
        done()
    }

    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            actions.withLock {
                try {
                    busy.value = true
                    error.value = false
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error.value = true
                } finally {
                    busy.value = false
                }
            }
        }
    }
}

private fun <T> Flow<T>.handleErrors(state: MutableStateFlow<Boolean>): Flow<T> = catch {
    if (it is CancellationException) throw it
    state.value = true
}
