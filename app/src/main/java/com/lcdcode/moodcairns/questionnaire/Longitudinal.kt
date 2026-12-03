package com.lcdcode.moodcairns.questionnaire

import java.time.Instant
import java.time.LocalDate

data class Observation(
    val instant: Instant,
    val day: LocalDate,
    val protocolDay: LocalDate?,
    val planned: Boolean,
    val value: Double?,
)

data class DailyScore(val mean: Double, val count: Int, val min: Double, val max: Double)
data class PeriodScore(val mean: Double, val coveredDays: Int)

fun dailyScores(observations: List<Observation>, protocolOnly: Boolean): Map<LocalDate, DailyScore> =
    observations.mapNotNull { sample ->
        val day = if (protocolOnly) sample.protocolDay.takeIf { sample.planned } else sample.day
        val value = sample.value
        if (day == null || value == null) null else day to value
    }.groupBy({ it.first }, { it.second }).mapValues { (_, values) ->
        DailyScore(values.average(), values.size, values.min(), values.max())
    }

fun periodScore(days: Collection<DailyScore>): PeriodScore? =
    days.takeIf { it.isNotEmpty() }?.let { PeriodScore(it.map(DailyScore::mean).average(), it.size) }

fun <T> preferredIssDaily(records: List<T>, isPlanned: (T) -> Boolean, time: (T) -> Long): T? =
    records.filter(isPlanned).maxByOrNull(time) ?: records.maxByOrNull(time)
