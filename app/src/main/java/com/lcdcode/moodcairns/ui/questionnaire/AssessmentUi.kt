package com.lcdcode.moodcairns.ui.questionnaire

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.data.assessment.AssessmentSession
import com.lcdcode.moodcairns.data.assessment.SessionSource
import com.lcdcode.moodcairns.data.assessment.SessionStatus
import com.lcdcode.moodcairns.questionnaire.Recall
import com.lcdcode.moodcairns.ui.common.currentLocale
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

enum class AssessmentTab(@StringRes val title: Int) {
    TODAY(R.string.assessment_today),
    HISTORY(R.string.assessment_history),
    ANALYTICS(R.string.assessment_analytics),
    ABC(R.string.abc_title),
    SETTINGS(R.string.assessment_settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssessmentPage(
    @StringRes title: Int,
    back: (() -> Unit)? = null,
    tab: AssessmentTab? = null,
    openTab: (AssessmentTab) -> Unit = {},
    scrollKey: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    LaunchedEffect(scrollKey) { if (scrollKey != null) scroll.scrollTo(0) }
    AssessmentScaffold(title, back, tab, openTab, actions) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssessmentScaffold(
    @StringRes title: Int,
    back: (() -> Unit)? = null,
    tab: AssessmentTab? = null,
    openTab: (AssessmentTab) -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title)) },
                actions = actions,
                navigationIcon = {
                    if (back != null) {
                        IconButton(onClick = back) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (tab != null) {
                SecondaryTabRow(selectedTabIndex = tab.ordinal) {
                    AssessmentTab.entries.forEach { option ->
                        Tab(selected = tab == option, onClick = { openTab(option) },
                            text = {
                                Text(
                                    stringResource(option.title),
                                    style = MaterialTheme.typography.labelMedium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                )
                            })
                    }
                }
            }
        },
        content = content,
    )
}

@Composable
internal fun Heading(@StringRes id: Int) {
    Text(stringResource(id), style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun ActionError(error: Boolean) {
    if (error) Text(stringResource(R.string.assessment_error), color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun assessmentClock(minutes: Int): String =
    LocalTime.ofSecondOfDay(minutes * 60L)
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(currentLocale()))

@Composable
internal fun referenceLabel(session: AssessmentSession, completion: Boolean = false): String =
    Instant.ofEpochMilli(if (completion) checkNotNull(session.completedAt) else session.referenceAt)
        .atOffset(ZoneOffset.ofTotalSeconds(if (completion) checkNotNull(session.completionOffsetSeconds) else session.offsetSeconds))
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(currentLocale()))

@Composable
internal fun metricNumber(value: Double?): String =
    if (value == null) stringResource(R.string.assessment_value_missing)
    else NumberFormat.getNumberInstance(currentLocale()).apply { maximumFractionDigits = 2 }.format(value)

@StringRes
internal fun Recall.label(): Int = when (this) {
    Recall.PAST_24_HOURS -> R.string.assessment_recall_24h
    Recall.MOMENTARY -> R.string.assessment_recall_momentary
    Recall.UNKNOWN -> R.string.assessment_recall_unknown
}

@StringRes
internal fun SessionStatus.label(): Int = when (this) {
    SessionStatus.DRAFT -> R.string.assessment_status_draft
    SessionStatus.COMPLETE -> R.string.assessment_status_complete
    SessionStatus.PARTIAL -> R.string.assessment_status_partial
}

@Composable
internal fun sourceLabel(session: AssessmentSession): String {
    val source = stringResource(
        if ((session.originalSource ?: session.source) == SessionSource.SCHEDULED) R.string.assessment_source_scheduled
        else R.string.assessment_source_manual,
    )
    return if (session.source == SessionSource.IMPORT) stringResource(R.string.assessment_source_imported, source)
        else source
}

@Composable
internal fun Sources(instrument: com.lcdcode.moodcairns.questionnaire.Instrument) {
    Heading(R.string.assessment_sources)
    Text(instrument.population)
    Text(instrument.limitations)
    for (url in instrument.citations) SourceLink(url)
}

@Composable
internal fun SourceLink(url: String) {
    val color = MaterialTheme.colorScheme.primary
    Text(buildAnnotatedString {
        withLink(LinkAnnotation.Url(url, TextLinkStyles(style = SpanStyle(color = color,
            textDecoration = TextDecoration.Underline)))) { append(url) }
    }, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun ResearchExportDialog(onDismiss: () -> Unit, choose: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.assessment_export)) },
        text = { Text(stringResource(R.string.assessment_export_notice)) },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
        confirmButton = {
            Row {
                TextButton(onClick = { choose(true) }) { Text("CSV") }
                TextButton(onClick = { choose(false) }) { Text("JSON") }
            }
        },
    )
}
