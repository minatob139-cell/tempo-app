package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DayModesTest {
    private val now = LocalDateTime.of(2026, 12, 4, 19, 0) // Friday evening
    private val today = now.toLocalDate()
    private val tomorrow = today.plusDays(1)

    // ---------------- birthdays & yearly dates ----------------
    @Test fun yearlyOccursSameDayEveryYear() {
        val e = Entry(title = "Maria's birthday", date = LocalDate.of(2026, 3, 12), recurrence = Recurrence.YEARLY)
        assertTrue(e.occursOn(LocalDate.of(2027, 3, 12)))
        assertTrue(e.occursOn(LocalDate.of(2030, 3, 12)))
        assertFalse(e.occursOn(LocalDate.of(2027, 3, 13)))
        assertFalse(e.occursOn(LocalDate.of(2025, 3, 12)))
        assertEquals(LocalDate.of(2027, 3, 12), e.nextOccurrence(today))
    }

    @Test fun leapDayFallsOn28thInOtherYears() {
        val e = Entry(title = "Leap birthday", date = LocalDate.of(2028, 2, 29), recurrence = Recurrence.YEARLY)
        assertTrue(e.occursOn(LocalDate.of(2029, 2, 28)))
        assertTrue(e.occursOn(LocalDate.of(2032, 2, 29)))
        assertFalse(e.occursOn(LocalDate.of(2032, 2, 28)))
    }

    @Test fun earlyReminderDaysBefore() {
        val e = Entry(
            title = "Maria's birthday", date = LocalDate.of(2026, 12, 12), recurrence = Recurrence.YEARLY,
            taskReminderTime = LocalTime.of(9, 0), advanceDays = 3,
        )
        val (occ, at) = e.nextReminder(now)!!
        assertEquals(LocalDate.of(2026, 12, 12), occ)
        assertEquals(LocalDateTime.of(2026, 12, 9, 9, 0), at)
        // after the early one, the on-the-day reminder
        assertEquals(LocalDateTime.of(2026, 12, 12, 9, 0), e.nextReminder(at)!!.second)
        // and next year again
        assertEquals(LocalDateTime.of(2027, 12, 9, 9, 0), e.nextReminder(LocalDateTime.of(2026, 12, 12, 10, 0))!!.second)
    }

    @Test fun parseBirthdayEnglish() {
        val p = VoiceParser.parse("Maria's birthday is on 12 March", now)
        assertEquals("Maria's birthday", p.draft.title)
        assertEquals(Recurrence.YEARLY, p.draft.recurrence)
        assertEquals(LocalDate.of(2027, 3, 12), p.draft.date)
        assertEquals(3, p.draft.advanceDays)
        assertEquals(Category.PERSONAL, p.draft.category)
        assertEquals(FLEX_REMINDER_TIME, p.draft.taskReminderTime)
        val e = p.draft.toEntry()
        assertEquals(3, e.advanceDays)
    }

    @Test fun parseBirthdayCustomLead() {
        val p = VoiceParser.parse("Nikos birthday on December 20, remind me a week before", now)
        assertEquals(Recurrence.YEARLY, p.draft.recurrence)
        assertEquals(7, p.draft.advanceDays)
        assertEquals(LocalDate.of(2026, 12, 20), p.draft.date)
    }

    @Test fun parseBirthdayLeadFromSettings() {
        val p = VoiceParser.parse("Anniversary on 5 June", now, personalLeadDays = 1)
        assertEquals(1, p.draft.advanceDays)
        assertEquals(Recurrence.YEARLY, p.draft.recurrence)
    }

    @Test fun parseBirthdayGreek() {
        val p = VoiceParser.parse("Τα γενέθλια της Μαρίας είναι στις 12 Μαρτίου", now)
        assertEquals(Recurrence.YEARLY, p.draft.recurrence)
        assertEquals(LocalDate.of(2027, 3, 12), p.draft.date)
        assertEquals(3, p.draft.advanceDays)
        assertTrue(p.draft.title.contains("γενέθλια της Μαρίας"))
    }

    @Test fun parseEveryYear() {
        val p = VoiceParser.parse("Car insurance every year on 1 February", now)
        assertEquals(Recurrence.YEARLY, p.draft.recurrence)
        assertEquals(LocalDate.of(2027, 2, 1), p.draft.date)
        assertEquals(0, p.draft.advanceDays)
        val gr = VoiceParser.parse("Ασφάλεια αυτοκινήτου κάθε χρόνο την 1 Φεβρουαρίου", now)
        assertEquals(Recurrence.YEARLY, gr.draft.recurrence)
    }

    @Test fun readBackMentionsYearAndEarlyReminder() {
        val d = VoiceParser.parse("Maria's birthday is on 12 March", now).draft
        val s = ReadBack.summary(d, today, false)
        assertTrue(s, s.contains("every year"))
        assertTrue(s, s.contains("3 days before"))
    }

    @Test fun upcomingBirthdays() {
        val a = Entry(id = "a", title = "Anna's birthday", date = LocalDate.of(2020, 12, 10), recurrence = Recurrence.YEARLY)
        val b = Entry(id = "b", title = "Wedding anniversary", date = LocalDate.of(2020, 12, 6), recurrence = Recurrence.YEARLY)
        val c = Entry(id = "c", title = "Far away", date = LocalDate.of(2020, 6, 1), recurrence = Recurrence.YEARLY)
        val list = PersonalDates.upcoming(listOf(a, b, c), today, 30)
        assertEquals(listOf("b", "a"), list.map { it.first.id })
        val r = Assistant.interpret("Whose birthday is coming up?", listOf(a, b, c), now)
        assertTrue(r is Reply.Answer)
        assertEquals(2, (r as Reply.Answer).lines.size)
        assertTrue(Assistant.interpret("Ποιος έχει γενέθλια;", listOf(a), now) is Reply.Answer)
        // Saying a birthday still creates it
        assertTrue(Assistant.interpret("Maria's birthday is on 12 March", emptyList(), now) is Reply.Create)
    }

    @Test fun earlyText() {
        assertEquals("In 3 days · Mon 7 Dec", PersonalDates.earlyText(LocalDate.of(2026, 12, 7), today))
        assertEquals("Tomorrow · Sat 5 Dec", PersonalDates.earlyText(tomorrow, today))
        assertEquals("Today", PersonalDates.earlyText(today, today))
    }

    // ---------------- end-of-day wrap ----------------
    private val call = Entry(id = "call", title = "Call the bank", date = today, createdAt = 1)
    private val deck = Entry(id = "deck", title = "Send the deck", date = today.minusDays(2), createdAt = 2)
    private val doneTask = Entry(id = "done", title = "Pay rent", date = today, completedDates = setOf(today))
    private val daily = Entry(id = "daily", title = "Stretch", date = today.minusDays(10), recurrence = Recurrence.DAILY)
    private val later = Entry(id = "later", title = "Book flights", date = tomorrow)
    private val meeting = Entry(id = "meet", title = "Board meeting", date = today, time = LocalTime.of(10, 0))
    private val all = listOf(call, deck, doneTask, daily, later, meeting)

    @Test fun openItemsAreUnfinishedOneOffTasks() {
        val items = Wrap.openItems(all, today)
        assertEquals(listOf("deck", "call"), items.map { it.entry.id })
    }

    @Test fun moveAllToTomorrowWithUndo() {
        val (change, undo) = Wrap.moveAllToTomorrow(Wrap.openItems(all, today), today)
        assertTrue(change.upserts.all { it.date == tomorrow })
        assertEquals(setOf(today, today.minusDays(2)), undo.upserts.map { it.date }.toSet())
    }

    @Test fun wrapSpeech() {
        val items = Wrap.openItems(all, today)
        assertEquals("2 things are still open: Send the deck and Call the bank. Shall I move them to tomorrow?", Wrap.speech(items, false))
        assertTrue(Wrap.speech(items, true).contains("Να τα μεταφέρω για αύριο"))
        assertEquals("Everything's done for today. Well done.", Wrap.speech(emptyList(), false))
        assertEquals("2 open · Send the deck, Call the bank", Wrap.summary(items, false))
    }

    @Test fun voiceStillOpenAndMoveAll() {
        val q = Assistant.interpret("What's still open?", all, now)
        assertTrue(q is Reply.Answer)
        assertEquals(2, (q as Reply.Answer).lines.size)
        assertTrue(Assistant.interpret("Τι έμεινε;", all, now) is Reply.Answer)

        for (s in listOf("Move everything to tomorrow", "move the rest to tomorrow", "Push what's left to tomorrow", "Μετέφερε τα υπόλοιπα για αύριο", "Όλα για αύριο")) {
            val r = Assistant.interpret(s, all, now)
            assertTrue(s, r is Reply.Act)
            assertEquals(s, 2, (r as Reply.Act).change.upserts.size)
        }
        // A normal move still targets one entry
        val one = Assistant.interpret("Move the board meeting to tomorrow at 11", all, now)
        assertTrue(one is Reply.Act)
        assertEquals("meet", (one as Reply.Act).change.upserts.single().id)
        // Nothing open
        assertTrue(Assistant.interpret("Move everything to tomorrow", listOf(meeting), now) is Reply.NotFound)
    }

    // ---------------- quiet mode ----------------
    @Test fun nightHoursCrossMidnight() {
        val s = LocalTime.of(22, 0); val e = LocalTime.of(7, 0)
        assertTrue(Quiet.isNight(LocalTime.of(23, 30), s, e))
        assertTrue(Quiet.isNight(LocalTime.of(3, 0), s, e))
        assertFalse(Quiet.isNight(LocalTime.of(7, 0), s, e))
        assertFalse(Quiet.isNight(LocalTime.of(12, 0), s, e))
        assertTrue(Quiet.isNight(LocalTime.of(14, 0), LocalTime.of(13, 0), LocalTime.of(15, 0)))
    }

    @Test fun quietReasons() {
        val off = QuietSettings()
        val on = QuietSettings(duringAppointments = true, atNight = true)
        val at1030 = LocalDateTime.of(today, LocalTime.of(10, 30))
        assertNull(Quiet.reason(at1030, all, off))
        assertEquals(Quiet.Reason.APPOINTMENT, Quiet.reason(at1030, all, on))
        // the meeting's own alert is not silenced by itself
        assertNull(Quiet.reason(LocalDateTime.of(today, LocalTime.of(10, 0)), all, on, exceptId = "meet"))
        assertNull(Quiet.reason(LocalDateTime.of(today, LocalTime.of(11, 0)), all, on))
        assertEquals(Quiet.Reason.NIGHT, Quiet.reason(LocalDateTime.of(today, LocalTime.of(23, 0)), all, on))
        // a finished (done) appointment doesn't count
        val done = meeting.copy(completedDates = setOf(today))
        assertNull(Quiet.reason(at1030, listOf(done), on))
    }

    // ---------------- cover-screen countdown ----------------
    @Test fun countdownParts() {
        val at = LocalDateTime.of(today, LocalTime.of(20, 0))
        assertEquals(Countdown.Parts("42:07", "min"), Countdown.parts(at.minusMinutes(42).minusSeconds(7), at))
        assertEquals(Countdown.Parts("2 h 05", "to go"), Countdown.parts(at.minusMinutes(125), at))
        assertEquals(Countdown.Parts("Now", "started"), Countdown.parts(at.plusMinutes(2), at))
        assertEquals(Countdown.Parts("3 days", "to go"), Countdown.parts(at.minusDays(3), at))
        assertEquals("λεπτά", Countdown.parts(at.minusMinutes(5), at, greek = true).small)
        assertEquals(1000L, Countdown.tickMillis(at.minusMinutes(10), at))
        assertEquals(20_000L, Countdown.tickMillis(at.minusHours(3), at))
        assertEquals(20_000L, Countdown.tickMillis(at, null))
    }
}
