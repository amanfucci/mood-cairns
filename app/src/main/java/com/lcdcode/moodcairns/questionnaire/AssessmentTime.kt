package com.lcdcode.moodcairns.questionnaire

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.Duration
import java.util.UUID
import kotlin.random.Random

data class PlannedWindow(val id: String, val start: Instant, val end: Instant, val fire: Instant)

/** Earlier offset for an overlap; snap gaps to the first actual local time. */
fun resolveLocal(local: LocalDateTime, zone: ZoneId): Instant {
    val offset = zone.rules.getValidOffsets(local).firstOrNull()
    return if (offset != null) local.toInstant(offset) else zone.rules.getTransition(local).instant
}

fun planWindow(
    scheduleId: String,
    revision: Int,
    day: LocalDate,
    start: LocalTime,
    end: LocalTime,
    zone: ZoneId,
    randomize: Boolean,
): PlannedWindow? {
    val id = UUID.nameUUIDFromBytes("$scheduleId/$revision/$day".toByteArray(Charsets.UTF_8))
    val startInstant = resolveLocal(day.atTime(start), zone)
    val endDay = if (end > start) day else day.plusDays(1)
    val endInstant = resolveLocal(endDay.atTime(end), zone)
    val seconds = Duration.between(startInstant, endInstant).seconds
    if (seconds <= 0) return null
    val delay = if (randomize) Random(id.mostSignificantBits).nextLong(seconds) else 0
    return PlannedWindow(id.toString(), startInstant, endInstant, startInstant.plusSeconds(delay))
}

/** A single quiet interval repeated in local time, including windows crossing midnight. */
fun permittedAlarm(
    planned: Instant,
    deadline: Instant,
    quietFrom: LocalTime?,
    quietTo: LocalTime?,
    zone: ZoneId,
): Pair<Instant, Instant>? {
    if (quietFrom == null || quietTo == null) return planned to deadline
    val date = planned.atZone(zone).toLocalDate()
    val windows = (-1L..2L).map { offset ->
        val day = date.plusDays(offset)
        val start = resolveLocal(day.atTime(quietFrom), zone)
        val endDay = if (quietTo > quietFrom) day else day.plusDays(1)
        start to resolveLocal(endDay.atTime(quietTo), zone)
    }
    val start = windows.firstOrNull { (from, to) -> planned >= from && planned < to }?.second ?: planned
    if (start >= deadline) return null
    val nextQuiet = windows.map { it.first }.firstOrNull { it > start }
    return start to if (nextQuiet == null) deadline else minOf(deadline, nextQuiet)
}

/** Optional research protocol offsets for a fixed-time or user-supplied wake/sleep reference. */
fun digiBpWindow(wake: LocalTime, bedtime: LocalTime, isMorning: Boolean): Pair<LocalTime, LocalTime> =
    if (isMorning) wake.minusHours(2) to wake.plusHours(4)
    else bedtime.minusHours(4) to bedtime.plusHours(2)
