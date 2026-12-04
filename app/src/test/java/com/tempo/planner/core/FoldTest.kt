package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class FoldTest {
    private val now = LocalDateTime.of(2026, 12, 4, 13, 0)
    private val today = now.toLocalDate()
    private val numbers = (1..20).toList()

    private fun at(h: Int, id: String = "t$h", done: Boolean = false, day: LocalDate = today) =
        Entry(id = id, title = id, date = day, time = LocalTime.of(h, 0), completedDates = if (done) setOf(day) else emptySet())

    private fun task(id: String, done: Boolean = false) =
        Entry(id = id, title = id, date = today, completedDates = if (done) setOf(today) else emptySet())

    @Test fun shortListIsNotFolded() {
        val f = Folding.fold(listOf(1, 2, 3), limit = 4, expanded = false)
        assertEquals(listOf(1, 2, 3), f.visible)
        assertFalse(f.isFolded)
    }

    @Test fun oneExtraItemIsShownInsteadOfShowOneMore() {
        val f = Folding.fold(listOf(1, 2, 3, 4, 5), limit = 4, expanded = false)
        assertEquals(5, f.visible.size)
        assertFalse(f.isFolded)
    }

    @Test fun twentyItemsFoldToFour() {
        val f = Folding.fold(numbers, limit = 4, expanded = false)
        assertEquals(listOf(1, 2, 3, 4), f.visible)
        assertEquals(0, f.hiddenBefore)
        assertEquals(16, f.hiddenAfter)
        assertTrue(f.isFolded)
    }

    @Test fun expandedShowsEverything() {
        val f = Folding.fold(numbers, limit = 4, expanded = true)
        assertEquals(numbers, f.visible)
        assertEquals(0, f.hidden)
    }

    @Test fun windowStartsAtFocus() {
        val f = Folding.fold(numbers, limit = 3, expanded = false, focus = 5)
        assertEquals(listOf(6, 7, 8), f.visible)
        assertEquals(5, f.hiddenBefore)
        assertEquals(12, f.hiddenAfter)
    }

    @Test fun windowNearTheEndStaysFull() {
        val f = Folding.fold(numbers, limit = 4, expanded = false, focus = 19)
        assertEquals(listOf(17, 18, 19, 20), f.visible)
        assertEquals(16, f.hiddenBefore)
        assertEquals(0, f.hiddenAfter)
    }

    @Test fun focusTodaySkipsFinishedAppointments() {
        // 13:00 now: 9, 10, 11, 12 are over; 12:57 would still count, 14 is next.
        val items = listOf(at(9), at(10), at(11), at(12), at(14), at(15), at(16))
        assertEquals(4, Folding.focusIndex(items, today, now))
    }

    @Test fun focusTodayIncludesJustStarted() {
        val justStarted = Entry(id = "x", title = "x", date = today, time = LocalTime.of(12, 57))
        assertEquals(1, Folding.focusIndex(listOf(at(9), justStarted, at(14)), today, now))
    }

    @Test fun focusTodaySkipsDoneItems() {
        val items = listOf(at(14, done = true), at(15), task("a", done = true), task("b"))
        assertEquals(1, Folding.focusIndex(items, today, now))
        assertEquals(1, Folding.focusIndex(listOf(task("a", done = true), task("b")), today, now))
    }

    @Test fun focusWhenEverythingIsOverShowsTheEnd() {
        val items = listOf(at(8), at(9), at(10), at(11), at(12), at(12, id = "late"))
        val i = Folding.focusIndex(items, today, now)
        assertEquals(items.size, i)
        val f = Folding.fold(items, limit = 4, expanded = false, focus = i)
        assertEquals(listOf("t10", "t11", "t12", "late"), f.visible.map { it.id })
    }

    @Test fun otherDaysStartAtTheTop() {
        val tomorrow = today.plusDays(1)
        assertEquals(0, Folding.focusIndex(listOf(at(9, day = tomorrow), at(10, day = tomorrow)), tomorrow, now))
        val yesterday = today.minusDays(1)
        assertEquals(0, Folding.focusIndex(listOf(at(9, day = yesterday)), yesterday, now))
    }
}
