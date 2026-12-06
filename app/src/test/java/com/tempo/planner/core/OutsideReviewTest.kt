package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Regression tests for the findings of the external code review of v0.6.1. */
class OutsideReviewTest {
    private val athens = ZoneId.of("Europe/Athens")

    // ---------------- 1. reminder timing across daylight-saving changes ----------------
    // Athens: clocks go 03:00 → 04:00 on 28 March 2027 and 04:00 → 03:00 on 31 October 2027.

    @Test fun springForwardReminderIsThirtyRealMinutesBeforeStart() {
        val day = LocalDate.of(2027, 3, 28)
        // 30-minute reminder plus the "Starting now" alert (lead 0).
        val e = Entry(title = "Early flight", date = day, time = LocalTime.of(4, 10), reminders = listOf(30, 0))
        val start = Instant.parse("2027-03-28T01:10:00Z") // 04:10 EEST
        val (d1, first) = e.nextReminderAt(day.atStartOfDay(athens).toInstant(), athens)!!
        assertEquals(day, d1)
        assertEquals(start.minusSeconds(30 * 60), first) // 02:40 local, before the jump; was 04:40 (after the start)
        assertEquals(LocalDateTime.of(2027, 3, 28, 2, 40), e.nextReminder(LocalDateTime.of(2027, 3, 28, 0, 0), athens)!!.second)
        // After it fires, the start alert still comes (it used to be skipped).
        val (_, second) = e.nextReminderAt(first, athens)!!
        assertEquals(start, second)
        assertNull(e.nextReminderAt(second, athens))
    }

    @Test fun fallBackReminderIsOneRealHourBeforeStart() {
        val day = LocalDate.of(2027, 10, 31)
        // 04:10 is after the repeated hour (EET, UTC+2) = 02:10 UTC.
        val e = Entry(title = "Gym", date = day, time = LocalTime.of(4, 10), reminders = listOf(60, 0))
        val start = Instant.parse("2027-10-31T02:10:00Z")
        val (_, first) = e.nextReminderAt(day.atStartOfDay(athens).toInstant(), athens)!!
        // One real hour before: the second 03:10 of the night, not the first one (two hours early).
        assertEquals(Instant.parse("2027-10-31T01:10:00Z"), first)
        val (_, second) = e.nextReminderAt(first, athens)!!
        assertEquals(start, second)
        assertNull(e.nextReminderAt(second, athens))
    }

    @Test fun reminderAcrossTheClockChangeFromTheEveningBefore() {
        // 2-hour reminder for 04:30 on spring-forward day: 04:30 EEST = 01:30Z, so 23:30Z = 01:30 EET.
        val e = Entry(title = "Taxi", date = LocalDate.of(2027, 3, 28), time = LocalTime.of(4, 30), reminders = listOf(120))
        val (_, at) = e.nextReminderAt(Instant.parse("2027-03-27T12:00:00Z"), athens)!!
        assertEquals(Instant.parse("2027-03-27T23:30:00Z"), at)
    }

    @Test fun repeatingReminderChainsOverTheChange() {
        val e = Entry(title = "Pills", date = LocalDate.of(2027, 3, 27), time = LocalTime.of(8, 0), reminders = listOf(15), recurrence = Recurrence.DAILY)
        val (_, sat) = e.nextReminderAt(Instant.parse("2027-03-27T00:00:00Z"), athens)!!
        assertEquals(Instant.parse("2027-03-27T05:45:00Z"), sat) // 07:45 EET
        val (sun, next) = e.nextReminderAt(sat, athens)!!
        assertEquals(LocalDate.of(2027, 3, 28), sun)
        assertEquals(Instant.parse("2027-03-28T04:45:00Z"), next) // 07:45 EEST
    }

    @Test fun taskReminderInTheMissingHourFiresRightAfterIt() {
        val e = Entry(title = "Water plants", date = LocalDate.of(2027, 3, 28), taskReminderTime = LocalTime.of(3, 30))
        val (_, at) = e.nextReminderAt(Instant.parse("2027-03-27T12:00:00Z"), athens)!!
        assertEquals(Instant.parse("2027-03-28T01:30:00Z"), at) // 04:30 EEST: 03:30 doesn't exist that night
    }

    @Test fun ordinaryDayUnchanged() {
        val e = Entry(title = "Call", date = LocalDate.of(2027, 5, 4), time = LocalTime.of(10, 0), reminders = listOf(15))
        assertEquals(LocalDateTime.of(2027, 5, 4, 9, 45), e.nextReminder(LocalDateTime.of(2027, 5, 4, 0, 0), athens)!!.second)
        assertEquals(listOf(LocalDateTime.of(2027, 5, 4, 9, 45)), e.triggersOn(e.date, athens))
    }

    // ---------------- 2. bulk postponement and promises ----------------
    private val today = LocalDate.of(2026, 12, 9)
    private val tomorrow = today.plusDays(1)
    private val task = Entry(id = "t", title = "Send the deck", date = today, createdAt = 1)
    private val old = Entry(id = "o", title = "Call the bank", date = today.minusDays(1), createdAt = 2)
    private val promise = Entry(id = "p", title = "Numbers to Maria", date = today, promise = true, promisedTo = "Maria", taskReminderTime = LocalTime.of(9, 0), createdAt = 3)
    private val all = listOf(task, old, promise)

    @Test fun promisesStayOpenButAreNotMovedInBulk() {
        val items = Wrap.openItems(all, today)
        assertEquals(3, items.size) // still listed as open
        val (change, undo) = Wrap.moveAllToTomorrow(items, today)
        assertEquals(setOf("t", "o"), change.upserts.map { it.id }.toSet())
        assertTrue(change.upserts.all { it.date == tomorrow })
        assertEquals(setOf("t", "o"), undo.upserts.map { it.id }.toSet())
    }

    @Test fun voiceMoveAllLeavesPromisesAlone() {
        val now = LocalDateTime.of(today, LocalTime.of(19, 0))
        val r = Assistant.interpret("Move everything to tomorrow", all, now)
        assertTrue(r is Reply.Act)
        assertFalse((r as Reply.Act).change.upserts.any { it.promise })
        assertEquals(2, r.change.upserts.size)
        // Only a promise open: nothing is moved.
        assertTrue(Assistant.interpret("Move everything to tomorrow", listOf(promise), now) is Reply.NotFound)
        assertTrue(Assistant.interpret("Όλα για αύριο", listOf(promise), now) is Reply.NotFound)
    }

    @Test fun wrapSpeechSaysPromisesKeepTheirDeadline() {
        val items = Wrap.openItems(all, today)
        val en = Wrap.speech(items, false)
        assertTrue(en, en.contains("The promise keeps its deadline. Shall I move the 2 tasks to tomorrow?"))
        val el = Wrap.speech(items, true)
        assertTrue(el, el.contains("Η υπόσχεση κρατά την προθεσμία της. Να μεταφέρω τις 2 εργασίες για αύριο;"))
        // Only promises: no question at all.
        val only = Wrap.speech(Wrap.openItems(listOf(promise), today), false)
        assertFalse(only, only.contains("?"))
    }

    @Test fun notificationMovesOnlyWhatItListed() {
        val listed = Wrap.movable(Wrap.openItems(all, today)).map { it.entry.id }
        // After the notification appeared: a new task was added and the old one was done.
        val added = Entry(id = "new", title = "Added later", date = today, createdAt = 9)
        val now = listOf(task, old.copy(completedDates = setOf(old.date)), promise, added)
        val (change, undo) = Wrap.moveListed(now, listed + "p", today)
        assertEquals(listOf("t"), change.upserts.map { it.id }) // not "new", not the done one, never the promise
        assertEquals(today, undo.upserts.single().date)
    }

    @Test fun notificationUndoPutsBackOnlyUnchangedItems() {
        val moved = listOf(task.copy(date = tomorrow), old.copy(date = tomorrow))
        // The user then moved "o" again by hand to another day.
        val current = listOf(moved[0], moved[1].copy(date = tomorrow.plusDays(3)))
        val undo = Wrap.undoMove(current, mapOf("t" to today, "o" to today.minusDays(1)), tomorrow)
        assertEquals(listOf("t" to today), undo.upserts.map { it.id to it.date })
    }

    // ---------------- 3. SMS status ----------------
    private val maria = Contact(id = "1", name = "Maria", phones = listOf(Contact.Phone("+30 690 000 0000", mobile = true)))

    @Test fun sentOnlyWhenEveryPartIsConfirmed() {
        val t = SmsStatus.Tracker(parts = 3)
        assertNull(t.onPart(SmsStatus.RESULT_OK))
        assertNull(t.onPart(SmsStatus.RESULT_OK))
        assertEquals(SmsOutcome.Sent, t.onPart(SmsStatus.RESULT_OK))
    }

    @Test fun anyFailedPartFailsTheMessage() {
        val t = SmsStatus.Tracker(parts = 2)
        assertEquals(SmsOutcome.Failed(SmsFailure.NO_SERVICE), t.onPart(SmsStatus.ERROR_NO_SERVICE))
        assertNull(t.onPart(SmsStatus.RESULT_OK)) // late part ignored
        assertNull(t.timeout())
        assertEquals(SmsOutcome.Failed(SmsFailure.NO_SERVICE), t.outcome)
    }

    @Test fun failureReasons() {
        assertEquals(SmsFailure.RADIO_OFF, SmsStatus.failureFor(SmsStatus.ERROR_RADIO_OFF))
        assertEquals(SmsFailure.GENERIC, SmsStatus.failureFor(SmsStatus.ERROR_GENERIC_FAILURE))
        assertEquals(SmsFailure.NO_DEFAULT_SIM, SmsStatus.failureFor(SmsStatus.ERROR_NO_DEFAULT_SMS_APP))
        assertEquals(SmsFailure.OTHER, SmsStatus.failureFor(999))
    }

    @Test fun noAnswerIsNotSent() {
        val t = SmsStatus.Tracker(parts = 1)
        assertEquals(SmsOutcome.NoAnswer, t.timeout())
        assertNull(t.onPart(SmsStatus.RESULT_OK))
    }

    @Test fun smsWordingEnglishAndGreek() {
        assertEquals("Sending to Maria…", SmsStatus.sendingSpeech(maria, false))
        assertTrue(SmsStatus.sendingSpeech(maria, true).startsWith("Αποστολή"))
        assertTrue(SmsStatus.failedSpeech(maria, SmsFailure.NO_SERVICE, false).contains("no mobile signal"))
        assertTrue(SmsStatus.failedSpeech(maria, SmsFailure.NO_SERVICE, true).contains("σήμα"))
        assertTrue(SmsStatus.failedSpeech(maria, SmsFailure.NO_DEFAULT_SIM, false).contains("Messages"))
        assertFalse(SmsStatus.noAnswerSpeech(maria, false).startsWith("Sent"))
    }

    // ---------------- 6. place reminders: saved vs armed ----------------
    @Test fun fenceStatusCodes() {
        assertEquals(FenceProblem.LOCATION_OFF, FenceStatus.problemFor(1000))
        assertEquals(FenceProblem.TOO_MANY, FenceStatus.problemFor(1001))
        assertEquals(FenceProblem.TOO_MANY, FenceStatus.problemFor(1002))
        assertEquals(FenceProblem.NO_PERMISSION, FenceStatus.problemFor(1004))
        assertEquals(FenceProblem.TOO_FREQUENT, FenceStatus.problemFor(1005))
        assertEquals(FenceProblem.OTHER, FenceStatus.problemFor(13))
    }

    @Test fun fenceLines() {
        val r = PlaceReminder(text = "Call mum", place = Place.HOME, trigger = PlaceTrigger.ARRIVE)
        assertEquals("Saved · active", FenceStatus.line(FenceStatus.forReminder(r, true, FenceState.Armed), false))
        assertEquals("Saved · not active: set the place in Settings", FenceStatus.line(FenceStatus.forReminder(r, false, FenceState.Armed), false))
        val off = FenceState.NotArmed(FenceProblem.LOCATION_OFF)
        assertEquals("Saved · not active: the phone's Location is off", FenceStatus.line(off, false))
        assertTrue(FenceStatus.line(off, true).startsWith("Αποθηκεύτηκε · δεν είναι ενεργή"))
        assertTrue(FenceStatus.canRetry(off))
        assertFalse(FenceStatus.canRetry(FenceState.NotArmed(FenceProblem.NO_PLACE_SET)))
        assertFalse(FenceStatus.canRetry(FenceState.Armed))
    }

    // ---------------- 7. speech privacy wording ----------------
    @Test fun speechNoteExplainsTheDifference() {
        val en = Privacy.speechNote(false)
        assertTrue(en.contains("stored only on this phone"))
        assertTrue(en.contains("may send the audio"))
        val el = Privacy.speechNote(true)
        assertTrue(el.contains("μόνο σε αυτό το τηλέφωνο"))
        assertTrue(el.contains("μπορεί να στέλνει τον ήχο"))
    }
}
