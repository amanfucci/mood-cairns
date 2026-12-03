package com.lcdcode.moodcairns.ui.questionnaire

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.data.assessment.*
import com.lcdcode.moodcairns.questionnaire.FrozenInstrument
import com.lcdcode.moodcairns.questionnaire.preferredIssDaily
import com.lcdcode.moodcairns.ui.common.currentLocale
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.TextStyle

@Composable
fun AssessmentToday(
    openTab: (AssessmentTab) -> Unit,
    openLibrary: () -> Unit,
    openSession: (String) -> Unit,
    openBackup: () -> Unit,
    occurrenceLink: String? = null,
    model: AssessmentOverviewModel = hiltViewModel(),
) {
    val state by model.overview.collectAsStateWithLifecycle()
    val now by model.time.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val today = now.atZone(model.zone).toLocalDate()
    val nowMs = now.toEpochMilli()
    val showIntro by model.showIntroduction.collectAsStateWithLifecycle()
    val backupReminderDue by model.backupReminderDue.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        model.refreshBackupReminder()
        onPauseOrDispose {}
    }
    val formats = state.available(model.registry).associateBy { it.instrument.instrumentId }
    val active = formats.values.filter { state.preference(it.instrument.instrumentId)?.enabled == true }
    val completed = state.sessions.filter { it.localDate == today.toString() && it.status != SessionStatus.DRAFT }
    val drafts = state.sessions.filter { it.status == SessionStatus.DRAFT }
    val scheduleById = state.schedules.associateBy { it.id }
    val relevant = state.occurrences.filter {
        it.status != OccurrenceStatus.CANCELLED &&
            (it.protocolDay == today.toString() || nowMs in it.windowStart until it.windowEnd)
    }

    LaunchedEffect(occurrenceLink) {
        if (occurrenceLink != null) model.openOccurrence(occurrenceLink, openSession)
    }
    AssessmentPage(R.string.assessment_today, tab = AssessmentTab.TODAY, openTab = openTab) {
        ActionError(error)
        if (active.isEmpty() && showIntro) {
            Heading(R.string.assessment_intro_title)
            Text(stringResource(R.string.assessment_intro_body))
            TextButton(onClick = model::dismissIntroduction) { Text(stringResource(R.string.common_close)) }
        }
        if (backupReminderDue) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.home_backup_reminder_title)) },
                supportingContent = {
                    TextButton(onClick = openBackup) { Text(stringResource(R.string.assessment_backups)) }
                },
                trailingContent = {
                    TextButton(onClick = model::dismissBackupReminder) { Text(stringResource(R.string.common_close)) }
                },
            )
        }
        Button(onClick = openLibrary) { Text(stringResource(R.string.assessment_start)) }
        if (drafts.isNotEmpty()) {
            Heading(R.string.assessment_status_draft)
            drafts.forEach { session ->
                TextButton(onClick = { openSession(session.id) }) {
                    Text("${stringResource(R.string.assessment_continue)} · ${titleFor(state, session)} · ${referenceLabel(session)}")
                }
            }
        }
        for (occurrence in relevant) {
            val schedule = scheduleById[occurrence.scheduleId] ?: continue
            if (!schedule.enabled || schedule.archived || state.preference(schedule.instrumentId)?.enabled != true) continue
            val instrument = formats[schedule.instrumentId]?.instrument ?: continue
            val linked = state.sessions.firstOrNull { it.occurrenceId == occurrence.id }
            val due = occurrence.status.active && nowMs in occurrence.windowStart until occurrence.windowEnd
            val status = when {
                occurrence.status == OccurrenceStatus.COMPLETED -> R.string.assessment_status_complete
                occurrence.status == OccurrenceStatus.SKIPPED -> R.string.assessment_status_skipped
                occurrence.status == OccurrenceStatus.EXPIRED || (occurrence.status.active && nowMs >= occurrence.windowEnd) -> R.string.assessment_status_expired
                occurrence.status == OccurrenceStatus.FIRED -> R.string.assessment_status_notified
                due -> R.string.assessment_schedule_due
                else -> R.string.assessment_schedule_upcoming
            }
            val clock = Instant.ofEpochMilli(occurrence.fireAt).atZone(model.zone).toLocalTime()
            ListItem(
                headlineContent = { Text(instrument.title) },
                supportingContent = {
                    Column {
                        Text(stringResource(R.string.assessment_instrument_meta, stringResource(instrument.recall.label()),
                            instrument.items.size, instrument.locale.uppercase()))
                        Text(stringResource(R.string.assessment_occurrence, assessmentClock(clock.hour * 60 + clock.minute),
                            stringResource(status)))
                        if (due) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { model.snooze(occurrence.id) }) { Text(stringResource(R.string.assessment_snooze)) }
                                TextButton(onClick = { model.skip(occurrence.id) }) { Text(stringResource(R.string.assessment_skip_prompt)) }
                            }
                        }
                    }
                },
                trailingContent = {
                    if (linked != null || due) {
                        TextButton(onClick = { model.openOccurrence(occurrence.id, openSession) }) {
                            Text(stringResource(if (linked?.status == SessionStatus.DRAFT) R.string.assessment_continue else if (linked != null) R.string.assessment_result else R.string.assessment_start))
                        }
                    }
                },
            )
        }
        if (completed.isNotEmpty()) {
            Heading(R.string.assessment_daily_summary)
            completed.groupBy { it.definitionHash }.forEach { (hash, records) ->
                val instrument = state.definitions[hash]?.instrument ?: return@forEach
                if (instrument.instrumentId == "iss") {
                    val plannedCompleted = state.occurrences.filter { it.status == OccurrenceStatus.COMPLETED }.mapTo(HashSet()) { it.id }
                    val preferred = preferredIssDaily(records.filter {
                        it.occurrenceId == null || it.occurrenceId in plannedCompleted
                    }, { it.occurrenceId != null }, { it.completedAt ?: it.referenceAt })
                    if (preferred != null) {
                        val summary = if (preferred.occurrenceId != null) R.string.assessment_daily_planned
                            else R.string.assessment_daily_manual
                        Text(instrument.title)
                        SessionLink(preferred, stringResource(summary), openSession)
                        val values = state.scores.filter { it.sessionId == preferred.id }.associateBy { it.metricId }
                        for (metric in instrument.scores) {
                            Text("${metric.title} · ${metricNumber(values[metric.id]?.value)}")
                        }
                    }
                    if (records.zipWithNext().any { (late, early) -> (late.recallStart ?: Long.MAX_VALUE) < early.referenceAt }) {
                        Text(stringResource(R.string.assessment_overlap_observed))
                    }
                }
            }
            Heading(R.string.assessment_sessions)
            completed.groupBy { it.definitionHash }.values.forEach { records ->
                Text(titleFor(state, records.first()), style = MaterialTheme.typography.titleMedium)
                records.forEach { SessionLink(it, sourceLabel(it), openSession) }
            }
        } else if (active.isNotEmpty()) {
            Text(stringResource(R.string.assessment_empty))
        }
    }
}

@Composable
fun AssessmentLibrary(
    back: () -> Unit,
    openSession: (String) -> Unit,
    model: AssessmentOverviewModel = hiltViewModel(),
) {
    val state by model.overview.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    var info by remember { mutableStateOf<FrozenInstrument?>(null) }
    var importWarning by remember { mutableStateOf(false) }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::importPack)
    }
    AssessmentPage(R.string.assessment_library, back) {
        ActionError(error)
        for (frozen in state.available(model.registry)) {
            val instrument = frozen.instrument
            val enabled = state.preference(instrument.instrumentId)?.enabled == true
            Text(instrument.title, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.assessment_instrument_meta, stringResource(instrument.recall.label()),
                instrument.items.size, instrument.locale.uppercase()))
            if (instrument.instrumentId == "iss") Text(stringResource(R.string.assessment_overlap))
            if (!model.registry.isTrusted(frozen)) Text(stringResource(R.string.assessment_experimental))
            TextButton(onClick = { info = frozen }) { Text(stringResource(R.string.assessment_sources)) }
            if (enabled) {
                Button(onClick = { model.start(instrument.instrumentId, openSession) }) { Text(stringResource(R.string.assessment_start)) }
            } else {
                OutlinedButton(onClick = { model.enable(instrument.instrumentId, true) }) { Text(stringResource(R.string.assessment_enable)) }
            }
            HorizontalDivider()
        }
        for (blocked in model.registry.blocked) {
            Text(blocked.title, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.assessment_unavailable) + " · " + stringResource(blocked.recall.label()))
            Text(blocked.reason)
            SourceLink(blocked.source)
            HorizontalDivider()
        }
        OutlinedButton(onClick = { importWarning = true }) { Text(stringResource(R.string.assessment_install_pack)) }
    }
    if (importWarning) {
        AlertDialog(
            onDismissRequest = { importWarning = false },
            title = { Text(stringResource(R.string.assessment_install_pack)) },
            text = { Text(stringResource(R.string.assessment_pack_notice)) },
            dismissButton = { TextButton(onClick = { importWarning = false }) { Text(stringResource(R.string.common_cancel)) } },
            confirmButton = {
                TextButton(onClick = {
                    importWarning = false
                    model.prepareFilePicker()
                    importPicker.launch(arrayOf("application/json", "text/plain"))
                }) {
                    Text(stringResource(R.string.assessment_choose_pack))
                }
            },
        )
    }
    info?.let { row ->
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text(row.instrument.title) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Sources(row.instrument) } },
            confirmButton = { TextButton(onClick = { info = null }) { Text(stringResource(R.string.common_close)) } },
        )
    }
}

@Composable
fun AssessmentSettings(
    openTab: (AssessmentTab) -> Unit,
    openLibrary: () -> Unit,
    openBackup: () -> Unit,
    openTags: () -> Unit,
    openJournal: () -> Unit,
    openJournalHistory: () -> Unit,
    openAbout: () -> Unit,
    openPrivacy: () -> Unit,
    openMerge: () -> Unit,
    model: AssessmentOverviewModel = hiltViewModel(),
) {
    val state by model.overview.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.refresh() }
    var editing by remember { mutableStateOf<AssessmentSchedule?>(null) }
    var deleting by remember { mutableStateOf<AssessmentSchedule?>(null) }
    var quietDialog by remember { mutableStateOf(false) }
    val global = state.preference(AssessmentRepository.MASTER_REMINDERS)
    val journalEnabled by model.journalEnabled.collectAsStateWithLifecycle()
    AssessmentPage(R.string.assessment_settings, tab = AssessmentTab.SETTINGS, openTab = openTab) {
        ActionError(error)
        OutlinedButton(onClick = openLibrary) { Text(stringResource(R.string.assessment_library)) }
        OutlinedButton(onClick = openBackup) { Text(stringResource(R.string.assessment_backups)) }
        OutlinedButton(onClick = openPrivacy) { Text(stringResource(R.string.assessment_storage_settings)) }
        OutlinedButton(onClick = openTags) { Text(stringResource(R.string.assessment_manage_tags)) }
        if (journalEnabled) {
            OutlinedButton(onClick = openJournal) { Text(stringResource(R.string.home_open_journal)) }
            OutlinedButton(onClick = openJournalHistory) { Text(stringResource(R.string.journal_history_title)) }
        }
        OutlinedButton(onClick = openAbout) { Text(stringResource(R.string.home_about)) }
        OutlinedButton(onClick = openMerge) { Text(stringResource(R.string.assessment_merge)) }
        PreferenceSwitch(
            R.string.assessment_master_reminders,
            global?.reminders != false,
        ) { enabled ->
            model.masterReminders(enabled)
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        TextButton(onClick = { quietDialog = true }) {
            Text(if (global?.quietStartMinute != null && global.quietEndMinute != null) {
                stringResource(R.string.assessment_quiet_hours_value, assessmentClock(global.quietStartMinute),
                    assessmentClock(global.quietEndMinute))
            } else stringResource(R.string.assessment_quiet_hours))
        }
        Text(stringResource(R.string.assessment_alarm_limits), style = MaterialTheme.typography.bodySmall)
        for (frozen in state.available(model.registry)) {
            val instrument = frozen.instrument
            val id = instrument.instrumentId
            val preference = state.preference(id)
            if (preference?.enabled != true) {
                if (preference?.localDefinitionHash != null) {
                    Text(instrument.title)
                    TextButton(onClick = { model.removePack(id) }) { Text(stringResource(R.string.assessment_remove_pack)) }
                }
                continue
            }
            HorizontalDivider()
            Text(instrument.title, style = MaterialTheme.typography.titleLarge)
            if (instrument.classifier != null) {
                PreferenceSwitch(R.string.assessment_show_pattern, preference.showPattern) { model.setPattern(id, it) }
                Text(stringResource(R.string.assessment_show_pattern_body), style = MaterialTheme.typography.bodySmall)
            }
            PreferenceSwitch(R.string.assessment_instrument_reminders, preference.reminders) { enabled ->
                model.setReminder(id, enabled)
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            for (schedule in state.schedules.filter { it.instrumentId == id && !it.archived }.sortedBy { it.startMinute }) {
                TextButton(onClick = { editing = schedule }) {
                    val mode = if (schedule.randomize) R.string.assessment_schedule_random else R.string.assessment_schedule_fixed
                    Text(stringResource(R.string.assessment_schedule_time, assessmentClock(schedule.startMinute),
                        assessmentClock(schedule.endMinute), stringResource(if (schedule.enabled) mode else R.string.assessment_schedule_disabled)))
                }
            }
            TextButton(onClick = { editing = model.newSchedule(id) }) { Text(stringResource(R.string.assessment_add_schedule)) }
            TextButton(onClick = { model.enable(id, false) }) { Text(stringResource(R.string.assessment_archive)) }
        }
    }
    if (quietDialog) QuietHoursDialog(global, { quietDialog = false }) { start, end ->
        model.quietHours(start, end)
        quietDialog = false
    }
    editing?.let { schedule ->
        val delete: (() -> Unit)? = if (state.schedules.any { it.id == schedule.id && !it.archived }) {
            {
                editing = null
                deleting = schedule
            }
        } else null
        EditSchedule(schedule, dismiss = { editing = null }, delete = delete, save = {
            model.saveSchedule(it)
            editing = null
        })
    }
    deleting?.let { schedule ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.assessment_delete_schedule_title)) },
            text = { Text(stringResource(R.string.assessment_delete_schedule_body)) },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.common_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    model.deleteSchedule(schedule.id)
                    deleting = null
                }) { Text(stringResource(R.string.common_delete)) }
            },
        )
    }
}

@Composable
private fun QuietHoursDialog(global: InstrumentPreference?, dismiss: () -> Unit, save: (Int?, Int?) -> Unit) {
    var enabled by remember { mutableStateOf(global?.quietStartMinute != null) }
    var start by remember { mutableIntStateOf(global?.quietStartMinute ?: 22 * 60) }
    var end by remember { mutableIntStateOf(global?.quietEndMinute ?: 7 * 60) }
    val context = LocalContext.current
    fun choose(minutes: Int, update: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> update(h * 60 + m) }, minutes / 60, minutes % 60,
            DateFormat.is24HourFormat(context)).show()
    }

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.assessment_quiet_hours)) },
        text = {
            Column {
                PreferenceSwitch(R.string.assessment_quiet_hours, enabled) { enabled = it }
                if (enabled) {
                    TextButton(onClick = { choose(start) { start = it } }) {
                        Text(stringResource(R.string.assessment_schedule_start, assessmentClock(start)))
                    }
                    TextButton(onClick = { choose(end) { end = it } }) {
                        Text(stringResource(R.string.assessment_schedule_end, assessmentClock(end)))
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.common_cancel)) } },
        confirmButton = {
            TextButton(enabled = !enabled || start != end,
                onClick = { save(start.takeIf { enabled }, end.takeIf { enabled }) }) {
                Text(stringResource(R.string.common_save))
            }
        },
    )
}

@Composable
private fun EditSchedule(
    original: AssessmentSchedule,
    dismiss: () -> Unit,
    delete: (() -> Unit)?,
    save: (AssessmentSchedule) -> Unit,
) {
    var schedule by remember(original) { mutableStateOf(original) }
    val locale = currentLocale()
    val context = LocalContext.current
    val valid = schedule.days != 0 && schedule.startMinute != schedule.endMinute
    fun chooseTime(minutes: Int, update: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> update(h * 60 + m) }, minutes / 60, minutes % 60,
            DateFormat.is24HourFormat(context)).show()
    }

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.assessment_edit_schedule)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PreferenceSwitch(R.string.assessment_schedule_active, schedule.enabled) { schedule = schedule.copy(enabled = it) }
                TextButton(onClick = { chooseTime(schedule.startMinute) { schedule = schedule.copy(startMinute = it) } }) {
                    Text(stringResource(R.string.assessment_schedule_start, assessmentClock(schedule.startMinute)))
                }
                TextButton(onClick = { chooseTime(schedule.endMinute) { schedule = schedule.copy(endMinute = it) } }) {
                    Text(stringResource(R.string.assessment_schedule_end, assessmentClock(schedule.endMinute)))
                }
                PreferenceSwitch(R.string.assessment_schedule_random, schedule.randomize) { schedule = schedule.copy(randomize = it) }
                for (day in DayOfWeek.entries) {
                    val bit = 1 shl (day.value - 1)
                    val checked = schedule.days and bit != 0
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox,
                            onValueChange = { schedule = schedule.copy(days = schedule.days xor bit) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text(day.getDisplayName(TextStyle.FULL, locale), Modifier.padding(start = 8.dp))
                    }
                }
                if (!valid) Text(stringResource(R.string.assessment_schedule_day_missing))
                if (delete != null) {
                    TextButton(onClick = delete) { Text(stringResource(R.string.assessment_delete_schedule)) }
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.common_cancel)) } },
        confirmButton = { TextButton(enabled = valid, onClick = { save(schedule) }) { Text(stringResource(R.string.common_save)) } },
    )
}

@Composable
internal fun PreferenceSwitch(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.padding(start = 12.dp))
    }
}

internal fun titleFor(state: AssessmentOverview, session: AssessmentSession) =
    state.definitions[session.definitionHash]?.instrument?.title.orEmpty()

@Composable
internal fun SessionLink(session: AssessmentSession, supporting: String, open: (String) -> Unit) {
    TextButton(onClick = { open(session.id) }) {
        Text("${referenceLabel(session)} · ${stringResource(session.status.label())} · $supporting")
    }
}
