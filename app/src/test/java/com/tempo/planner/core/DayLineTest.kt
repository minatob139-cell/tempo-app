package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DayLineTest {
    private val today = LocalDate.of(2026, 12, 7)
    private val now = LocalDateTime.of(today, LocalTime.of(10, 30))
    private fun at(id: String, h: Int, m: Int = 0, day: LocalDate = today, done: Boolean = false) =
        Entry(id = id, title = id, date = day, time = LocalTime.of(h, m), completedDates = if (done) setOf(day) else emptySet())

    @Test fun stripRunsFromSixToMidnightWithNowLineOnToday() {
        val line = DayLine.line(listOf(at("a", 9), at("b", 11)), today, now)
        assertEquals(6, line.startHour)
        assertEquals(630, line.nowMinute)
        assertEquals(listOf(6, 9, 12, 15, 18, 21), line.labels)
        assertEquals(0f, line.fraction(6 * 60), 0.0001f)
        assertEquals(1f, line.fraction(24 * 60), 0.0001f)
        assertEquals(0.5f, line.fraction(15 * 60), 0.0001f)
    }

    @Test fun earlyAppointmentStretchesTheStripBackOnAMultipleOfThree() {
        val line = DayLine.line(listOf(at("flight", 4, 45)), today, now)
        assertEquals(3, line.startHour)
        assertEquals(listOf(3, 6, 9, 12, 15, 18, 21), line.labels)
        // Never earlier than midnight; something before 3 starts the strip at 0.
        assertEquals(0, DayLine.line(listOf(at("x", 1)), today, now).startHour)
    }

    @Test fun blocksKeepDialStatesAndPositionsClampToTheStrip() {
        val line = DayLine.line(listOf(at("a", 9), at("b", 11), at("c", 15)), today, now)
        assertEquals(listOf(Dial.State.DONE, Dial.State.NEXT, Dial.State.LATER), line.blocks.map { it.state })
        assertEquals(0f, line.fraction(60), 0.0001f) // 01:00 is before the strip starts
    }

    @Test fun noNowLineOnOtherDays() {
        assertNull(DayLine.line(listOf(at("a", 9, day = today.plusDays(1))), today.plusDays(1), now).nowMinute)
    }

    @Test fun summaryOnToday() {
        assertEquals("", DayLine.summary(emptyList(), today, now))
        assertEquals("2 of 3 left · last at 18:30", DayLine.summary(listOf(at("a", 9), at("b", 11), at("c", 18, 30)), today, now))
        assertEquals("2 appointments · last at 18:30", DayLine.summary(listOf(at("b", 11), at("c", 18, 30)), today, now))
        assertEquals("All 2 done for today", DayLine.summary(listOf(at("a", 8), at("b", 11, done = true)), today, now))
    }

    @Test fun summaryOnAnotherDay() {
        val d = today.plusDays(1)
        assertEquals("1 appointment at 17:30", DayLine.summary(listOf(at("a", 17, 30, day = d)), d, now))
        assertEquals("2 appointments · first at 09:00 · last at 17:30", DayLine.summary(listOf(at("a", 17, 30, day = d), at("b", 9, day = d)), d, now))
    }

    @Test fun promisesDueCoverOverdueTodayAndTomorrowOnly() {
        fun p(id: String, day: LocalDate, done: Boolean = false) =
            Entry(id = id, title = id, date = day, promise = true, completedDates = if (done) setOf(day) else emptySet())
        val list = listOf(
            p("later", today.plusDays(3)), p("tomorrow", today.plusDays(1)), p("today", today),
            p("overdue", today.minusDays(2)), p("kept", today, done = true),
            Entry(id = "task", title = "task", date = today),
        )
        assertEquals(listOf("overdue", "today", "tomorrow"), DayLine.promisesDue(list, today).map { it.id })
    }

    @Test fun weekSummaryLines() {
        fun task(t: String) = Entry(title = t, date = today)
        assertEquals("Free", DayLine.weekSummary(emptyList(), emptyList()))
        assertEquals("17:30 Dentist", DayLine.weekSummary(listOf(at("Dentist", 17, 30)), emptyList()))
        assertEquals("3 appointments · 09:00–18:30", DayLine.weekSummary(listOf(at("b", 11), at("c", 18, 30), at("a", 9)), emptyList()))
        assertEquals("Task: Γενέθλια Μαρίας", DayLine.weekSummary(emptyList(), listOf(task("Γενέθλια Μαρίας"))))
        assertEquals("2 tasks", DayLine.weekSummary(emptyList(), listOf(task("x"), task("y"))))
        assertEquals("17:30 Dentist · 1 task", DayLine.weekSummary(listOf(at("Dentist", 17, 30)), listOf(task("x"))))
    }
}
