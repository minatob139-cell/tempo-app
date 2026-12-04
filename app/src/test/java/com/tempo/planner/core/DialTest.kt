package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DialTest {
    private val today = LocalDate.of(2026, 12, 4)
    private val now = LocalDateTime.of(today, LocalTime.of(18, 40))
    private fun at(id: String, h: Int, m: Int = 0, done: Boolean = false) =
        Entry(id = id, title = id, date = today, time = LocalTime.of(h, m), completedDates = if (done) setOf(today) else emptySet())

    @Test fun anglesStartAtMidnightAndRunClockwise() {
        assertEquals(0f, Dial.angle(LocalTime.MIDNIGHT), 0.001f)
        assertEquals(90f, Dial.angle(LocalTime.of(6, 0)), 0.001f)
        assertEquals(180f, Dial.angle(LocalTime.NOON), 0.001f)
        assertEquals(277.5f, Dial.angle(LocalTime.of(18, 30)), 0.001f)
    }

    @Test fun arcLastsAnHourUnlessTheNextEntryStartsSooner() {
        val arcs = Dial.arcs(listOf(at("a", 9), at("b", 9, 30), at("c", 14)), today, now)
        assertEquals(listOf(30, 60, 60), arcs.map { it.endMinute - it.startMinute })
    }

    @Test fun veryCloseEntriesStillGetAVisibleArc() {
        val arcs = Dial.arcs(listOf(at("a", 9), at("b", 9, 5)), today, now)
        assertEquals(Dial.MIN_MINUTES, arcs[0].endMinute - arcs[0].startMinute)
    }

    @Test fun lateEveningArcStopsAtMidnight() {
        val arc = Dial.arcs(listOf(at("late", 23, 30)), today, now).single()
        assertEquals(24 * 60, arc.endMinute)
    }

    @Test fun todayMarksPastDoneAndOnlyTheFirstUpcomingAsNext() {
        val arcs = Dial.arcs(listOf(at("gym", 19, 15), at("ops", 9, 30), at("dinner", 21), at("call", 12)), today, now)
        assertEquals(listOf("ops", "call", "gym", "dinner"), arcs.map { it.entryId })
        assertEquals(listOf(Dial.State.DONE, Dial.State.DONE, Dial.State.NEXT, Dial.State.LATER), arcs.map { it.state })
    }

    @Test fun completedEntryIsDoneEvenIfAhead() {
        val arcs = Dial.arcs(listOf(at("gym", 19, 15, done = true), at("dinner", 21)), today, now)
        assertEquals(listOf(Dial.State.DONE, Dial.State.NEXT), arcs.map { it.state })
    }

    @Test fun otherDaysHaveNoNextAndPastDaysAreDone() {
        val tomorrow = today.plusDays(1)
        val t = Entry(id = "t", title = "t", date = tomorrow, time = LocalTime.of(10, 0))
        assertEquals(Dial.State.LATER, Dial.arcs(listOf(t), tomorrow, now).single().state)
        val y = Entry(id = "y", title = "y", date = today.minusDays(1), time = LocalTime.of(10, 0))
        assertEquals(Dial.State.DONE, Dial.arcs(listOf(y), today.minusDays(1), now).single().state)
    }
}
