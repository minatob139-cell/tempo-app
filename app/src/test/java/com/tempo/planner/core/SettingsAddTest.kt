package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Settings menu groups, the "+" Add sheet and hiding empty Deck tiles. */
class SettingsAddTest {
    private val today = LocalDate.of(2026, 12, 8)

    // ---------- Settings menu ----------
    @Test
    fun sixGroupsEachWithEnglishAndGreek() {
        assertEquals(6, SettingsPage.GROUPS.size)
        assertFalse(SettingsPage.MENU in SettingsPage.GROUPS)
        assertFalse(SettingsPage.PHONE in SettingsPage.GROUPS)
        SettingsPage.values().forEach { p ->
            assertTrue(p.name, p.title.isNotBlank() && p.titleEl.isNotBlank() && p.title != p.titleEl)
        }
        SettingsPage.GROUPS.forEach { p -> assertTrue(p.name, p.sub(false).isNotBlank() && p.sub(true).isNotBlank()) }
        assertEquals(SettingsPage.GROUPS.size, SettingsPage.GROUPS.map { it.title }.toSet().size)
    }

    @Test
    fun backFromAGroupGoesToTheMenuThenLeaves() {
        assertEquals(SettingsPage.MENU, SettingsMenu.back(SettingsPage.REMINDERS))
        assertEquals(SettingsPage.MENU, SettingsMenu.back(SettingsPage.PHONE))
        assertNull(SettingsMenu.back(SettingsPage.MENU))
    }

    @Test
    fun phoneLineSaysAllGoodOrHowManyToFix() {
        assertEquals("Phone is set up", SettingsMenu.phoneLine(0, false))
        assertEquals("1 phone setting needs attention", SettingsMenu.phoneLine(1, false))
        assertEquals("2 phone settings need attention", SettingsMenu.phoneLine(2, false))
        assertEquals("Το τηλέφωνο είναι έτοιμο", SettingsMenu.phoneLine(0, true))
        assertEquals("Tap to fix", SettingsMenu.phoneSub(3, false))
    }

    // ---------- Add sheet ----------
    private fun draft(k: AddKind, now: LocalDateTime = LocalDateTime.of(today, LocalTime.of(10, 30))) =
        AddMenu.draft(k, today, now, defaultReminder = 15, taskReminderTime = LocalTime.of(9, 0), personalLeadDays = 3)

    @Test
    fun appointmentGetsATimeAndTheDefaultReminder() {
        val d = draft(AddKind.APPOINTMENT)!!
        assertEquals(today, d.date)
        assertEquals(LocalTime.of(11, 0), d.time)
        assertEquals(listOf(15), d.reminders)
        assertFalse(d.promise)
        assertEquals(LocalTime.of(9, 0), AddMenu.suggestedTime(today.plusDays(1), LocalDateTime.of(today, LocalTime.of(10, 30))))
        assertEquals(LocalTime.of(12, 0), AddMenu.suggestedTime(today, LocalDateTime.of(today, LocalTime.of(10, 40))))
        // Late at night it stays on the same day.
        assertEquals(LocalTime.of(23, 30), AddMenu.suggestedTime(today, LocalDateTime.of(today, LocalTime.of(23, 10))))
        // No default reminder chosen: none.
        assertEquals(emptyList<Int>(), AddMenu.draft(AddKind.APPOINTMENT, today, LocalDateTime.of(today, LocalTime.of(10, 30)), -1, LocalTime.of(9, 0), 0)!!.reminders)
    }

    @Test
    fun taskHasNoTimeButAReminder() {
        val d = draft(AddKind.TASK)!!
        assertNull(d.time)
        assertEquals(LocalTime.of(9, 0), d.taskReminderTime)
        assertEquals(Recurrence.NONE, d.recurrence)
    }

    @Test
    fun promiseUsesThePromiseForm() {
        val d = draft(AddKind.PROMISE)!!
        assertTrue(d.promise)
        assertEquals(Commitments.newDraft(today, LocalTime.of(9, 0)), d)
    }

    @Test
    fun birthdayRepeatsYearlyWithTheEarlyReminder() {
        val d = draft(AddKind.BIRTHDAY)!!
        assertEquals(Recurrence.YEARLY, d.recurrence)
        assertEquals(Category.PERSONAL, d.category)
        assertEquals(3, d.advanceDays)
        assertNull(d.time)
    }

    @Test
    fun shoppingAndNotesGoToTheirList() {
        assertNull(draft(AddKind.SHOPPING))
        assertNull(draft(AddKind.NOTE))
        assertEquals(Lists.SHOPPING, AddMenu.list(AddKind.SHOPPING))
        assertEquals(Lists.NOTES, AddMenu.list(AddKind.NOTE))
        assertNull(AddMenu.list(AddKind.TASK))
        assertTrue(AddKind.SHOPPING.isList && AddKind.NOTE.isList && !AddKind.APPOINTMENT.isList)
    }

    @Test
    fun everyChoiceHasEnglishAndGreek() {
        assertEquals(6, AddKind.values().size)
        AddKind.values().forEach { k ->
            assertTrue(k.name, k.label(false).isNotBlank() && k.label(true).isNotBlank() && k.sub(false).isNotBlank() && k.sub(true).isNotBlank())
            assertTrue(k.name, k.label(false) != k.label(true))
            if (!k.isList && k != AddKind.PROMISE) assertTrue(k.name, k.heading(false) != null && k.heading(true) != null)
        }
    }

    // ---------- empty Deck tiles ----------
    @Test
    fun emptyTilesStepAsideWhenTheSettingIsOn() {
        val all = Deck.emptyTiles(hideEmpty = true, timersRunning = 0, shopping = 0, notes = 0, openPromises = 0, birthdaySoon = false)
        assertEquals(setOf(DeckTile.TIMER, DeckTile.SHOPPING, DeckTile.NOTES, DeckTile.PROMISES, DeckTile.BIRTHDAY), all)
        // Next up, Weather and Today always stay.
        assertFalse(DeckTile.NEXT in all || DeckTile.WEATHER in all || DeckTile.TODAY in all)
        val busy = Deck.emptyTiles(hideEmpty = true, timersRunning = 1, shopping = 4, notes = 1, openPromises = 2, birthdaySoon = true)
        assertEquals(emptySet<DeckTile>(), busy)
    }

    @Test
    fun withTheSettingOffOnlyTheEmptyBirthdayGoes() {
        assertEquals(setOf(DeckTile.BIRTHDAY), Deck.emptyTiles(hideEmpty = false, timersRunning = 0, shopping = 0, notes = 0, openPromises = 0, birthdaySoon = false))
        assertEquals(emptySet<DeckTile>(), Deck.emptyTiles(hideEmpty = false, timersRunning = 0, shopping = 0, notes = 0, openPromises = 0, birthdaySoon = true))
    }
}
