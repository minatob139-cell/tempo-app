package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

/** Fixed "now": Monday 7 December 2026, 07:30 (briefing time). */
class GamePlanTest {
    private val now = LocalDateTime.of(2026, 12, 7, 7, 30)
    private val d = now.toLocalDate()
    private fun at(h: Int, m: Int = 0) = LocalTime.of(h, m)

    private val standup = Entry(id = "a", title = "Team standup", date = d, time = at(9))
    private val board = Entry(id = "b", title = "Board review", date = d, time = at(11), location = "HQ")
    private val lunch = Entry(id = "c", title = "Lunch with Nikos", date = d, time = at(13))
    private val visa = Entry(id = "d", title = "Call with Visa", date = d, time = at(16))
    private val invoice = Entry(id = "t", title = "Send invoice", date = d)
    private val maria = Entry(id = "p", title = "The numbers for Maria", date = d, promise = true, promisedTo = "Maria", taskReminderTime = at(9))
    private val nikos = Entry(id = "p2", title = "Deck for Nikos", date = d.plusDays(1), promise = true, promisedTo = "Nikos", taskReminderTime = at(9))
    private val parking = Entry(id = "old", title = "Renew parking", date = d.minusDays(2))
    private val busyDay = listOf(standup, board, lunch, visa, invoice, maria, nikos, parking)

    @Test fun fullDayEnglish() {
        val p = GamePlanner.build(busyDay, now, greek = false)
        assertEquals(
            "Today you have 4 meetings, from 09:00 to 16:00. The big one is Board review at 11:00. " +
                "You're free from 14:00 to 16:00 and after 17:00. Promise due today: The numbers for Maria. " +
                "One task: Send invoice. One task left over from earlier days. Due tomorrow: Deck for Nikos.",
            p.speech,
        )
        assertEquals("b", p.bigOne?.id)
        assertEquals(listOf("a", "b", "c", "d", "p", "t", "old", "p2"), p.lines.map { it.entryId })
    }

    @Test fun fullDayGreek() {
        val p = GamePlanner.build(busyDay, now, greek = true)
        assertTrue(p.speech, p.speech.startsWith("Σήμερα έχετε 4 ραντεβού, από τις 09:00 έως τις 16:00. Το σημαντικότερο: Board review στις 11:00."))
        assertTrue(p.speech.contains("Είστε ελεύθερος από τις 14:00 έως τις 16:00 και μετά τις 17:00."))
        assertTrue(p.speech.contains("Υπόσχεση για σήμερα: The numbers for Maria."))
        assertTrue(p.speech.contains("Για αύριο έχετε υποσχεθεί: Deck for Nikos."))
    }

    @Test fun noBigOneSaysFirstUp() {
        val p = GamePlanner.build(listOf(standup, lunch), now, greek = false)
        assertNull(p.bigOne)
        assertTrue(p.speech, p.speech.contains("First up: Team standup at 09:00."))
    }

    @Test fun greekKeywordsMakeTheBigOne() {
        val pitch = Entry(id = "g", title = "Παρουσίαση στον πελάτη", date = d, time = at(15))
        val p = GamePlanner.build(listOf(standup, pitch), now, greek = true)
        assertEquals("g", p.bigOne?.id)
        assertTrue(p.speech.contains("Το σημαντικότερο: Παρουσίαση στον πελάτη στις 15:00."))
    }

    @Test fun oneMeeting() {
        val p = GamePlanner.build(listOf(board), now, greek = false)
        assertTrue(p.speech, p.speech.startsWith("Today you have one meeting: Board review at 11:00. You're free from 08:00 to 11:00 and after 12:00."))
    }

    @Test fun personalMakesAppointments() {
        val dentist = Entry(title = "Dentist", date = d, time = at(17), category = Category.PERSONAL)
        val p = GamePlanner.build(listOf(standup, dentist), now, greek = false)
        assertTrue(p.speech, p.speech.startsWith("Today you have 2 appointments"))
    }

    @Test fun packedDayHasNoFreeHour() {
        val day = (8..18).map { Entry(title = "Slot $it", date = d, time = at(it)) }
        val p = GamePlanner.build(day, now, greek = false)
        assertTrue(p.speech, p.speech.contains("There's no free hour between meetings."))
        assertTrue(p.free.isEmpty())
    }

    @Test fun emptyDay() {
        assertEquals("Nothing scheduled today. Enjoy it.", GamePlanner.build(emptyList(), now, greek = false).speech)
        assertEquals("Δεν έχετε τίποτα προγραμματισμένο σήμερα. Απολαύστε τη μέρα.", GamePlanner.build(emptyList(), now, greek = true).speech)
    }

    @Test fun onlyTasks() {
        val p = GamePlanner.build(listOf(invoice), now, greek = false)
        assertEquals("No meetings today, so the day is yours. One task: Send invoice.", p.speech)
    }

    @Test fun afternoonSaysRestOfDayAndSkipsFinished() {
        val p = GamePlanner.build(busyDay, now.withHour(14).withMinute(0), greek = false)
        assertTrue(p.speech, p.speech.startsWith("For the rest of today you have one meeting: Call with Visa at 16:00. You're free from 14:00 to 16:00 and after 17:00."))
    }

    @Test fun doneItemsAreLeftOut() {
        val p = GamePlanner.build(listOf(standup.copy(completedDates = setOf(d)), invoice.copy(completedDates = setOf(d))), now, greek = false)
        assertEquals("Nothing scheduled today. Enjoy it.", p.speech)
    }

    @Test fun manyTasksAreShortened() {
        val tasks = (1..5).map { Entry(title = "Task $it", date = d) }
        val p = GamePlanner.build(tasks, now, greek = false)
        assertTrue(p.speech, p.speech.endsWith("5 tasks: Task 1, Task 2, Task 3 and 2 more."))
    }

    @Test fun overduePromise() {
        val late = maria.copy(date = d.minusDays(1))
        val p = GamePlanner.build(listOf(late), now, greek = false)
        assertTrue(p.speech, p.speech.contains("Overdue promise: The numbers for Maria."))
        assertFalse(p.speech.contains("left over"))
    }

    // ---------------- free blocks ----------------
    @Test fun freeBlocksLongestTwoInOrder() {
        val b = GamePlanner.freeBlocks(listOf(at(9), at(11), at(13), at(16)), now)
        assertEquals(listOf(FreeBlock(at(14), at(16)), FreeBlock(at(17), at(19))), b)
    }

    @Test fun freeBlocksStartFromNowRounded() {
        val b = GamePlanner.freeBlocks(listOf(at(16)), now.withHour(13).withMinute(5))
        assertEquals(listOf(FreeBlock(at(13, 15), at(16)), FreeBlock(at(17), at(19))), b)
    }

    @Test fun freeBlocksIgnoreShortGaps() {
        val b = GamePlanner.freeBlocks(listOf(at(8), at(9, 30), at(11), at(12, 30), at(14), at(15, 30), at(17)), now)
        assertEquals(listOf(FreeBlock(at(18), at(19))), b)
    }

    @Test fun freeBlocksAfterEndOfDay() {
        assertTrue(GamePlanner.freeBlocks(listOf(at(9)), now.withHour(20)).isEmpty())
    }

    // ---------------- voice ----------------
    @Test fun askForGamePlan() {
        val r = Assistant.interpret("What's my game plan?", busyDay, now) as Reply.Answer
        assertEquals("Today's game plan", r.title)
        assertTrue(r.speech.startsWith("Today you have 4 meetings"))
        val g = Assistant.interpret("Ενημέρωσέ με", busyDay, now) as Reply.Answer
        assertTrue(g.speech, g.speech.startsWith("Σήμερα έχετε 4 ραντεβού"))
    }
}
