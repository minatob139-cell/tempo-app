package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Fixed "now": Friday 4 December 2026, 21:00. */
class ParserTest {
    private val now = LocalDateTime.of(2026, 12, 4, 21, 0)
    private val today = now.toLocalDate()
    private fun p(s: String) = VoiceParser.parse(s, now, defaultReminder = 15)

    @Test fun exampleVisaCall() {
        val r = p("Schedule a call with Visa next Tuesday at 3 p.m. and remind me 30 minutes before.")
        assertEquals("Call with Visa", r.draft.title)
        assertEquals(LocalTime.of(15, 0), r.draft.time)
        assertEquals(30, r.draft.reminderMinutesBefore)
        // "next Tuesday" is ambiguous -> ask, offering 8 Dec and 15 Dec
        assertEquals(1, r.clarifications.size)
        assertEquals(Clarification.Kind.DATE, r.clarifications[0].kind)
        assertEquals(listOf(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 15)), r.clarifications[0].options.map { it.date })
    }

    @Test fun exampleGreekClient() {
        val r = p("Θύμισέ μου αύριο στις εννέα το πρωί να καλέσω τον πελάτη.")
        assertEquals("Καλέσω τον πελάτη", r.draft.title)
        assertEquals(LocalDate.of(2026, 12, 5), r.draft.date)
        assertEquals(LocalTime.of(9, 0), r.draft.time)
        assertEquals(0, r.draft.reminderMinutesBefore)
        assertTrue(r.clarifications.isEmpty())
        assertTrue(r.greek)
    }

    @Test fun examplePartnerFollowUp() {
        val r = p("Add a task to follow up with the partner this Friday.")
        assertEquals("Follow up with the partner", r.draft.title)
        assertEquals(today, r.draft.date) // today is Friday
        assertNull(r.draft.time)
        assertNull(r.draft.reminderMinutesBefore)
        assertTrue(r.clarifications.isEmpty())
    }

    @Test fun ambiguousHourAsks() {
        val r = p("Meeting with Nikos tomorrow at 6")
        assertEquals("Meeting with Nikos", r.draft.title)
        assertEquals(1, r.clarifications.size)
        assertEquals(Clarification.Kind.TIME, r.clarifications[0].kind)
        assertEquals(listOf(LocalTime.of(6, 0), LocalTime.of(18, 0)), r.clarifications[0].options.map { it.time })
        assertEquals(15, r.draft.reminderMinutesBefore)
    }

    @Test fun twentyFourHourNotAmbiguous() {
        val r = p("Board prep on 12 December at 17:30")
        assertEquals("Board prep", r.draft.title)
        assertEquals(LocalDate.of(2026, 12, 12), r.draft.date)
        assertEquals(LocalTime.of(17, 30), r.draft.time)
        assertTrue(r.clarifications.isEmpty())
    }

    @Test fun personalRecurringDaily() {
        val r = p("Walk the dog every day at 6 pm")
        assertEquals("Walk the dog", r.draft.title)
        assertEquals(Recurrence.DAILY, r.draft.recurrence)
        assertEquals(LocalTime.of(18, 0), r.draft.time)
        assertEquals(Category.PERSONAL, r.draft.category)
        assertEquals(today.plusDays(1), r.draft.date) // 18:00 already passed today
    }

    @Test fun weeklyMultipleDays() {
        val r = p("Gym every Monday and Thursday at 7 in the morning")
        assertEquals("Gym", r.draft.title)
        assertEquals(Recurrence.WEEKLY, r.draft.recurrence)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), r.draft.weekDays)
        assertEquals(LocalTime.of(7, 0), r.draft.time)
        assertEquals(LocalDate.of(2026, 12, 7), r.draft.date)
    }

    @Test fun greekWeeklyAndLocation() {
        val r = p("Κάθε Δευτέρα στις 10 και μισή το πρωί σύσκεψη ομάδας στο γραφείο")
        assertEquals(Recurrence.WEEKLY, r.draft.recurrence)
        assertEquals(setOf(DayOfWeek.MONDAY), r.draft.weekDays)
        assertEquals(LocalTime.of(10, 30), r.draft.time)
        assertEquals("γραφείο", r.draft.location)
        assertEquals("Σύσκεψη ομάδας", r.draft.title)
    }

    @Test fun greekDateAndHalfHourBefore() {
        val r = p("Ραντεβού με τον λογιστή στις 15 Δεκεμβρίου στις 4 το απόγευμα θύμισέ μου μισή ώρα πριν")
        assertEquals(LocalDate.of(2026, 12, 15), r.draft.date)
        assertEquals(LocalTime.of(16, 0), r.draft.time)
        assertEquals(30, r.draft.reminderMinutesBefore)
        assertEquals("Ραντεβού με τον λογιστή", r.draft.title)
    }

    @Test fun relativeMinutes() {
        val r = p("Remind me in 20 minutes to check the contract")
        assertEquals("Check the contract", r.draft.title)
        assertEquals(LocalTime.of(21, 20), r.draft.time)
        assertEquals(today, r.draft.date)
        assertEquals(0, r.draft.reminderMinutesBefore)
    }

    @Test fun locationAtThe() {
        val r = p("Lunch with the CFO at the Hilton on Monday at 1 pm")
        assertEquals("Hilton", r.draft.location)
        assertEquals("Lunch with the CFO", r.draft.title)
        assertEquals(LocalDate.of(2026, 12, 7), r.draft.date)
        assertEquals(LocalTime.of(13, 0), r.draft.time)
    }

    @Test fun sameWeekdayAsks() {
        val r = p("Send the forecast on Friday")
        assertEquals(1, r.clarifications.size)
        assertEquals(listOf(today, today.plusDays(7)), r.clarifications[0].options.map { it.date })
    }

    @Test fun clarificationRollsImplicitDate() {
        val r = p("Call Maria at 7")
        val am = r.clarifications.single().options.first()
        val d = VoiceParser.apply(r, r.draft, am, now)
        assertEquals(LocalTime.of(7, 0), d.time)
        assertEquals(today.plusDays(1), d.date) // 07:00 already passed today
    }

    @Test fun greekTomorrowEveningTask() {
        val r = p("Πρόσθεσε εργασία να στείλω την προσφορά μεθαύριο")
        assertEquals("Στείλω την προσφορά", r.draft.title)
        assertEquals(today.plusDays(2), r.draft.date)
        assertNull(r.draft.time)
    }

    @Test fun hourBeforeIsSixtyMinutes() {
        val r = p("Quarterly review on December 18 at 10 am remind me 1 hour before")
        assertEquals(60, r.draft.reminderMinutesBefore)
        assertEquals("Quarterly review", r.draft.title)
    }

    @Test fun businessHoursNotAsked() {
        val r = p("Weekly pipeline review every Monday at 9:30")
        assertTrue(r.clarifications.isEmpty())
        assertEquals(LocalTime.of(9, 30), r.draft.time)
        assertEquals(LocalTime.of(15, 0), p("Call the CFO tomorrow at 3").draft.time)
    }

    @Test fun greekRecipientIsNotLocation() {
        val r = p("Τηλεφώνησε στον Γιώργο την Τρίτη στις 2")
        assertNull(r.draft.location)
        assertEquals("Τηλεφώνησε στον Γιώργο", r.draft.title)
        assertEquals(LocalTime.of(14, 0), r.draft.time)
    }

    @Test fun inTwoHours() {
        val r = p("Check the deployment in 2 hours")
        assertEquals(LocalTime.of(23, 0), r.draft.time)
    }

    // ---- recurrence / reminder scheduling ----
    @Test fun nextReminderSkipsCompletedAndPast() {
        val e = Entry(
            title = "Walk", date = today, time = LocalTime.of(18, 0), reminderMinutesBefore = 0,
            recurrence = Recurrence.DAILY, completedDates = setOf(today.plusDays(1)),
        )
        val next = e.nextReminder(now)!!
        assertEquals(today.plusDays(2), next.first)
        assertEquals(LocalDateTime.of(today.plusDays(2), LocalTime.of(18, 0)), next.second)
    }

    @Test fun reminderCrossingMidnight() {
        val e = Entry(title = "Early flight", date = today.plusDays(1), time = LocalTime.of(0, 15), reminderMinutesBefore = 60)
        assertEquals(LocalDateTime.of(today, LocalTime.of(23, 15)), e.nextReminder(now)!!.second)
    }

    @Test fun oneOffPastHasNoReminder() {
        val e = Entry(title = "Old", date = today, time = LocalTime.of(9, 0), reminderMinutesBefore = 10)
        assertNull(e.nextReminder(now))
    }

    @Test fun weeklyOccurrences() {
        val e = Entry(title = "Gym", date = LocalDate.of(2026, 12, 7), time = LocalTime.of(7, 0),
            recurrence = Recurrence.WEEKLY, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))
        assertTrue(e.occursOn(LocalDate.of(2026, 12, 10)))
        assertTrue(!e.occursOn(LocalDate.of(2026, 12, 3))) // before start
        assertTrue(!e.occursOn(LocalDate.of(2026, 12, 8)))
    }

    @Test fun agendaCarriesOverUndoneTasks() {
        val old = Entry(title = "Old task", date = today.minusDays(2))
        val done = Entry(title = "Done task", date = today.minusDays(1), completedDates = setOf(today.minusDays(1)))
        val a = Schedule.agenda(listOf(old, done), today, today)
        assertEquals(listOf("Old task"), a.carriedOver.map { it.title })
    }

    @Test fun nextAppointmentFindsTomorrow() {
        val e = Entry(title = "Standup", date = today, time = LocalTime.of(9, 0), recurrence = Recurrence.DAILY)
        val (_, at) = Schedule.nextAppointment(listOf(e), now)!!
        assertEquals(LocalDateTime.of(today.plusDays(1), LocalTime.of(9, 0)), at)
    }
}
