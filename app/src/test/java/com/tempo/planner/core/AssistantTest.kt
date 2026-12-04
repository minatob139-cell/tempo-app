package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Fixed "now": Friday 4 December 2026, 21:00. */
class AssistantTest {
    private val now = LocalDateTime.of(2026, 12, 4, 21, 0)
    private val today = now.toLocalDate()
    private val tomorrow = today.plusDays(1)

    private val visa = Entry(id = "visa", title = "Call with Visa", date = LocalDate.of(2026, 12, 8), time = LocalTime.of(15, 0), reminders = listOf(30))
    private val board = Entry(id = "board", title = "Board meeting", date = tomorrow, time = LocalTime.of(10, 0), location = "Office")
    private val dog = Entry(id = "dog", title = "Walk the dog", date = today, time = LocalTime.of(18, 0), recurrence = Recurrence.DAILY, category = Category.PERSONAL)
    private val partner = Entry(id = "partner", title = "Follow up with the partner", date = tomorrow)
    private val standup = Entry(id = "standup", title = "Team standup", date = LocalDate.of(2026, 12, 7), time = LocalTime.of(9, 30),
        recurrence = Recurrence.WEEKLY, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
    private val all = listOf(visa, board, dog, partner, standup)

    private fun ask(s: String) = Assistant.interpret(s, all, now)

    @Test fun whatsNext() {
        val r = ask("What's next?") as Reply.Answer
        assertEquals("Next up: Walk the dog, tomorrow at 18:00.".let { _ -> r.speech.startsWith("Next up: Board meeting, tomorrow at 10:00") }, true)
        assertTrue(r.speech.contains("Office"))
    }

    @Test fun whatTomorrow() {
        val r = ask("What do I have tomorrow?") as Reply.Answer
        assertEquals(listOf("Board meeting", "Walk the dog", "Follow up with the partner"), r.lines.map { it.title })
        assertTrue(r.speech.startsWith("Tomorrow, you have 2 appointments and 1 task."))
    }

    @Test fun greekQuestion() {
        val r = ask("Τι έχω αύριο;") as Reply.Answer
        assertTrue(r.speech.startsWith("Αύριο έχετε 2 ραντεβού και 1 εργασία."))
        val n = ask("Ποιο είναι το επόμενο ραντεβού;") as Reply.Answer
        assertTrue(n.speech.startsWith("Επόμενο: Board meeting, αύριο στις 10:00"))
    }

    @Test fun week() {
        val r = ask("What's my week?") as Reply.Answer
        assertTrue(r.lines.isNotEmpty())
        assertTrue(r.speech.startsWith("This week you have"))
    }

    @Test fun freeOrBusy() {
        val busy = ask("Am I free tomorrow at 10:30?") as Reply.Answer
        assertTrue(busy.speech.contains("Board meeting"))
        val free = ask("Am I free tomorrow at 13:00?") as Reply.Answer
        assertTrue(free.speech.startsWith("You're free tomorrow at 13:00"))
    }

    @Test fun cancelOneOff() {
        val r = ask("Cancel the call with Visa") as Reply.Act
        assertEquals(listOf("visa"), r.change.deletes)
        assertEquals(listOf(visa), r.undo.upserts)
        assertTrue(r.speech.startsWith("I cancelled Call with Visa"))
    }

    @Test fun cancelRecurringSkipsOnlyNext() {
        val r = ask("Cancel the standup") as Reply.Act
        val updated = r.change.upserts.single()
        assertEquals(setOf(LocalDate.of(2026, 12, 7)), updated.skippedDates)
        assertTrue(r.speech.contains("series stays"))
    }

    @Test fun moveTime() {
        val r = ask("Move the call with Visa to 5 pm") as Reply.Act
        val moved = r.change.upserts.single()
        assertEquals(LocalTime.of(17, 0), moved.time)
        assertEquals(visa.date, moved.date)
        assertEquals(listOf(visa), r.undo.upserts)
    }

    @Test fun moveGreekToThursday() {
        val r = ask("Μετέφερε τη συνάντηση του διοικητικού για την Πέμπτη") // no match by title
        assertTrue(r is Reply.NotFound)
        val r2 = Assistant.interpret("Μετέφερε την κλήση με τη Visa για την Πέμπτη", all, now) as Reply.Act
        assertEquals(LocalDate.of(2026, 12, 10), r2.change.upserts.single().date)
        assertEquals(LocalTime.of(15, 0), r2.change.upserts.single().time)
    }

    @Test fun moveRecurringOccurrenceCreatesSingle() {
        val r = ask("Move the dog walk to 8 pm") as Reply.Act
        assertEquals(2, r.change.upserts.size)
        val series = r.change.upserts.first { it.id == "dog" }
        val single = r.change.upserts.first { it.id != "dog" }
        assertTrue(today in series.skippedDates || tomorrow in series.skippedDates)
        assertEquals(LocalTime.of(20, 0), single.time)
        assertEquals(Recurrence.NONE, single.recurrence)
        assertEquals(listOf(single.id), r.undo.deletes)
    }

    @Test fun markDone() {
        val r = ask("Mark the partner follow up as done") as Reply.Act
        assertEquals(setOf(tomorrow), r.change.upserts.single().completedDates)
    }

    @Test fun createIsDefaultAndLookalikesStayCreate() {
        assertTrue(ask("Schedule the next meeting with Visa tomorrow at 11:00") is Reply.Create)
        assertTrue(ask("Change the oil tomorrow at 10:00") is Reply.Create)
        assertTrue(ask("Βγάλε βόλτα τον σκύλο αύριο στις 7 το πρωί") is Reply.Create)
        assertTrue(ask("Remind me to complete the contract tomorrow") is Reply.Create)
        val c = ask("Make me an appointment for tomorrow 10:30") as Reply.Create
        assertTrue(c.parse.isComplete)
    }

    @Test fun followUpAnswers() {
        val p = VoiceParser.parse("Call with Visa next Tuesday at 3 pm", now)
        val c = p.clarifications.single()
        assertEquals(LocalDate.of(2026, 12, 15), Assistant.resolve("the 15th", c, now)?.date)
        assertEquals(LocalDate.of(2026, 12, 8), Assistant.resolve("the first one", c, now)?.date)
        assertEquals(LocalDate.of(2026, 12, 15), Assistant.resolve("την άλλη", c, now)?.date)
        val t = VoiceParser.parse("Walk the dog at 6", now).clarifications.single()
        assertEquals(LocalTime.of(18, 0), Assistant.resolve("evening", t, now)?.time)
        assertEquals(LocalTime.of(6, 0), Assistant.resolve("το πρωί", t, now)?.time)
    }

    @Test fun yesNo() {
        assertTrue(Assistant.isYes("Yes please"))
        assertTrue(Assistant.isYes("Ναι"))
        assertTrue(Assistant.isNo("no"))
        assertTrue(Assistant.isNo("Όχι"))
        assertTrue(!Assistant.isYes("not now"))
    }
}
