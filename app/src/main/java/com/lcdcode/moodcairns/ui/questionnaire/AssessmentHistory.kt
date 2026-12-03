package com.lcdcode.moodcairns.ui.questionnaire

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.data.assessment.*
import com.lcdcode.moodcairns.questionnaire.*
import com.lcdcode.moodcairns.ui.common.currentLocale
import com.lcdcode.moodcairns.ui.common.displayName
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import androidx.compose.ui.graphics.Color
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

@Composable
fun AssessmentHistory(
    openTab: (AssessmentTab) -> Unit,
    openSession: (String) -> Unit,
    model: AssessmentOverviewModel = hiltViewModel(),
) {
    val state by model.overview.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    var instrument by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<SessionStatus?>(null) }
    var source by remember { mutableStateOf<SessionSource?>(null) }
    var tag by remember { mutableStateOf<Long?>(null) }
    var range by remember { mutableStateOf<ClosedRange<LocalDate>?>(null) }
    var dateDialog by remember { mutableStateOf(false) }
    var export by remember { mutableStateOf(false) }
    var closedDays by remember { mutableStateOf(emptySet<String>()) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        it?.let { uri -> model.export(uri, true) }
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let { uri -> model.export(uri, false) }
    }
    val all = stringResource(R.string.assessment_filter_all)
    val today = model.now.atZone(model.zone).toLocalDate()
    val tagsBySession = state.tagLinks.groupBy { it.sessionId }
    val dates = state.sessions.filter {
        (range == null || LocalDate.parse(it.localDate) in checkNotNull(range)) &&
            (instrument == null || state.definitions[it.definitionHash]?.instrument?.instrumentId == instrument) &&
            (status == null || it.status == status) &&
            (source == null || it.source == source) &&
            (tag == null || tagsBySession[it.id].orEmpty().any { link -> link.tagId == tag })
    }.groupBy { it.localDate }.toSortedMap(reverseOrder())
    AssessmentPage(R.string.assessment_history, tab = AssessmentTab.HISTORY, openTab = openTab) {
        ActionError(error)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(instrument == null, { instrument = null }, { Text(all) })
            state.definitions.values.distinctBy { it.instrument.instrumentId }.forEach {
                val id = it.instrument.instrumentId
                FilterChip(instrument == id, { instrument = id }, { Text(it.instrument.title) })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(status == null, { status = null }, { Text(all) })
            SessionStatus.entries.forEach {
                FilterChip(status == it, { status = it }, { Text(stringResource(it.label())) })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(source == null, { source = null }, { Text(all) })
            for ((type, label) in listOf(
                SessionSource.MANUAL to R.string.assessment_source_manual,
                SessionSource.SCHEDULED to R.string.assessment_source_scheduled,
                SessionSource.IMPORT to R.string.assessment_source_restored,
            )) {
                FilterChip(source == type, { source = type }, { Text(stringResource(label)) })
            }
        }
        if (state.tags.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(tag == null, { tag = null }, { Text(all) })
                state.tags.forEach {
                    FilterChip(tag == it.id, { tag = it.id }, { Text(it.displayName()) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { dateDialog = true }) { Text(stringResource(R.string.assessment_range)) }
            if (range != null) TextButton(onClick = { range = null }) { Text(all) }
        }
        range?.let { Text("${it.start} – ${it.endInclusive}") }
        if (model.plaintextAllowed) {
            TextButton(onClick = { export = true }) { Text(stringResource(R.string.assessment_export_all)) }
        }
        if (dates.isEmpty()) Text(stringResource(R.string.assessment_empty))
        for ((day, records) in dates) {
            TextButton(onClick = { closedDays = if (day in closedDays) closedDays - day else closedDays + day }) {
                Text(LocalDate.parse(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(currentLocale())))
            }
            if (day !in closedDays) {
                for (session in records) SessionLink(session, "${titleFor(state, session)} · ${sourceLabel(session)}", openSession)
            }
        }
    }
    if (dateDialog) DateDialog(range ?: (today.minusDays(6)..today), { dateDialog = false }) {
        range = it
        dateDialog = false
    }
    if (export) ResearchExportDialog({ export = false }) { useCsv ->
        export = false
        model.prepareFilePicker()
        if (useCsv) csv.launch("assessments.csv") else json.launch("assessments.json")
    }
}

@Composable
fun AssessmentAnalytics(
    openTab: (AssessmentTab) -> Unit,
    model: AssessmentOverviewModel = hiltViewModel(),
) {
    val state by model.overview.collectAsStateWithLifecycle()
    val now by model.time.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val today = now.atZone(model.zone).toLocalDate()
    var scope by remember { mutableStateOf(7L) }
    var custom by remember { mutableStateOf<ClosedRange<LocalDate>?>(null) }
    var showDateDialog by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    var plannedOnly by remember { mutableStateOf(false) }
    val dates = custom ?: (today.minusDays(scope - 1)..today)
    val daysInRange = (ChronoUnit.DAYS.between(dates.start, dates.endInclusive) + 1).toInt()
    val versions = state.definitions.values
    val current = versions.firstOrNull { it.hash == selected } ?: versions.firstOrNull()
    val instrument = current?.instrument
    val occurrences = state.occurrences.associateBy { it.id }
    val scheduleById = state.schedules.associateBy { it.id }
    val records = state.sessions.filter {
        it.status != SessionStatus.DRAFT && it.definitionHash == current?.hash &&
            if (plannedOnly) {
                val occurrence = occurrences[it.occurrenceId]
                occurrence?.status == OccurrenceStatus.COMPLETED && LocalDate.parse(occurrence.protocolDay) in dates
            } else {
                LocalDate.parse(it.localDate) in dates
            }
    }
    val iss = instrument?.instrumentId == "iss"
    val dailyRecords = if (iss && daysInRange > 1) {
        val byDay = records.groupBy {
            occurrences[it.occurrenceId]?.protocolDay?.takeIf { day -> LocalDate.parse(day) in dates } ?: it.localDate
        }
        byDay.values.mapNotNull { day -> preferredIssDaily(
            day.filter { it.occurrenceId == null || occurrences[it.occurrenceId]?.status == OccurrenceStatus.COMPLETED },
            { it.occurrenceId != null }, { it.completedAt ?: it.referenceAt },
        ) }
    } else records
    val scoresBySession = state.scores.groupBy { it.sessionId }
    val past = state.occurrences.filter {
        it.windowEnd <= now.toEpochMilli() && it.status != OccurrenceStatus.CANCELLED &&
            LocalDate.parse(it.protocolDay) in dates && scheduleById[it.scheduleId]?.instrumentId == instrument?.instrumentId
    }

    AssessmentPage(R.string.assessment_analytics, tab = AssessmentTab.ANALYTICS, openTab = openTab) {
        ActionError(error)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((length, label) in listOf(1L to R.string.assessment_period_day, 7L to R.string.assessment_period_week,
                30L to R.string.assessment_period_month, 0L to R.string.assessment_period_custom)) {
                FilterChip((if (custom != null) 0L else scope) == length, onClick = {
                    if (length == 0L) showDateDialog = true else { scope = length; custom = null }
                }, label = { Text(stringResource(label)) })
            }
        }
        Text("${dates.start} – ${dates.endInclusive}")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            versions.forEach {
                FilterChip(current?.hash == it.hash, onClick = { selected = it.hash; hidden = emptySet() },
                    label = { Text("${it.instrument.title} · ${it.instrument.definitionVersion} · ${it.instrument.locale}") })
            }
        }
        PreferenceSwitch(R.string.assessment_filter_planned, plannedOnly) { plannedOnly = it }
        if (past.isNotEmpty() && dates.endInclusive < today) {
            Text(stringResource(R.string.assessment_adherence, past.count { it.status == OccurrenceStatus.COMPLETED }, past.size,
                past.count { it.status == OccurrenceStatus.SKIPPED }, past.count { it.status.active || it.status == OccurrenceStatus.EXPIRED }))
        }
        if (instrument == null || dailyRecords.isEmpty()) Text(stringResource(R.string.assessment_empty))
        if (instrument == null) return@AssessmentPage
        if (iss) Text(stringResource(R.string.assessment_overlap))
        else Text(stringResource(R.string.assessment_sample_mean))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            instrument.scores.forEach { metric ->
                FilterChip(metric.id !in hidden, { hidden = if (metric.id in hidden) hidden - metric.id else hidden + metric.id },
                    label = { Text(metric.title) })
            }
        }
        for (metric in instrument.scores.filter { it.id !in hidden }) {
            Text(metric.title, style = MaterialTheme.typography.titleMedium)
            val observations = dailyRecords.map { row ->
                val occurrence = occurrences[row.occurrenceId]
                Observation(Instant.ofEpochMilli(row.referenceAt), LocalDate.parse(row.localDate),
                    occurrence?.protocolDay?.let(LocalDate::parse), occurrence?.status == OccurrenceStatus.COMPLETED,
                    scoresBySession[row.id]?.firstOrNull { it.metricId == metric.id }?.value)
            }
            val days = dailyScores(observations, plannedOnly || instrument.instrumentId == "digibp")
            if (daysInRange == 1) {
                AssessmentPoints(metric, dates.start, model.zone, observations.mapNotNull { sample ->
                    sample.value?.let { sample.instant to it }
                }, emptyMap())
                if (iss) {
                    for ((index, sample) in observations.withIndex()) {
                        Text("${referenceLabel(dailyRecords[index])} · ${metricNumber(sample.value)}")
                    }
                } else {
                    val sample = days.values.firstOrNull()
                    if (sample != null) Text(stringResource(R.string.assessment_summary_line, metricNumber(sample.mean),
                        sample.count, metricNumber(sample.min), metricNumber(sample.max)))
                }
            } else {
                val period = periodScore(days.values)
                if (period != null && !iss) Text(stringResource(R.string.assessment_period_summary, metricNumber(period.mean), period.coveredDays, daysInRange))
                AssessmentPoints(metric, dates.start, model.zone, emptyList(), days)
                for ((day, sample) in days.toSortedMap()) Text("$day · ${metricNumber(sample.mean)} · n=${sample.count}")
            }
            if (observations.none { it.value != null }) Text(stringResource(R.string.assessment_value_missing))
        }
    }
    if (showDateDialog) DateDialog(dates, { showDateDialog = false }) {
        custom = it
        showDateDialog = false
    }
}

@Composable
private fun AssessmentPoints(
    metric: Metric,
    firstDay: LocalDate,
    zone: ZoneId,
    intraday: List<Pair<Instant, Double>>,
    days: Map<LocalDate, DailyScore>,
) {
    val minInstant = intraday.minOfOrNull { it.first }?.atZone(zone)?.toLocalDate()?.atStartOfDay(zone)?.toInstant()
    val points = if (minInstant == null) {
        days.map { (day, score) -> ChronoUnit.DAYS.between(firstDay, day).toDouble() to score.mean }
    } else {
        intraday.map { (instant, score) -> Duration.between(minInstant, instant).toMillis() / 60_000.0 to score }
    }.sortedBy { it.first }
    if (points.isEmpty()) return
    val producer = remember { CartesianChartModelProducer() }
    // Individual point series preserve simultaneous values and deliberately leave missing days as gaps.
    val pointsByX = points.groupBy { it.first }
    val grouped = if (pointsByX.values.any { it.size > 1 }) {
        val max = pointsByX.values.maxOf { it.size }
        (0 until max).map { index -> pointsByX.values.mapNotNull { atX -> atX.getOrNull(index) } }
    } else listOf(points)
    LaunchedEffect(points) {
        producer.runTransaction {
            lineSeries {
                for (values in grouped) series(values.map { it.first }, values.map { it.second })
            }
        }
    }
    val color = MaterialTheme.colorScheme.primary
    val marker = rememberShapeComponent(fill = fill(color), shape = CorneredShape.Pill)
    val line = remember(color, marker) {
        LineCartesianLayer.Line(fill = LineCartesianLayer.LineFill.single(fill(Color.Transparent)), areaFill = null,
            pointProvider = LineCartesianLayer.PointProvider.single(LineCartesianLayer.Point(marker, sizeDp = 7f)))
    }
    val locale = currentLocale()
    val formatter = CartesianValueFormatter { _, x, _ ->
        if (minInstant == null) firstDay.plusDays(x.toLong()).format(DateTimeFormatter.ofPattern("MMM d", locale))
        else minInstant.plusSeconds((x * 60).toLong()).atZone(zone)
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(lineProvider = LineCartesianLayer.LineProvider.series(line),
                rangeProvider = CartesianLayerRangeProvider.fixed(minY = metric.min, maxY = metric.max)),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = formatter),
            getXStep = { if (minInstant == null) 1.0 else 60.0 },
        ),
        modelProducer = producer,
        modifier = Modifier.fillMaxWidth().height(170.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(
    initial: ClosedRange<LocalDate>,
    dismiss: () -> Unit,
    choose: (ClosedRange<LocalDate>) -> Unit,
) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial.start.toEpochDay() * MILLIS_PER_DAY,
        initialSelectedEndDateMillis = initial.endInclusive.toEpochDay() * MILLIS_PER_DAY,
    )
    DatePickerDialog(
        onDismissRequest = dismiss,
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.common_cancel)) } },
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null && state.selectedEndDateMillis != null,
                onClick = {
                    val start = checkNotNull(state.selectedStartDateMillis) / MILLIS_PER_DAY
                    val end = checkNotNull(state.selectedEndDateMillis) / MILLIS_PER_DAY
                    choose(LocalDate.ofEpochDay(start)..LocalDate.ofEpochDay(end))
                },
            ) { Text(stringResource(R.string.common_save)) }
        },
    ) { DateRangePicker(state, modifier = Modifier.heightIn(max = 500.dp)) }
}

private const val MILLIS_PER_DAY = 86_400_000L
