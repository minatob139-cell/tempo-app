package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Fixed "now": Friday 4 December 2026, 21:00. */
class CommitmentsTest {
    private val now = LocalDateTime.of(2026, 12, 4, 21, 0)
    private val today = now.toLocalDate()
    private val thu = LocalDate.of(2026, 12, 10)

    private fun create(s: String): ParseResult {
        val r = Assistant.interpret(s, emptyList(), now)
        assertTrue("not a create: $r", r is Reply.Create)
        return (r as Reply.Create).parse
    }

    private fun promise(s: String): Draft {
        val p = create(s)
        assertTrue("not a promise: ${p.draft}", p.draft.promise)
        return p.draft
    }

    // ---------------- English ----------------
    @Test fun promisedPersonThing() {
        val d = promise("I promised Maria the numbers by Thursday")
        assertEquals("The numbers for Maria", d.title)
        assertEquals("Maria", d.promisedTo)
        assertEquals(thu, d.date)
        assertNull(d.time)
        assertEquals(FLEX_REMINDER_TIME, d.taskReminderTime)
    }

    @Test fun toldPersonIdSend() {
        val d = promise("I told Nikos I'd send the deck by Wednesday")
        assertEquals("Send the deck for Nikos", d.title)
        assertEquals("Nikos", d.promisedTo)
        assertEquals(LocalDate.of(2026, 12, 9), d.date)
    }

    @Test fun toldWithoutPromiseIsNotACommitment() {
        val p = create("I told Maria about the meeting")
        assertFalse(p.draft.promise)
    }

    @Test fun promisedToVerbThenPersonLater() {
        val d = promise("I promised to send the report to Maria by Monday")
        assertEquals("Send the report for Maria", d.title)
        assertEquals("Maria", d.promisedTo)
        assertEquals(LocalDate.of(2026, 12, 7), d.date)
    }

    @Test fun oweWithArticlePerson() {
        val d = promise("I owe the client a proposal by Monday")
        assertEquals("Proposal for the client", d.title)
        assertEquals("the client", d.promisedTo)
    }

    @Test fun oweThingToPerson() {
        val d = promise("I owe the summary to Maria by tomorrow")
        assertEquals("The summary for Maria", d.title)
        assertEquals("Maria", d.promisedTo)
        assertEquals(today.plusDays(1), d.date)
    }

    @Test fun personIsExpecting() {
        val d = promise("Maria is expecting the budget from me by Wednesday")
        assertEquals("The budget for Maria", d.title)
        assertEquals("Maria", d.promisedTo)
    }

    @Test fun myBoss() {
        val d = promise("I promised my boss to finish the slides by Wednesday")
        assertEquals("Finish the slides for my boss", d.title)
        assertEquals("my boss", d.promisedTo)
    }

    @Test fun fullNameAndDate() {
        val d = promise("I promised Maria Papadopoulou the forecast by 15 December")
        assertEquals("Maria Papadopoulou", d.promisedTo)
        assertEquals(LocalDate.of(2026, 12, 15), d.date)
    }

    @Test fun saidIdWithoutPerson() {
        val d = promise("I said I'd call the bank tomorrow")
        assertEquals("Call the bank", d.title)
        assertNull(d.promisedTo)
        assertEquals(today.plusDays(1), d.date)
    }

    @Test fun lowercaseNameIsCapitalised() {
        assertEquals("Maria", promise("i promised maria the numbers by thursday").promisedTo)
    }

    @Test fun sameWeekdayMeansNextWeek() {
        // Today is Friday: "by Friday" is next Friday, no question.
        val p = create("I told Nikos I'd send the deck by Friday")
        assertTrue(p.clarifications.isEmpty())
        assertEquals(LocalDate.of(2026, 12, 11), p.draft.date)
    }

    @Test fun nextWeekdayStillAsks() {
        val p = create("I promised Maria the numbers by next Tuesday")
        assertEquals(1, p.clarifications.size)
        assertEquals(Clarification.Kind.DATE, p.clarifications[0].kind)
    }

    @Test fun missingDeadlineAsksByWhen() {
        val r = Assistant.interpret("I promised Giorgos I would review the contract", emptyList(), now) as Reply.Create
        assertTrue(r.parse.draft.promise)
        assertEquals("Review the contract for Giorgos", r.parse.draft.title)
        assertTrue(r.parse.dateImplicit)
        val q = r.parse.clarifications.single()
        assertTrue(q.anyDate)
        assertEquals("By when?", r.speech)
        assertEquals(3, q.options.size)
    }

    @Test fun deadlineAnswers() {
        val q = Commitments.deadlineQuestion(today)
        assertEquals(thu, Assistant.resolve("Thursday", q, now)?.date)
        assertEquals(today.plusDays(1), Assistant.resolve("tomorrow", q, now)?.date)
        assertEquals(LocalDate.of(2026, 12, 20), Assistant.resolve("the 20th", q, now)?.date)
        assertEquals(LocalDate.of(2026, 12, 7), Assistant.resolve("next week", q, now)?.date)
        assertEquals(LocalDate.of(2026, 12, 9), Assistant.resolve("την Τετάρτη", q, now)?.date)
        assertEquals(q.options[1].date, Assistant.resolve("the second one", q, now)?.date)
        assertNull(Assistant.resolve("banana", q, now))
    }

    @Test fun deadlineQuestionOptions() {
        val q = Commitments.deadlineQuestion(today) // Friday
        assertEquals(listOf(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 7)), q.options.map { it.date })
        val wed = Commitments.deadlineQuestion(LocalDate.of(2026, 12, 2))
        assertEquals(LocalDate.of(2026, 12, 4), wed.options[1].date)
    }

    @Test fun ordinaryCommandsAreNotPromises() {
        assertFalse(create("Schedule a call with Visa on Tuesday at 3 pm").draft.promise)
        assertFalse(create("Remind me to send the numbers to Maria on Thursday").draft.promise)
        assertFalse(create("Add a task to follow up with the partner this Friday").draft.promise)
    }

    @Test fun readBack() {
        val r = Assistant.interpret("I promised Maria the numbers by Thursday", emptyList(), now) as Reply.Create
        assertEquals("Promise: The numbers for Maria, due Thursday 10 December. I'll remind you the day before.", r.speech)
        val soon = Assistant.interpret("I owe Maria the summary by tomorrow", emptyList(), now) as Reply.Create
        assertEquals("Promise: The summary for Maria, due tomorrow. I'll remind you at 09:00.", soon.speech)
    }

    // ---------------- Greek ----------------
    @Test fun greekPromisedThing() {
        val d = promise("Υποσχέθηκα στη Μαρία τα νούμερα μέχρι την Πέμπτη")
        assertEquals("Τα νούμερα για τη Μαρία", d.title)
        assertEquals("Μαρία", d.promisedTo)
        assertEquals(thu, d.date)
    }

    @Test fun greekThaWithClitic() {
        val d = promise("Υποσχέθηκα στον Γιώργο ότι θα του στείλω την πρόταση ως την Τετάρτη")
        assertEquals("Στείλω την πρόταση για τον Γιώργο", d.title)
        assertEquals("Γιώργο", d.promisedTo)
        assertEquals(LocalDate.of(2026, 12, 9), d.date)
    }

    @Test fun greekToldThat() {
        val d = promise("Είπα στον Νίκο ότι θα τον πάρω τηλέφωνο αύριο")
        assertEquals("Πάρω τηλέφωνο για τον Νίκο", d.title)
        assertEquals(today.plusDays(1), d.date)
    }

    @Test fun greekToldAboutIsNotAPromise() {
        assertFalse(create("Είπα στη Μαρία για τη σύσκεψη").draft.promise)
    }

    @Test fun greekPersonAfterThing() {
        val d = promise("Υποσχέθηκα να στείλω τα νούμερα στη Μαρία μέχρι τη Δευτέρα")
        assertEquals("Στείλω τα νούμερα για τη Μαρία", d.title)
        assertEquals("Μαρία", d.promisedTo)
        assertEquals(LocalDate.of(2026, 12, 7), d.date)
    }

    @Test fun greekOweAsksDeadline() {
        val r = Assistant.interpret("Χρωστάω στη Μαρία την αναφορά", emptyList(), now) as Reply.Create
        assertTrue(r.parse.draft.promise)
        assertEquals("Την αναφορά για τη Μαρία", r.parse.draft.title)
        assertEquals("Μέχρι πότε;", r.speech)
    }

    @Test fun greekReadBack() {
        val r = Assistant.interpret("Υποσχέθηκα στη Μαρία τα νούμερα μέχρι την Πέμπτη", emptyList(), now) as Reply.Create
        assertEquals("Υπόσχεση: Τα νούμερα για τη Μαρία, έως Πέμπτη 10 Δεκεμβρίου. Θα σας το θυμίσω την προηγούμενη μέρα.", r.speech)
    }

    // ---------------- nudges ----------------
    @Test fun nudgeDayBeforeThenOnTheDay() {
        val e = promise("I promised Maria the numbers by Thursday").toEntry()
        assertTrue(e.promise)
        val first = e.nextReminder(now)
        assertNotNull(first)
        assertEquals(thu to LocalDateTime.of(2026, 12, 9, 9, 0), first)
        val second = e.nextReminder(LocalDateTime.of(2026, 12, 9, 9, 0))
        assertEquals(thu to LocalDateTime.of(2026, 12, 10, 9, 0), second)
        assertNull(e.nextReminder(LocalDateTime.of(2026, 12, 10, 9, 0)))
    }

    @Test fun nudgeStopsWhenDone() {
        val e = promise("I promised Maria the numbers by Thursday").toEntry()
        val done = e.copy(completedDates = setOf(thu))
        assertNull(done.nextReminder(now))
    }

    @Test fun ordinaryTaskStillOnlyOnTheDay() {
        val e = Entry(title = "Pay rent", date = thu, taskReminderTime = LocalTime.of(9, 0))
        assertEquals(thu to LocalDateTime.of(thu, LocalTime.of(9, 0)), e.nextReminder(now))
    }

    @Test fun promiseSurvivesEditRoundTrip() {
        val e = promise("I promised Maria the numbers by Thursday").toEntry()
        val again = Draft.from(e).copy(title = "Q4 numbers for Maria").toEntry(e)
        assertTrue(again.promise)
        assertEquals("Maria", again.promisedTo)
    }

    // ---------------- questions ----------------
    private val maria = Entry(id = "m", title = "The numbers for Maria", date = thu, promise = true, promisedTo = "Maria", taskReminderTime = LocalTime.of(9, 0))
    private val nikos = Entry(id = "n", title = "Deck for Nikos", date = today.plusDays(1), promise = true, promisedTo = "Nikos")
    private val late = Entry(id = "l", title = "Budget for the board", date = today.minusDays(2), promise = true, promisedTo = "the board")
    private val kept = Entry(id = "k", title = "Slides for Anna", date = today.minusDays(1), promise = true, promisedTo = "Anna", completedDates = setOf(today.minusDays(1)))
    private val task = Entry(id = "t", title = "Pay rent", date = today.plusDays(1))
    private val all = listOf(maria, nikos, late, kept, task)

    @Test fun whatDidIPromise() {
        val r = Assistant.interpret("What did I promise?", all, now) as Reply.Answer
        assertEquals(listOf("l", "n", "m"), r.lines.map { it.entryId })
        assertTrue(r.speech, r.speech.startsWith("You have 3 open promises. Budget for the board, overdue since Wednesday 2 December. Deck for Nikos, due tomorrow."))
    }

    @Test fun whatDidIPromisePerson() {
        val r = Assistant.interpret("What did I promise Maria?", all, now) as Reply.Answer
        assertEquals(listOf("m"), r.lines.map { it.entryId })
        assertTrue(r.speech.startsWith("You have one open promise."))
    }

    @Test fun showMyPromisesIsNotAScheduleQuery() {
        val r = Assistant.interpret("Show me my promises", all, now) as Reply.Answer
        assertEquals("Promises", r.title)
    }

    @Test fun greekWhatDidIPromise() {
        val r = Assistant.interpret("Τι υποσχέθηκα;", all, now) as Reply.Answer
        assertEquals("Υποσχέσεις", r.title)
        assertTrue(r.speech, r.speech.startsWith("Έχετε 3 ανοιχτές υποσχέσεις."))
    }

    @Test fun noPromises() {
        val r = Assistant.interpret("What do I owe?", listOf(task), now) as Reply.Answer
        assertEquals("You have no open promises.", r.speech)
    }
}
