package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class QuickAddTest {
    private val today = LocalDate.of(2026, 12, 7) // Monday
    private val now = LocalDateTime.of(today, LocalTime.of(10, 30))
    private val thursday = today.plusDays(3)
    private fun read(text: String, picks: QuickAdd.Picks = QuickAdd.Picks(), selected: LocalDate = today) =
        QuickAdd.read(text, picks, selected, now, 15, LocalTime.of(9, 0))

    @Test fun typedDateAndTimeAreReadLikeVoice() {
        val r = read("Lunch with Eleni tomorrow 13:30")
        assertEquals(today.plusDays(1), r.draft.date)
        assertEquals(LocalTime.of(13, 30), r.draft.time)
        assertTrue(r.typedDate); assertTrue(r.typedTime)
        assertFalse(r.needsForm)
        assertTrue(r.draft.title.contains("Lunch with Eleni"))
    }

    @Test fun noDateTypedLandsOnTheDayOpenOnScreen() {
        val r = read("Call the bank", selected = thursday)
        assertEquals(thursday, r.draft.date)
        assertNull(r.draft.time)
        assertFalse(r.needsForm)
    }

    @Test fun tappedDayAndTimeWinOverTypedOnes() {
        val r = read("Dentist tomorrow 17:30", QuickAdd.Picks(date = thursday, time = LocalTime.of(9, 0)))
        assertEquals(thursday, r.draft.date)
        assertEquals(LocalTime.of(9, 0), r.draft.time)
    }

    @Test fun tappingATimeOnATaskAddsTheDefaultReminder() {
        val r = read("Call the bank", QuickAdd.Picks(time = LocalTime.of(16, 0)))
        assertEquals(listOf(15), r.draft.reminders)
    }

    @Test fun anytimeTurnsItIntoATask() {
        val r = read("Dentist tomorrow 17:30", QuickAdd.Picks(anytime = true))
        assertNull(r.draft.time)
        assertTrue(r.draft.reminders.isEmpty())
    }

    @Test fun reminderChipReplacesReminders() {
        assertEquals(listOf(60), read("Dentist tomorrow 17:30", QuickAdd.Picks(reminders = listOf(60))).draft.reminders)
        assertTrue(read("Dentist tomorrow 17:30", QuickAdd.Picks(reminders = emptyList())).draft.reminders.isEmpty())
    }

    @Test fun anUnclearTimeGoesToTheFormUnlessATimeIsTapped() {
        val r = read("Meeting tomorrow at 5")
        if (r.parse.clarifications.any { it.kind == Clarification.Kind.TIME }) {
            assertTrue(r.needsForm)
            assertFalse(read("Meeting tomorrow at 5", QuickAdd.Picks(time = LocalTime.of(17, 0))).needsForm)
        }
    }

    @Test fun blankTitleCannotBeSavedDirectly() {
        assertTrue(read("").needsForm)
    }

    @Test fun promisesAreUnderstoodToo() {
        val r = read("I promised Maria the numbers by Thursday")
        assertTrue(r.draft.promise)
        assertEquals(thursday, r.draft.date)
    }

    @Test fun dayChipsAreTodayTomorrowAndFridayOrMonday() {
        assertEquals(listOf(today, today.plusDays(1), today.plusDays(4)), QuickAdd.dayChips(today))
        val fri = today.plusDays(4)
        assertEquals(listOf(fri, fri.plusDays(1), fri.plusDays(3)), QuickAdd.dayChips(fri))
    }
}
