package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Findings from the second outside review of 0.6.2. */
class SecondReviewTest {
    private val athens = ZoneId.of("Europe/Athens")

    @Test fun countdownUsesRealTimeAcrossSpringForward() {
        // 28 Mar 2027: Athens clocks jump from 03:00 to 04:00. 02:40 -> 04:10 is 30 real minutes.
        val day = LocalDate.of(2027, 3, 28)
        val now = ZonedDateTime.of(day, LocalTime.of(2, 40), athens).toInstant()
        val mins = ReminderCountdown.minutesUntil(day, LocalTime.of(4, 10), now, athens)
        assertEquals(30L, mins)
        assertEquals("in 30 min", ReminderCountdown.relative(mins, day))
    }

    @Test fun reminderFiresAtTheSameInstantTheCountdownMeasures() {
        val day = LocalDate.of(2027, 3, 28)
        val e = Entry(id = "dst", title = "Early flight", date = day, time = LocalTime.of(4, 10), reminders = listOf(30))
        val fire = e.triggerInstantsOn(day, athens).single()
        assertEquals(LocalDateTime.of(2027, 3, 28, 2, 40), LocalDateTime.ofInstant(fire, athens))
        assertEquals(30L, ReminderCountdown.minutesUntil(day, LocalTime.of(4, 10), fire, athens))
    }

    @Test fun countdownAcrossFallBack() {
        // 31 Oct 2027: Athens clocks go back from 04:00 to 03:00. 02:30 -> 04:30 is 3 real hours.
        val day = LocalDate.of(2027, 10, 31)
        val now = ZonedDateTime.of(day, LocalTime.of(2, 30), athens).toInstant()
        val mins = ReminderCountdown.minutesUntil(day, LocalTime.of(4, 30), now, athens)
        assertEquals(180L, mins)
        assertEquals("in 3 h 0 min", ReminderCountdown.relative(mins, day))
    }

    @Test fun countdownOnAnOrdinaryDayIsUnchanged() {
        val day = LocalDate.of(2026, 12, 7)
        val now = ZonedDateTime.of(day, LocalTime.of(9, 0), athens).toInstant()
        assertEquals("in 1 h 15 min", ReminderCountdown.relative(ReminderCountdown.minutesUntil(day, LocalTime.of(10, 15), now, athens), day))
        assertEquals("on Tue 8 Dec", ReminderCountdown.relative(ReminderCountdown.minutesUntil(day.plusDays(1), LocalTime.of(10, 15), now, athens), day.plusDays(1)))
    }

    @Test fun wrapMoveExpiresAtMidnight() {
        val monday = LocalDate.of(2026, 12, 7)
        assertFalse(Wrap.isMoveExpired(monday, monday))
        assertTrue(Wrap.isMoveExpired(monday, monday.plusDays(1)))
        assertTrue(Wrap.isMoveExpired(null, monday))
    }

    @Test fun lateTapWouldHaveMovedTheWrongDay() {
        // Why the check matters: run on Tuesday, a move of Monday's list lands on Wednesday.
        val monday = LocalDate.of(2026, 12, 7)
        val task = Entry(id = "t1", title = "Send the deck", date = monday)
        val (change, _) = Wrap.moveListed(listOf(task), listOf("t1"), monday)
        assertEquals(monday.plusDays(1), change.upserts.single().date)
        assertTrue(Wrap.isMoveExpired(monday, monday.plusDays(1)))
    }

    @Test fun wrapNotificationTimesOutAtMidnight() {
        val now = ZonedDateTime.of(LocalDate.of(2026, 12, 7), LocalTime.of(19, 0), athens).toInstant()
        assertEquals(5 * 3600_000L, Wrap.millisUntilMidnight(now, athens))
        val lastSecond = Instant.parse("2026-12-07T21:59:59Z") // 23:59:59 in Athens
        assertEquals(1000L, Wrap.millisUntilMidnight(lastSecond, athens))
    }

    @Test fun coverCountdownUsesRealTimeAcrossSpringForward() {
        val day = LocalDate.of(2027, 3, 28)
        val parts = Countdown.parts(LocalDateTime.of(day, LocalTime.of(2, 40)), LocalDateTime.of(day, LocalTime.of(4, 10)), zone = athens)
        assertEquals("30:00", parts.big)
    }
}
