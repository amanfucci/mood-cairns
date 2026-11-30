package com.lcdcode.moodcairns.questionnaire

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class LongitudinalAndTimeTest {
    @Test
    fun observedDaysAreWeightedEquallyWithoutImputation() {
        val day = LocalDate.parse("2026-03-01")
        fun sample(hours: Int, date: LocalDate, value: Double?) = Observation(
            Instant.parse("2026-03-01T10:00:00Z").plusSeconds(hours * 3600L), date, date, true, value,
        )
        val observations = listOf(sample(0, day, 1.0), sample(6, day, 3.0), sample(23, day.plusDays(1), 5.0),
            sample(48, day.plusDays(2), null))
        val days = dailyScores(observations, false)
        assertEquals(DailyScore(2.0, 2, 1.0, 3.0), days[day])
        assertEquals(DailyScore(5.0, 1, 5.0, 5.0), days[day.plusDays(1)])
        assertEquals(PeriodScore(3.5, 2), periodScore(days.values))
        val manual = observations.first().copy(value = 99.0, planned = false)
        assertEquals(days, dailyScores(observations + manual, true))
        assertEquals(3, dailyScores(observations + manual, false).getValue(day).count)
    }

    @Test
    fun issChoosesPlannedAndFallsBackToMostRecentManual() {
        val planned = 1L to true
        val oldManual = 2L to false
        val newManual = 3L to false
        assertEquals(planned, preferredIssDaily(listOf(planned, oldManual, newManual), { it.second }, { it.first }))
        assertEquals(newManual, preferredIssDaily(listOf(oldManual, newManual), { it.second }, { it.first }))
    }

    @Test
    fun dstGapsAndOverlapsUseDeterministicOffsets() {
        val berlin = ZoneId.of("Europe/Berlin")
        assertEquals(Instant.parse("2026-03-29T01:00:00Z"), resolveLocal(LocalDateTime.parse("2026-03-29T02:25"), berlin))
        assertEquals(Instant.parse("2026-10-25T00:30:00Z"), resolveLocal(LocalDateTime.parse("2026-10-25T02:30"), berlin))
    }

    @Test
    fun crossMidnightIdentitySurvivesTravelButInstantTracksZone() {
        val protocolDay = LocalDate.parse("2026-11-30")
        val start = LocalTime.of(22, 0)
        val end = LocalTime.of(2, 0)
        val first = requireNotNull(planWindow("distinct", 1, protocolDay, start, end, ZoneId.of("Europe/Rome"), false))
        val second = requireNotNull(planWindow("distinct", 1, protocolDay, start, end, ZoneId.of("America/New_York"), false))
        assertEquals(first.id, second.id)
        assertEquals(Instant.parse("2026-11-30T21:00:00Z"), first.start)
        assertEquals(Instant.parse("2026-12-01T01:00:00Z"), first.end)
        assertEquals(Instant.parse("2026-12-01T03:00:00Z"), second.start)
        assertNotEquals(first.id, planWindow("distinct", 2, protocolDay, start, end, ZoneId.of("Europe/Rome"), false)?.id)
        val randomized = planWindow("other", 1, protocolDay, start, end, ZoneId.of("Europe/Rome"), true)
        assertEquals(randomized, planWindow("other", 1, protocolDay, start, end, ZoneId.of("Europe/Rome"), true))
        assertTrue(randomized!!.fire >= randomized.start && randomized.fire < randomized.end)
    }

    @Test
    fun quietHoursNeverReleaseAnAlarmOutsideItsWindow() {
        val zone = ZoneId.of("UTC")
        val quietStart = LocalTime.of(22, 0)
        val quietEnd = LocalTime.of(7, 0)
        val beforeQuiet = Instant.parse("2026-03-01T21:40:00Z")
        val duringQuiet = Instant.parse("2026-03-01T23:40:00Z")
        val end = Instant.parse("2026-03-02T09:00:00Z")
        assertEquals(beforeQuiet to Instant.parse("2026-03-01T22:00:00Z"),
            permittedAlarm(beforeQuiet, end, quietStart, quietEnd, zone))
        assertEquals(Instant.parse("2026-03-02T07:00:00Z") to end,
            permittedAlarm(duringQuiet, end, quietStart, quietEnd, zone))
        assertNull(permittedAlarm(duringQuiet, Instant.parse("2026-03-02T01:00:00Z"), quietStart, quietEnd, zone))
    }

    @Test
    fun digiBpResearchOffsetsPreserveThePublishedWindows() {
        val wake = LocalTime.of(7, 30)
        val bed = LocalTime.of(23, 0)
        assertEquals(LocalTime.of(5, 30) to LocalTime.of(11, 30), digiBpWindow(wake, bed, true))
        assertEquals(LocalTime.of(19, 0) to LocalTime.of(1, 0), digiBpWindow(wake, bed, false))
    }
}
