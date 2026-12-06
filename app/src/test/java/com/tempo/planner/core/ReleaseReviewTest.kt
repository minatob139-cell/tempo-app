package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

/** Fixes from the 0.5.0 pre-release review. */
class ReleaseReviewTest {
    // Monday 10:00
    private val now = LocalDateTime.of(2026, 12, 7, 10, 0)

    // ---------- a message is sent only on a clear yes ----------
    @Test fun plainYesSends() {
        listOf("yes", "Yes please", "send it", "Send", "okay", "go ahead", "ναι", "Στείλ' το", "στείλε το", "εντάξει").forEach {
            assertTrue(it, Messaging.isSendYes(it))
        }
    }

    @Test fun yesWithANoDoesNotSend() {
        listOf(
            "okay, don't send it", "ok wait", "yes no", "right, hold on", "sure, not yet", "okay cancel",
            "εντάξει, όχι ακόμα", "ναι, περίμενε", "οκ μην το στείλεις",
        ).forEach {
            assertFalse(it, Messaging.isSendYes(it))
            assertTrue(it, Messaging.isSendNo(it))
        }
    }

    // ---------- "text Maria tomorrow at 10" is for later ----------
    private val maria = Contact("1", "Μαρία Παπαδοπούλου", listOf(Contact.Phone("6944000000", mobile = true)))

    private fun later(text: String): Boolean {
        val req = Messaging.parse(text)!!
        return Messaging.isForLater(text, Messaging.split(req, listOf(maria)), now)
    }

    @Test fun onlyADayOrTimeIsATask() {
        assertTrue(later("text Maria tomorrow at 10"))
        assertTrue(later("text Maria at 5"))
        assertTrue(later("message the team about the launch on Friday")) // nobody called "team"
    }

    @Test fun aRealMessageStaysAMessage() {
        assertFalse(later("text Maria I'll be there at 5"))
        assertFalse(later("text Maria that I'm running late"))
        assertFalse(later("text Maria I'm running late"))
        assertFalse(later("στείλε μήνυμα στη Μαρία ότι αργώ"))
        assertFalse(later("στείλε μήνυμα στη Μαρία ότι θα έρθω αύριο στις 5"))
    }

    // ---------- alarms only for the next time round ----------
    private fun onDay(text: String, at: LocalDateTime = now) = Clock.parse(text, at) as ClockRequest.AlarmOnDay

    @Test fun alarmOnAnotherDayBecomesAReminder() {
        // The Clock app would ring tomorrow at 7, not on Friday.
        onDay("wake me up at 7 on Friday").parse.draft.let {
            assertEquals(java.time.LocalDate.of(2026, 12, 11), it.date)
            assertEquals(LocalTime.of(7, 0), it.time)
            assertEquals(listOf(0), it.reminders)
            assertEquals("Alarm", it.title)
        }
        // Said at 10:00: the Clock app would ring today at 11.
        onDay("set an alarm for 11 tomorrow").parse.draft.let {
            assertEquals(java.time.LocalDate.of(2026, 12, 8), it.date)
            assertEquals(LocalTime.of(11, 0), it.time)
        }
        onDay("wake me up every weekday at 7").parse.let {
            assertTrue(it.draft.recurrence != Recurrence.NONE)
            assertTrue(it.clarifications.isEmpty())
        }
        assertEquals("Ξυπνητήρι", onDay("ξύπνα με την Παρασκευή στις 7").parse.draft.title)
    }

    @Test fun alarmForTheNextTimeRoundStillWorks() {
        assertEquals(LocalTime.of(7, 0), (Clock.parse("wake me up at 7", now) as ClockRequest.Alarm).time)
        assertEquals(LocalTime.of(6, 30), (Clock.parse("set an alarm for 6:30 tomorrow", now) as ClockRequest.Alarm).time)
        assertEquals(LocalTime.of(18, 0), (Clock.parse("set an alarm for 6 pm today", now) as ClockRequest.Alarm).time)
        assertNotNull(Clock.parse("βάλε ξυπνητήρι για αύριο στις 6:30", now))
        // After midnight, "tomorrow at 7" means the coming morning.
        assertNotNull(Clock.parse("wake me up tomorrow at 7", LocalDateTime.of(2026, 12, 7, 1, 0)))
    }

    // ---------- names that start like "at", "in", "on" ----------
    @Test fun namesStartingWithShortWordsAreCalled() {
        assertEquals("Athena", Calling.parse("call Athena", now)?.name)
        assertEquals("Ingrid", Calling.parse("call Ingrid", now)?.name)
        assertEquals("Onur", Calling.parse("ring Onur", now)?.name)
        assertEquals("Forest", Calling.parse("call Forest", now)?.name)
    }

    @Test fun notAPerson() {
        assertNull(Calling.parse("call it a day", now))
        assertNull(Calling.parse("call off the meeting", now))
        assertNull(Calling.parse("call with Visa", now))
        assertNull(Calling.parse("call me", now))
    }
}
