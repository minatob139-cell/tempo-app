package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** "Cancel the timer": Vektor can't stop the Clock app's timer, so it clears its tile and opens the Clock app. */
class TimerCancelTest {
    private val now = LocalDateTime.of(2026, 12, 6, 15, 0)

    @Test fun englishCancelPhrases() {
        listOf(
            "Cancel the timer", "cancel timer", "Stop the timer", "stop my timer", "clear the timer",
            "cancel the 5 minute timer", "Turn off the timer", "reset the timer", "cancel all timers",
            "hey vektor cancel the timer", "please stop the countdown", "timer off", "delete the pasta timer",
        ).forEach { assertEquals(it, ClockRequest.CancelTimer(false), Clock.parse(it, now)) }
    }

    @Test fun greekCancelPhrases() {
        listOf(
            "Ακύρωσε το χρονόμετρο", "ακύρωσε χρονόμετρο", "Σταμάτα το χρονόμετρο", "σταμάτησε το χρονόμετρο",
            "Σβήσε το χρονόμετρο", "κλείσε το τάιμερ", "ακύρωσε όλα τα χρονόμετρα",
        ).forEach { assertEquals(it, ClockRequest.CancelTimer(true), Clock.parse(it, now)) }
    }

    @Test fun startingATimerStillWorks() {
        assertEquals(ClockRequest.Timer(600, null, false), Clock.parse("Timer 10 minutes", now))
        assertEquals(ClockRequest.Timer(300, null, false), Clock.parse("set a 5 minute timer", now))
        assertEquals(ClockRequest.Timer(600, null, true), Clock.parse("Χρονόμετρο 10 λεπτά", now))
    }

    @Test fun otherCancelsAreNotAboutTheTimer() {
        // Appointments and alarms still go to the assistant as before.
        listOf("cancel the dentist", "cancel my meeting with Eleni tomorrow", "stop the alarm", "Ακύρωσε τον οδοντίατρο")
            .forEach { assertFalse(it, Clock.parse(it, now) is ClockRequest.CancelTimer) }
    }

    @Test fun speechSaysWhereToStopIt() {
        assertTrue(Clock.cancelTimerSpeech(false, had = true).contains("Clock app"))
        assertTrue(Clock.cancelTimerSpeech(false, had = false).contains("Clock app"))
        assertTrue(Clock.cancelTimerSpeech(true, had = true).contains("Ρολόι"))
        assertTrue(Clock.cancelTimerSpeech(true, had = false).contains("Ρολόι"))
    }
}
