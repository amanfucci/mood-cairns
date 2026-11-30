package com.lcdcode.moodcairns.ui.questionnaire

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.data.assessment.SessionStatus
import com.lcdcode.moodcairns.data.assessment.SubmitResult
import com.lcdcode.moodcairns.questionnaire.Pattern
import com.lcdcode.moodcairns.ui.common.displayName

@Composable
fun AssessmentDetailScreen(back: () -> Unit, model: AssessmentDetailModel = hiltViewModel()) {
    val detail by model.state.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val confirmation by model.confirmation.collectAsStateWithLifecycle()
    var current by rememberSaveable { mutableIntStateOf(0) }
    var review by rememberSaveable { mutableStateOf(false) }
    var context by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var revised by remember(model.id) { mutableStateOf<Map<String, Int?>?>(null) }
    var delete by rememberSaveable { mutableStateOf(false) }
    var export by rememberSaveable { mutableStateOf(false) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        it?.let { uri -> model.export(uri, true) }
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let { uri -> model.export(uri, false) }
    }
    val row = detail
    val isDraft = row?.session?.status == SessionStatus.DRAFT
    val safeBack = { if (!busy) back() }
    BackHandler(enabled = busy) {}
    AssessmentPage(
        if (isDraft) R.string.assessment_start else R.string.assessment_result,
        safeBack, scrollKey = "$current/$review/$isDraft/$editing",
    ) {
        ActionError(error)
        if (row == null) return@AssessmentPage
        val instrument = row.frozen.instrument
        Text(instrument.title, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(instrument.recall.label()))
        if (!row.trusted) Text(stringResource(R.string.assessment_experimental))
        Text(stringResource(R.string.assessment_reference, referenceLabel(row.session)))
        if (row.hasOverlap) Text(stringResource(R.string.assessment_overlap_observed))
        if (isDraft || (editing && revised != null)) {
            val answers = if (isDraft) row.answers else checkNotNull(revised)
            val required = instrument.items.filter { it.required }
            Text(stringResource(R.string.assessment_progress, required.count { answers[it.id] != null }, required.size))
            if (!review) {
                val index = current.coerceIn(instrument.items.indices)
                val item = instrument.items[index]
                val format = instrument.format(item)
                if (index == 0) Text(instrument.instructions)
                Text(stringResource(R.string.assessment_item_number, index + 1, instrument.items.size))
                Text(item.text, style = MaterialTheme.typography.titleLarge)
                if (!item.required) Text(stringResource(R.string.assessment_optional))
                Column(Modifier.selectableGroup()) {
                    for (value in format.choices) {
                        val checked = answers[item.id] == value
                        ResponseOption(format.anchors[value]?.let { "$value · $it" } ?: value.toString(), checked, !busy) {
                            if (isDraft) model.answer(item.id, value) else revised = answers + (item.id to value)
                        }
                    }
                    ResponseOption(stringResource(R.string.assessment_skip_item),
                        answers.containsKey(item.id) && answers[item.id] == null, !busy) {
                        if (isDraft) model.answer(item.id, null) else revised = answers + (item.id to null)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = index > 0 && !busy, onClick = { current = index - 1 }) {
                        Text(stringResource(R.string.assessment_previous))
                    }
                    Button(enabled = !busy, onClick = {
                        if (index == instrument.items.lastIndex) review = true else current = index + 1
                    }) { Text(stringResource(if (index == instrument.items.lastIndex) R.string.assessment_review else R.string.assessment_next)) }
                }
                TextButton(enabled = !busy, onClick = { review = true }) { Text(stringResource(R.string.assessment_review)) }
            } else {
                Heading(R.string.assessment_review)
                for ((index, item) in instrument.items.withIndex()) {
                    TextButton(onClick = { current = index; review = false }) {
                        Text("${item.order}. ${item.text} · ${answerLabel(answers, item.id)}")
                    }
                }
                Button(enabled = !busy, onClick = {
                    if (isDraft) model.submit()
                    else model.saveRevision(answers, false) { editing = false; revised = null; review = false }
                }) { Text(stringResource(if (isDraft) R.string.assessment_submit else R.string.assessment_save_revision)) }
            }
            if (isDraft) {
                TextButton(enabled = !busy, onClick = { context = true }) { Text(stringResource(R.string.assessment_context)) }
                TextButton(enabled = !busy, onClick = back) { Text(stringResource(R.string.assessment_save_draft)) }
            } else {
                TextButton(enabled = !busy, onClick = {
                    editing = false
                    revised = null
                    review = false
                }) { Text(stringResource(R.string.common_cancel)) }
            }
        } else {
            Text(stringResource(row.session.status.label()) + " · " + sourceLabel(row.session))
            row.session.completedAt?.let { Text(stringResource(R.string.assessment_completion_time, referenceLabel(row.session, completion = true))) }
            if (row.session.referenceConfirmed) Text(stringResource(R.string.assessment_restarted_late))
            Text(stringResource(R.string.assessment_version, instrument.definitionVersion, instrument.scoringVersion, instrument.locale))
            for (metric in instrument.scores) {
                val value = row.scores.firstOrNull { it.metricId == metric.id }?.value
                Text(metric.title, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.assessment_value_range, metricNumber(value), metricNumber(metric.min), metricNumber(metric.max)))
                metric.interpretation?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            if (row.patternEnabled) row.session.pattern?.let { pattern ->
                Text(stringResource(R.string.assessment_pattern_title, instrument.scoringVersion),
                    style = MaterialTheme.typography.titleMedium)
                Text(stringResource(when (pattern) {
                    Pattern.EUTHYMIC -> R.string.assessment_pattern_euthymic
                    Pattern.DEPRESSIVE -> R.string.assessment_pattern_depressive
                    Pattern.MANIC_HYPOMANIC -> R.string.assessment_pattern_manic
                    Pattern.MIXED -> R.string.assessment_pattern_mixed
                }))
                Text(stringResource(R.string.assessment_pattern_caveat))
            }
            if (row.session.note != null || row.tagIds.isNotEmpty()) {
                Heading(R.string.assessment_context)
                row.session.note?.let { Text(it) }
                for (tag in row.tags.filter { it.id in row.tagIds }) Text(tag.displayName())
            }
            if (row.session.revision > 1) Text(stringResource(R.string.assessment_revision, row.session.revision))
            OutlinedButton(onClick = {
                current = 0
                review = false
                revised = row.answers
                editing = true
            }) { Text(stringResource(R.string.assessment_edit_answers)) }
            OutlinedButton(onClick = { review = !review }) { Text(stringResource(R.string.assessment_review)) }
            if (review) {
                for (item in instrument.items) Text("${item.order}. ${item.text} · ${answerLabel(row.answers, item.id)}")
            }
            Sources(instrument)
            if (model.plaintextAllowed) {
                TextButton(onClick = { export = true }) { Text(stringResource(R.string.assessment_export)) }
            }
        }
        TextButton(enabled = !busy, onClick = { delete = true }) { Text(stringResource(R.string.common_delete)) }
    }

    if (context && row != null && isDraft) {
        ContextDialog(row, { context = false }) { note, tags ->
            model.saveContext(note, tags)
            context = false
        }
    }
    if (delete) {
        AlertDialog(
            onDismissRequest = { delete = false },
            title = { Text(stringResource(R.string.assessment_delete_title)) },
            text = { Text(stringResource(R.string.assessment_delete_body)) },
            dismissButton = { TextButton(onClick = { delete = false }) { Text(stringResource(R.string.common_cancel)) } },
            confirmButton = { TextButton(onClick = { delete = false; model.delete(back) }) { Text(stringResource(R.string.common_delete)) } },
        )
    }
    if (export) ResearchExportDialog({ export = false }) { useCsv ->
        export = false
        model.prepareFilePicker()
        if (useCsv) csv.launch("assessment.csv") else json.launch("assessment.json")
    }
    if (confirmation != null) {
        val partial = confirmation == SubmitResult.ConfirmPartial
        AlertDialog(
            onDismissRequest = model::resetSubmission,
            title = { Text(stringResource(if (partial) R.string.assessment_partial_confirm_title else R.string.assessment_reference_confirm_title)) },
            text = { Text(stringResource(if (partial) R.string.assessment_partial_confirm_body else R.string.assessment_reference_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    val changes = revised
                    if (partial && editing && changes != null) {
                        model.resetSubmission()
                        model.saveRevision(changes, true) { editing = false; revised = null; review = false }
                    } else model.acceptConfirmation()
                }) {
                    Text(stringResource(if (partial) R.string.assessment_submit_partial else R.string.assessment_keep_reference))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    model.resetSubmission()
                    if (!partial) {
                        current = 0
                        review = false
                        model.restart()
                    }
                }) { Text(stringResource(if (partial) R.string.common_cancel else R.string.assessment_restart)) }
            },
        )
    }
}

@Composable
private fun ResponseOption(text: String, selected: Boolean, enabled: Boolean, select: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = select),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(text, Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun answerLabel(answers: Map<String, Int?>, id: String): String {
    val value = answers[id]
    return when {
        value != null -> value.toString()
        answers.containsKey(id) -> stringResource(R.string.assessment_status_skipped)
        else -> stringResource(R.string.assessment_unanswered)
    }
}

@Composable
private fun ContextDialog(row: AssessmentDetail, dismiss: () -> Unit, save: (String, Set<Long>) -> Unit) {
    var note by remember { mutableStateOf(row.session.note.orEmpty()) }
    var tags by remember { mutableStateOf(row.tagIds) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.assessment_context)) },
        text = {
            Column {
                OutlinedTextField(note, { note = it.take(4000) }, label = { Text(stringResource(R.string.assessment_note)) })
                Box(Modifier.heightIn(max = 220.dp)) {
                    androidx.compose.foundation.lazy.LazyColumn {
                        items(row.tags.size) { index ->
                            val tag = row.tags[index]
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .toggleable(tag.id in tags, role = Role.Checkbox,
                                        onValueChange = { checked -> tags = if (checked) tags + tag.id else tags - tag.id }),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(tag.id in tags, onCheckedChange = null)
                                Text(tag.displayName(), Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { save(note, tags) }) { Text(stringResource(R.string.common_save)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
