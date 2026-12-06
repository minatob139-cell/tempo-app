package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** The "+ New promise" form: typed promises save like spoken ones. Fixed today: Friday 4 December 2026. */
class PromiseFormTest {
    private val today = LocalDate.of(2026, 12, 4)
    private val nine = LocalTime.of(9, 0)

    @Test fun blankDraftIsAPromiseDueTomorrow() {
        val d = Commitments.newDraft(today, nine)
        assertTrue(d.promise)
        assertEquals(today.plusDays(1), d.date)
        assertNull(d.time)
        assertEquals(nine, d.taskReminderTime)
        assertEquals("", d.title)
    }

    @Test fun titleJoinsWhatAndPerson() {
        assertEquals("Send the numbers for Maria", Commitments.titleFor("Send the numbers", "Maria"))
        assertEquals("Στείλε τα νούμερα για Μαρία", Commitments.titleFor("Στείλε τα νούμερα", "Μαρία"))
        assertEquals("Send the numbers", Commitments.titleFor("Send the numbers", null))
        assertEquals("Send the numbers", Commitments.titleFor("  Send the numbers ", "  "))
    }

    @Test fun titleIsNotDoubled() {
        assertEquals("Send the numbers for Maria", Commitments.titleFor("Send the numbers for Maria", "Maria"))
        assertEquals("Τα νούμερα για τη Μαρία", Commitments.titleFor("Τα νούμερα για τη Μαρία", "Μαρία"))
    }

    @Test fun whatOfTakesThePersonOff() {
        assertEquals("Send the numbers", Commitments.whatOf("Send the numbers for Maria", "Maria"))
        assertEquals("Τα νούμερα", Commitments.whatOf("Τα νούμερα για τη Μαρία", "Μαρία"))
        assertEquals("Τα νούμερα", Commitments.whatOf("Τα νούμερα για Μαρία", "Μαρία"))
        // Only the person's own ending comes off.
        assertEquals("Plan for Nikos", Commitments.whatOf("Plan for Nikos", "Maria"))
        assertEquals("Plan for Nikos", Commitments.whatOf("Plan for Nikos", null))
    }

    @Test fun finishSavesTitleWithPersonAndNoClockTime() {
        val d = Commitments.newDraft(today, nine).copy(title = "Send the numbers", promisedTo = " Maria ", time = LocalTime.of(10, 0), reminders = listOf(15))
        val f = Commitments.finish(d)
        assertEquals("Send the numbers for Maria", f.title)
        assertEquals("Maria", f.promisedTo)
        assertNull(f.time)
        assertTrue(f.reminders.isEmpty())
        val e = f.toEntry()
        assertTrue(e.promise)
        // Nudged the day before and on the day.
        assertEquals(
            listOf(LocalDateTime.of(today, nine), LocalDateTime.of(today.plusDays(1), nine)),
            e.triggersOn(e.date),
        )
    }

    @Test fun blankPersonIsCleared() {
        val f = Commitments.finish(Commitments.newDraft(today).copy(title = "Call back", promisedTo = "   "))
        assertNull(f.promisedTo)
        assertEquals("Call back", f.title)
    }

    @Test fun editingKeepsSpokenTitleWhenNothingChanged() {
        val spoken = Entry(title = "Τα νούμερα για τη Μαρία", date = today.plusDays(6), promise = true, promisedTo = "Μαρία", taskReminderTime = nine)
        val shown = Commitments.forForm(Draft.from(spoken))
        assertEquals("Τα νούμερα", shown.title)
        assertEquals("Μαρία", shown.promisedTo)
        // Saved again unchanged (only the date moved): the article stays.
        assertEquals("Τα νούμερα για τη Μαρία", Commitments.finish(shown.copy(date = today.plusDays(7)), spoken).title)
        // Person changed: the title follows.
        assertEquals("Τα νούμερα για Νίκο", Commitments.finish(shown.copy(promisedTo = "Νίκο"), spoken).title)
    }

    @Test fun nonPromisesAreUntouched() {
        val d = Draft(title = "Dentist for Maria", date = today, promisedTo = null)
        assertEquals(d, Commitments.finish(d))
        assertEquals(d, Commitments.forForm(d))
    }

    @Test fun spokenAndTypedPromisesMatch() {
        val r = Assistant.interpret("I promised Maria the numbers by Thursday", emptyList(), LocalDateTime.of(today, LocalTime.of(21, 0))) as Reply.Create
        val spoken = r.parse.draft
        val typed = Commitments.finish(Commitments.newDraft(today, spoken.taskReminderTime ?: nine).copy(title = Commitments.whatOf(spoken.title, spoken.promisedTo), promisedTo = "Maria", date = spoken.date))
        assertEquals(spoken.title, typed.title)
        assertEquals(spoken.date, typed.date)
    }
}
