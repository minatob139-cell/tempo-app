package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class DayRecapTest {
    /** Friday 4 December 2026, 19:30. */
    private val now = LocalDateTime.of(2026, 12, 4, 19, 30)
    private val today = now.toLocalDate()
    private val tomorrow = today.plusDays(1)

    private val day = listOf(
        Entry(id = "standup", title = "Standup", date = today, time = LocalTime.of(9, 0)),
        Entry(id = "client", title = "Client review", date = today, time = LocalTime.of(15, 0), completedDates = setOf(today)),
        Entry(id = "gym", title = "Gym", date = today, time = LocalTime.of(20, 30)),
        Entry(id = "bank", title = "Call the bank", date = today, completedDates = setOf(today)),
        Entry(id = "deck", title = "Send the deck", date = today),
        Entry(id = "old", title = "Book flights", date = today.minusDays(2)),
        Entry(id = "maria", title = "Numbers for Maria", date = today, promise = true, promisedTo = "Maria"),
        Entry(id = "dentist", title = "Dentist", date = tomorrow, time = LocalTime.of(10, 0)),
        Entry(id = "lunch", title = "Lunch with Nikos", date = tomorrow, time = LocalTime.of(13, 0)),
        Entry(id = "nikos", title = "Report for Nikos", date = tomorrow, promise = true, promisedTo = "Nikos"),
    )

    // ---------- voice ----------
    @Test fun asksForTheRecap() {
        listOf(
            "How was my day?", "how was today", "How did my day go?", "How did today go", "How did I do today?",
            "Recap", "Recap my day", "Give me my day recap", "Evening recap please", "End of day review", "Hey Vektor, how was my day?",
            "Πώς πήγε η μέρα μου;", "Πώς ήταν η μέρα μου;", "Πώς πήγε σήμερα;", "Πώς κύλησε η μέρα", "Απολογισμός της ημέρας",
            "Ανακεφαλαίωση", "Κάνε μου απολογισμό", "Σύνοψη της ημέρας",
        ).forEach { assertTrue(it, DayRecap.isRequest(it)) }
    }

    @Test fun appointmentsAndOtherQuestionsAreNotTheRecap() {
        listOf(
            "Recap meeting tomorrow at 10", "Review of the day with Anna on Friday at 5", "What's still open?", "How's my day?",
            "What do I have tomorrow?", "Brief me", "Απολογισμός με τον λογιστή την Τρίτη στις 10", "Τι έμεινε;", "Πώς είναι η μέρα μου;",
        ).forEach { assertFalse(it, DayRecap.isRequest(it)) }
    }

    @Test fun recapIsNotCaughtByOtherCommands() {
        listOf("How was my day?", "Πώς πήγε η μέρα μου;").forEach {
            assertFalse(it, Briefing.isBriefRequest(it))
            assertFalse(it, NewsSpeech.isNewsRequest(it))
            assertFalse(it, VoiceCommands.isHelpRequest(it))
        }
    }

    // ---------- content ----------
    @Test fun englishRecapCoversTheDayAndTomorrow() {
        val r = DayRecap.build(day, now, greek = false)
        val s = r.speech
        assertTrue(s, s.contains("You had 2 appointments."))
        assertTrue(s, s.contains("You got 2 things done: Client review and Call the bank."))
        assertTrue(s, s.contains("Not done yet: Book flights and Send the deck."))
        assertTrue(s, s.contains("Open promise: Numbers for Maria."))
        assertTrue(s, s.contains("Still ahead today: Gym at"))
        assertTrue(s, s.contains("Tomorrow you have 2 appointments. First up: Dentist at"))
        assertTrue(s, s.contains("Promise due tomorrow: Report for Nikos."))
        assertTrue(s, s.contains("Promises keep their deadlines."))
        assertTrue(s, s.endsWith("Shall I move them to tomorrow?"))
        assertTrue(r.offerMove)
        assertEquals(listOf("old", "deck", "maria", "gym", "dentist", "lunch", "nikos"), r.lines.map { it.entryId })
    }

    @Test fun greekRecap() {
        val s = DayRecap.build(day, now, greek = true).speech
        assertTrue(s, s.contains("Είχατε 2 ραντεβού."))
        assertTrue(s, s.contains("Ολοκληρώσατε 2: Client review και Call the bank."))
        assertTrue(s, s.contains("Δεν έγιναν ακόμα: Book flights και Send the deck."))
        assertTrue(s, s.contains("Ανοιχτή υπόσχεση: Numbers for Maria."))
        assertTrue(s, s.contains("Αύριο έχετε 2 ραντεβού. Πρώτο: Dentist στις"))
        assertTrue(s, s.endsWith("Να τις μεταφέρω για αύριο;"))
    }

    @Test fun quietDayWithNothingTomorrow() {
        val r = DayRecap.build(emptyList(), now, greek = false)
        assertEquals("A quiet day: nothing was scheduled. Tomorrow you have no appointments.", r.speech)
        assertFalse(r.offerMove)
        assertTrue(r.lines.isEmpty())
    }

    @Test fun allDoneOffersNoMove() {
        val e = listOf(Entry(title = "Call the bank", date = today, completedDates = setOf(today)))
        val r = DayRecap.build(e, now, greek = false)
        assertTrue(r.speech, r.speech.contains("You got one thing done: Call the bank. Nothing is left open."))
        assertFalse(r.offerMove)
    }

    @Test fun onlyPromisesOpenOffersNoMove() {
        // Promises keep their deadline, so there is nothing to move and no question asked.
        val e = listOf(Entry(title = "Numbers for Maria", date = today, promise = true, promisedTo = "Maria"))
        val r = DayRecap.build(e, now, greek = false)
        assertFalse(r.offerMove)
        assertFalse(r.speech, r.speech.contains("?"))
    }

    @Test fun repeatsCountOnTheirDayOnly() {
        val e = listOf(Entry(title = "Vitamins", date = today.minusDays(7), time = LocalTime.of(9, 0), recurrence = Recurrence.DAILY,
            completedDates = setOf(today)))
        val s = DayRecap.build(e, now, greek = false).speech
        assertTrue(s, s.contains("You had one appointment: Vitamins."))
        assertTrue(s, s.contains("You got one thing done: Vitamins."))
        assertTrue(s, s.contains("Tomorrow you have one appointment: Vitamins at"))
    }

    // ---------- through the assistant ----------
    @Test fun assistantAnswersWithTheRecapAndOffersTheMove() {
        val r = Assistant.interpret("How was my day?", day, now)
        assertTrue("$r", r is Reply.Answer)
        r as Reply.Answer
        assertEquals("Your day", r.title)
        assertTrue(r.offerMove)
        // A yes then moves only the tasks, as the end-of-day wrap does; the promise stays.
        val (change, _) = Wrap.moveAllToTomorrow(Wrap.openItems(day, today), today)
        assertEquals(setOf("old", "deck"), change.upserts.map { it.id }.toSet())
    }

    @Test fun otherAnswersDoNotOfferAMove() {
        val r = Assistant.interpret("What's still open?", day, now) as Reply.Answer
        assertFalse(r.offerMove)
    }
}
