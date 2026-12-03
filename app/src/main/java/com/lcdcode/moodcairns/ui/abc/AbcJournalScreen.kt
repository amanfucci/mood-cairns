package com.lcdcode.moodcairns.ui.abc

import android.icu.text.ListFormatter
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.data.abc.AbcEmotion
import com.lcdcode.moodcairns.data.abc.AbcEntry
import com.lcdcode.moodcairns.ui.common.currentLocale
import com.lcdcode.moodcairns.ui.questionnaire.AssessmentPage
import com.lcdcode.moodcairns.ui.questionnaire.AssessmentScaffold
import com.lcdcode.moodcairns.ui.questionnaire.AssessmentTab
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AbcJournalScreen(
    openTab: (AssessmentTab) -> Unit,
    openEditor: (String?) -> Unit,
    model: AbcJournalViewModel = hiltViewModel(),
) {
    val entries by model.entries.collectAsStateWithLifecycle()
    val failed by model.failed.collectAsStateWithLifecycle()
    AssessmentScaffold(R.string.abc_title, tab = AssessmentTab.ABC, openTab = openTab) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(stringResource(R.string.abc_intro), style = MaterialTheme.typography.bodyLarge)
            }
            item {
                Button(onClick = { openEditor(null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.abc_new))
                }
            }
            when {
                failed -> item { AbcError() }
                entries == null -> item { Text(stringResource(R.string.common_loading)) }
                entries.orEmpty().isEmpty() -> item { Text(stringResource(R.string.abc_empty)) }
                else -> items(entries.orEmpty(), key = { it.id }) { entry ->
                    AbcHistoryCard(entry) { openEditor(entry.id) }
                }
            }
        }
    }
}

@Composable
private fun AbcHistoryCard(entry: AbcEntry, open: () -> Unit) {
    val date = Instant.ofEpochMilli(entry.createdAt).atZone(ZoneId.systemDefault())
    val timestamp = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(currentLocale()).format(date)
    val emotions = emotionList(entry)
    val preview = sequenceOf(
        entry.activation, entry.thought, entry.consequence, entry.thoughtEmotionLink,
        entry.balancedResponse, entry.supportingEvidence, entry.conflictingEvidence,
    ).firstOrNull(String::isNotBlank)?.trim()
    Card(onClick = open, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(timestamp, style = MaterialTheme.typography.labelLarge)
            preview?.let { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            if (emotions.isNotEmpty()) {
                Text(emotions, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AbcEditorScreen(onBack: () -> Unit, model: AbcEditorViewModel = hiltViewModel()) {
    val draft by model.draft.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val failed by model.failed.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val requestBack: () -> Unit = {
        if (!busy) {
            if (model.hasChanges) confirmDiscard = true else onBack()
        }
    }
    BackHandler(onBack = requestBack)
    AssessmentPage(
        title = if (model.isNew) R.string.abc_new else R.string.abc_edit,
        back = requestBack,
        actions = {
            TextButton(
                enabled = !busy && draft?.hasContent() == true,
                onClick = { model.save(onBack) },
            ) { Text(stringResource(R.string.common_save)) }
        },
    ) {
        if (failed) AbcError()
        val entry = draft
        if (entry == null) {
            if (!failed) Text(stringResource(R.string.common_loading))
            return@AssessmentPage
        }
        Text(stringResource(R.string.abc_editor_intro), style = MaterialTheme.typography.bodyMedium)
        AbcSection(R.string.abc_activation, R.string.abc_activation_help) {
            AbcField(R.string.abc_situation, entry.activation, busy) { text ->
                model.edit { it.copy(activation = text) }
            }
        }
        AbcSection(R.string.abc_belief, R.string.abc_belief_help) {
            AbcField(R.string.abc_thought, entry.thought, busy) { text ->
                model.edit { it.copy(thought = text) }
            }
        }
        AbcSection(R.string.abc_consequences, R.string.abc_emotions_help) {
            val selected = entry.emotions
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AbcEmotion.entries.forEach { emotion ->
                    FilterChip(
                        selected = emotion in selected,
                        enabled = !busy,
                        onClick = { model.edit { it.toggle(emotion) } },
                        label = { Text(stringResource(emotion.label)) },
                    )
                }
            }
            AbcField(R.string.abc_other_emotion, entry.otherEmotion, busy, AbcEntry.EMOTION_LIMIT) { text ->
                model.edit { it.copy(otherEmotion = text) }
            }
            AbcField(R.string.abc_action, entry.consequence, busy) { text ->
                model.edit { it.copy(consequence = text) }
            }
        }
        AbcSection(R.string.abc_link, R.string.abc_link_help) {
            val labels = emotionList(entry)
            if (entry.thought.isNotBlank() && labels.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Text(
                        stringResource(R.string.abc_link_preview, entry.thought.trim(), labels),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            AbcField(R.string.abc_link_note, entry.thoughtEmotionLink, busy) { text ->
                model.edit { it.copy(thoughtEmotionLink = text) }
            }
        }
        AbcSection(R.string.abc_confutation, R.string.abc_confutation_help) {
            AbcField(R.string.abc_evidence_for, entry.supportingEvidence, busy) { text ->
                model.edit { it.copy(supportingEvidence = text) }
            }
            AbcField(R.string.abc_evidence_against, entry.conflictingEvidence, busy) { text ->
                model.edit { it.copy(conflictingEvidence = text) }
            }
            AbcField(R.string.abc_balanced_response, entry.balancedResponse, busy) { text ->
                model.edit { it.copy(balancedResponse = text) }
            }
        }
        if (!model.isNew) {
            TextButton(enabled = !busy, onClick = { confirmDelete = true }) {
                Text(stringResource(R.string.abc_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmDiscard) {
        AbcConfirm(R.string.abc_discard, R.string.abc_discard_body, R.string.abc_discard_action,
            dismiss = { confirmDiscard = false }, confirm = onBack)
    }
    if (confirmDelete) {
        AbcConfirm(R.string.abc_delete, R.string.abc_delete_body, R.string.common_delete,
            dismiss = { confirmDelete = false }, confirm = {
                confirmDelete = false
                model.delete(onBack)
            })
    }
}

@Composable
private fun AbcSection(
    @StringRes title: Int,
    @StringRes help: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(help), style = MaterialTheme.typography.bodyMedium)
            content()
        }
    }
}

@Composable
private fun AbcField(
    @StringRes label: Int,
    value: String,
    busy: Boolean,
    limit: Int = AbcEntry.NOTE_LIMIT,
    update: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> if (text.length <= limit) update(text) },
        label = { Text(stringResource(label)) },
        modifier = Modifier.fillMaxWidth(),
        enabled = !busy,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        minLines = 2,
        maxLines = 5,
    )
}

@Composable
private fun AbcConfirm(
    @StringRes title: Int,
    @StringRes body: Int,
    @StringRes action: Int,
    dismiss: () -> Unit,
    confirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = confirm) { Text(stringResource(action)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun AbcError() {
    Text(stringResource(R.string.abc_error), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun emotionList(entry: AbcEntry): String {
    val labels = entry.emotions.map { stringResource(it.label) }.toMutableList()
    entry.otherEmotion.trim().takeIf(String::isNotEmpty)?.let(labels::add)
    return ListFormatter.getInstance(currentLocale()).format(labels)
}

private val AbcEmotion.label: Int
    get() = when (this) {
        AbcEmotion.JOY -> R.string.abc_emotion_joy
        AbcEmotion.CALM -> R.string.abc_emotion_calm
        AbcEmotion.RELIEF -> R.string.abc_emotion_relief
        AbcEmotion.HOPE -> R.string.abc_emotion_hope
        AbcEmotion.SADNESS -> R.string.abc_emotion_sadness
        AbcEmotion.LONELINESS -> R.string.abc_emotion_loneliness
        AbcEmotion.FEAR -> R.string.abc_emotion_fear
        AbcEmotion.ANXIETY -> R.string.abc_emotion_anxiety
        AbcEmotion.ANGER -> R.string.abc_emotion_anger
        AbcEmotion.FRUSTRATION -> R.string.abc_emotion_frustration
        AbcEmotion.SHAME -> R.string.abc_emotion_shame
        AbcEmotion.GUILT -> R.string.abc_emotion_guilt
        AbcEmotion.JEALOUSY -> R.string.abc_emotion_jealousy
        AbcEmotion.DISGUST -> R.string.abc_emotion_disgust
        AbcEmotion.SURPRISE -> R.string.abc_emotion_surprise
    }
