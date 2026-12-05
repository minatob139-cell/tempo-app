package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Cases found in the December 2026 code review. */
class ReviewFixesTest {
    /** Saturday 5 December 2026, 10:00. */
    private val now = LocalDateTime.of(2026, 12, 5, 10, 0)
    private val today = now.toLocalDate()
    private val tomorrow = today.plusDays(1)
    private fun say(s: String) = VoiceParser.parse(s, now, askIfUnsure = true)

    // ---------------- money is not a time ----------------
    @Test fun moneyWithDotIsNotATime() {
        val r = say("pay rent 3.50 euros tomorrow at 10")
        assertEquals(LocalTime.of(10, 0), r.draft.time)
        assertEquals(tomorrow, r.draft.date)
        assertEquals("Pay rent 3.50 euros", r.draft.title)
    }

    @Test fun dottedTimesStillWork() {
        assertEquals(LocalTime.of(9, 5), say("call Maria tomorrow at 9.05").draft.time)
        assertEquals(LocalTime.of(15, 30), say("call Maria tomorrow 3.30 pm").draft.time)
        assertEquals(LocalTime.of(15, 30), say("call Maria tomorrow 15.30").draft.time)
        assertEquals(LocalTime.of(17, 30), say("Ραντεβού αύριο στις 17.30").draft.time)
        assertEquals(LocalTime.of(14, 15), say("meeting tomorrow at 14:15").draft.time)
    }

    // ---------------- Greek-style dates with dots ----------------
    @Test fun dottedDates() {
        val r = say("dentist on 12.12 at 10")
        assertEquals(LocalDate.of(2026, 12, 12), r.draft.date)
        assertEquals(LocalTime.of(10, 0), r.draft.time)
        assertEquals("Dentist", r.draft.title)
        assertEquals(LocalDate.of(2027, 1, 3), say("Οδοντίατρος 3.1.2027 στις 10").draft.date)
        // month above 12: a time, not a date
        assertEquals(LocalTime.of(10, 30), say("call Maria tomorrow 10.30").draft.time)
    }

    // ---------------- impossible times are asked for, not guessed ----------------
    @Test fun impossibleClockTimes() {
        assertNull(say("call bank at 25:00 tomorrow").draft.time)
        assertNull(say("meeting at 9:75 tomorrow").draft.time)
        assertFalse(say("meeting at 9:75 tomorrow").isComplete)
    }

    // ---------------- the activity says evening ----------------
    @Test fun dinnerAtEightIsEvening() {
        assertEquals(LocalTime.of(20, 0), say("dinner with Maria at 8 tomorrow").draft.time)
        assertEquals(LocalTime.of(19, 30), say("drinks with Nikos tomorrow at 7:30").draft.time)
        assertEquals(LocalTime.of(21, 0), say("δείπνο με τη Μαρία αύριο στις 9").draft.time)
        assertEquals(LocalTime.of(7, 0), say("breakfast with Anna tomorrow at 7").draft.time)
        // explicit wins
        assertEquals(LocalTime.of(8, 0), say("dinner prep at 8 am tomorrow").draft.time)
        // no activity word: unchanged business-day reading
        assertEquals(LocalTime.of(8, 0), say("call Maria tomorrow at 8").draft.time)
    }

    // ---------------- repeats Vektor can't store are never auto-saved ----------------
    @Test fun unsupportedRepeatsNeedALook() {
        for (s in listOf(
            "team meeting every 2 weeks on Monday at 10",
            "gym every other Friday at 19:00",
            "payroll check fortnightly on Monday at 10",
            "standup every weekday at 9:00 until Christmas",
            "Γυμναστήριο κάθε δεύτερη Τρίτη στις 19:00",
        )) {
            val r = say(s)
            assertTrue(s, r.unsupportedRepeat)
            assertFalse(s, r.isComplete)
        }
        val reply = Assistant.interpret("team meeting every 2 weeks on Monday at 10", emptyList(), now) as Reply.Create
        assertTrue(reply.speech, reply.speech.startsWith("I can't repeat it that way yet"))
        val ok = say("standup every weekday at 9:00")
        assertFalse(ok.unsupportedRepeat)
        assertFalse(say("call Maria tomorrow at 10 until 11").unsupportedRepeat)
    }

    // ---------------- voice cancel / move only acts on the entry you meant ----------------
    private val maria = Entry(id = "maria", title = "Call Maria", date = tomorrow, time = LocalTime.of(9, 0))
    private val board = Entry(id = "board", title = "Board meeting", date = tomorrow, time = LocalTime.of(11, 0))
    private val bank = Entry(id = "bank", title = "Call the bank", date = tomorrow, time = LocalTime.of(15, 0))
    private val all = listOf(maria, board, bank)
    private fun ask(s: String, entries: List<Entry> = all) = Assistant.interpret(s, entries, now)

    @Test fun dateAloneDoesNotPickTheFirstEntry() {
        val r = ask("cancel my meeting tomorrow") as Reply.NotFound
        assertTrue(r.ambiguous)
        assertTrue(r.speech, r.speech.contains("Call Maria") && r.speech.contains("Board meeting"))
        // ...but with one entry that day it is clear
        val one = ask("cancel my appointment tomorrow", listOf(board)) as Reply.Act
        assertEquals(listOf("board"), one.change.deletes)
    }

    @Test fun twoMatchingTitlesAsk() {
        val r = ask("delete the call") as Reply.NotFound
        assertTrue(r.ambiguous)
        assertTrue(ask("move the call to Friday") is Reply.NotFound)
        // the name settles it
        val act = ask("delete the call with the bank") as Reply.Act
        assertEquals(listOf("bank"), act.change.deletes)
        // and so does the time
        val byTime = ask("cancel the call at 9 tomorrow") as Reply.Act
        assertEquals(listOf("maria"), byTime.change.deletes)
    }
}
