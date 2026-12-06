package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Findings from the third outside review of 0.6.3. */
class ThirdReviewTest {
    private val athens = ZoneId.of("Europe/Athens")
    private fun at(d: LocalDate, h: Int, m: Int) = ZonedDateTime.of(d, LocalTime.of(h, m), athens).toInstant()

    // ---------------- WhatsApp / Viber: off by default, never through a browser ----------------
    @Test fun whatsappDraftNeverUsesAWebAddress() {
        val uri = Messaging.whatsappUri("694 412 3456", "Running late & sorry")
        assertTrue(uri, uri.startsWith("whatsapp://send?"))
        assertFalse(uri, uri.contains("http") || uri.contains("wa.me"))
        assertEquals("whatsapp://send?phone=306944123456&text=Running%20late%20%26%20sorry", uri)
        assertEquals("com.whatsapp", Messaging.WHATSAPP_PACKAGE)
    }

    @Test fun viberDraftUsesTheViberApp() {
        assertEquals("viber://forward?text=%CE%91%CF%81%CE%B3%CF%8E", Messaging.viberUri("Αργώ"))
        assertEquals("com.viber.voip", Messaging.VIBER_PACKAGE)
    }

    @Test fun onlySmsUnlessTurnedOn() {
        assertTrue(Messaging.isAllowed(MessageApp.SMS, whatsappOn = false, viberOn = false))
        assertFalse(Messaging.isAllowed(MessageApp.WHATSAPP, whatsappOn = false, viberOn = false))
        assertFalse(Messaging.isAllowed(MessageApp.VIBER, whatsappOn = false, viberOn = false))
        assertTrue(Messaging.isAllowed(MessageApp.WHATSAPP, whatsappOn = true, viberOn = false))
        assertFalse(Messaging.isAllowed(MessageApp.VIBER, whatsappOn = true, viberOn = false))
        assertTrue(Messaging.isAllowed(MessageApp.VIBER, whatsappOn = false, viberOn = true))
    }

    @Test fun switchedOffAppIsExplained() {
        val en = Messaging.appOffSpeech(MessageApp.WHATSAPP, greek = false)
        assertTrue(en, en.startsWith("WhatsApp is turned off") && en.contains("Settings → Messages"))
        val el = Messaging.appOffSpeech(MessageApp.VIBER, greek = true)
        assertTrue(el, el.contains("Viber") && el.contains("Ρυθμίσεις → Μηνύματα"))
        // Asking for WhatsApp is still recognised as a message (so it can be answered), just not opened.
        assertEquals(MessageApp.WHATSAPP, Messaging.parse("WhatsApp Maria I'm late")!!.app)
    }

    // ---------------- late alarms catch up instead of skipping ----------------
    @Test fun lateAlarmCatchesUpOnTheNextDay() {
        // A daily 10:00 stand-up with a "Starting now" alert. Monday's alarm is held back until Tuesday 10:05:
        // Tuesday's alert, which fell due while waiting, is shown instead of being skipped.
        val mon = LocalDate.of(2027, 1, 11)
        val e = Entry(id = "s", title = "Stand-up", date = mon, time = LocalTime.of(10, 0), reminders = listOf(0), recurrence = Recurrence.DAILY)
        val missed = ReminderCatchUp.missedDates(e, at(mon, 10, 0), at(mon.plusDays(1), 10, 5), athens)
        assertEquals(listOf(mon.plusDays(1)), missed)
    }

    @Test fun sameAppointmentAlertsAreCaughtUp() {
        // 15 min before + at start. The 09:45 alarm arrives at 10:02: the start alert is due too.
        val d = LocalDate.of(2027, 1, 11)
        val e = Entry(id = "a", title = "Dentist", date = d, time = LocalTime.of(10, 0), reminders = listOf(15, 0))
        assertEquals(listOf(d), ReminderCatchUp.missedDates(e, at(d, 9, 45), at(d, 10, 2), athens))
        // And the next alarm is then set after "now", never in the past.
        assertEquals(null, e.nextReminderAt(at(d, 10, 2), athens))
    }

    @Test fun onTimeAlarmHasNothingToCatchUp() {
        val d = LocalDate.of(2027, 1, 11)
        val e = Entry(id = "a", title = "Dentist", date = d, time = LocalTime.of(10, 0), reminders = listOf(15, 0))
        assertTrue(ReminderCatchUp.missedDates(e, at(d, 9, 45), at(d, 9, 45), athens).isEmpty())
        assertTrue(ReminderCatchUp.missedDates(e, at(d, 9, 45), at(d, 9, 50), athens).isEmpty())
    }

    @Test fun veryOldAlertsAreNotReplayed() {
        // Phone asleep for days: only the last few days within 12 hours are shown, not a flood.
        val mon = LocalDate.of(2027, 1, 11)
        val e = Entry(id = "s", title = "Pills", date = mon, time = LocalTime.of(9, 0), reminders = listOf(0), recurrence = Recurrence.DAILY)
        val missed = ReminderCatchUp.missedDates(e, at(mon, 9, 0), at(mon.plusDays(5), 9, 30), athens)
        assertEquals(listOf(mon.plusDays(5)), missed)
    }

    @Test fun doneDaysAreLeftOutByTheCaller() {
        val mon = LocalDate.of(2027, 1, 11)
        val e = Entry(id = "s", title = "Stand-up", date = mon, time = LocalTime.of(10, 0), reminders = listOf(0),
            recurrence = Recurrence.DAILY, completedDates = setOf(mon.plusDays(1)))
        assertTrue(ReminderCatchUp.missedDates(e, at(mon, 10, 0), at(mon.plusDays(1), 10, 5), athens).isEmpty())
    }

    @Test fun phoneSwitchedOffShowsWhatFellDueMeanwhile() {
        // Last alarm fired 08:00; phone off from 08:30 to 11:00. The 10:00 meeting's alerts never fired.
        val d = LocalDate.of(2027, 1, 11)
        val meeting = Entry(id = "m", title = "Board meeting", date = d, time = LocalTime.of(10, 0), reminders = listOf(15, 0))
        val tomorrow = Entry(id = "t", title = "Flight", date = d.plusDays(1), time = LocalTime.of(7, 0), reminders = listOf(60))
        assertEquals(listOf(d), ReminderCatchUp.missedDates(meeting, at(d, 8, 0), at(d, 11, 0), athens))
        assertTrue(ReminderCatchUp.missedDates(tomorrow, at(d, 8, 0), at(d, 11, 0), athens).isEmpty())
    }
}
