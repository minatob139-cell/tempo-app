package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** AM/PM, noon/midnight, "tonight", Greek day parts, and the "just after midnight" cases. */
class TimeOfDayTest {
    /** Friday 4 December 2026, 21:00. */
    private val eve = LocalDateTime.of(2026, 12, 4, 21, 0)
    /** Saturday 5 December 2026, 00:52 (when the Cardshow bug was reported). */
    private val lateNight = LocalDateTime.of(2026, 12, 5, 0, 52)
    /** Friday 4 December 2026, 10:00. */
    private val morning = LocalDateTime.of(2026, 12, 4, 10, 0)

    private val fri = LocalDate.of(2026, 12, 4)
    private val sat = LocalDate.of(2026, 12, 5)
    private val sun = LocalDate.of(2026, 12, 6)
    private val mon = LocalDate.of(2026, 12, 7)

    /** Same path as a spoken new entry. */
    private fun say(s: String, now: LocalDateTime = eve) = VoiceParser.parse(s, now, askIfUnsure = true)
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    private fun timeOf(s: String, now: LocalDateTime = eve): LocalTime? = say(s, now).draft.time

    // ---------------- English a.m. / p.m. in all the ways recognisers write it ----------------
    @Test fun pmSpellings() {
        for (s in listOf(
            "Call Maria tomorrow at 3 pm", "Call Maria tomorrow at 3pm", "Call Maria tomorrow at 3 p.m.",
            "Call Maria tomorrow at 3 P.M.", "Call Maria tomorrow at 3 PM", "Call Maria tomorrow at 3 P M",
            "Call Maria tomorrow at 3 p. m.", "Call Maria tomorrow at 3:00 p.m.", "Call Maria tomorrow at 3:00PM",
            "Call Maria tomorrow at three pm", "Call Maria tomorrow 3 pm", "Call Maria tomorrow at 3 p.m.",
            "Call Maria tomorrow at 3:00 PM", "Call Maria tomorrow at 300 pm",
        )) {
            val r = say(s)
            assertEquals(s, t(15), r.draft.time)
            assertEquals(s, sat, r.draft.date)
            assertEquals(s, "Call Maria", r.draft.title)
            assertTrue(s, r.clarifications.isEmpty())
        }
    }

    @Test fun amSpellings() {
        for (s in listOf("Gym tomorrow at 7 am", "Gym tomorrow at 7am", "Gym tomorrow at 7 a.m.", "Gym tomorrow at 7 A M", "Gym tomorrow at 7:00 a.m.")) {
            val r = say(s)
            assertEquals(s, t(7), r.draft.time)
            assertEquals(s, "Gym", r.draft.title)
            assertTrue(s, r.clarifications.isEmpty())
        }
    }

    @Test fun minutesWithAmPm() {
        assertEquals(t(15, 30), timeOf("Call tomorrow at 3:30 pm"))
        assertEquals(t(15, 30), timeOf("Call tomorrow at 3.30 p.m."))
        assertEquals(t(15, 30), timeOf("Call tomorrow at 330 pm"))
        assertEquals(t(15, 30), timeOf("Call tomorrow at three thirty pm"))
        assertEquals(t(9, 45), timeOf("Call tomorrow at 9:45 am"))
    }

    @Test fun twelveAmPm() {
        assertEquals(t(12), timeOf("Lunch tomorrow at 12 pm"))
        assertEquals(t(12, 30), timeOf("Lunch tomorrow at 12:30 pm"))
        assertEquals(t(0), timeOf("Server check tomorrow at 12 am"))
        assertEquals(t(0, 30), timeOf("Server check tomorrow at 12:30 am"))
        assertEquals(t(0, 30), timeOf("Server check tomorrow at 1230 am"))
    }

    @Test fun bareTwelveIsMidday() {
        val r = say("Cardshow tomorrow at 12:30")
        assertEquals(t(12, 30), r.draft.time)
        assertEquals(sat, r.draft.date)
        assertTrue(r.clarifications.isEmpty())
        assertEquals(t(12), timeOf("Lunch tomorrow at 12"))
    }

    @Test fun noonAndMidnight() {
        assertEquals(t(12), timeOf("Lunch tomorrow at noon"))
        assertEquals(t(12), timeOf("Lunch tomorrow at 12 noon"))
        assertEquals("Lunch", say("Lunch tomorrow at 12 noon").draft.title)
        assertEquals(t(0), timeOf("Deploy tomorrow at midnight"))
        assertEquals("Deploy", say("Deploy tomorrow at 12 midnight").draft.title)
    }

    // ---------------- day-part words ----------------
    @Test fun oClockInTheAfternoon() {
        assertEquals(t(15), timeOf("Dentist tomorrow at 3 o'clock in the afternoon"))
        assertEquals(t(15), timeOf("Dentist tomorrow 3 in the afternoon"))
        assertEquals("Dentist", say("Dentist tomorrow 3 in the afternoon").draft.title)
        assertEquals(t(19, 30), timeOf("Dinner tomorrow at half past 7 in the evening"))
        assertEquals(t(19, 30), timeOf("Dinner tomorrow seven thirty in the evening"))
        assertEquals(t(8), timeOf("Run tomorrow at 8 in the morning"))
        assertEquals(t(10, 45), timeOf("Call tomorrow at quarter to 11 in the morning"))
    }

    @Test fun amPmBeatsTitleWords() {
        // "morning" in the title must not turn 7 pm into 7 am
        assertEquals(t(19), timeOf("Morning pages review tomorrow at 7 pm"))
    }

    @Test fun tonightTwelveIsAfterMidnight() {
        val r = say("Check the launch tonight at 12:30")
        assertEquals(t(0, 30), r.draft.time)
        assertEquals(sat, r.draft.date)
        assertTrue(r.clarifications.isEmpty())
    }

    @Test fun tonightNormalHours() {
        val r = say("Call Nikos tonight at 10")
        assertEquals(t(22), r.draft.time)
        assertEquals(fri, r.draft.date)
        val r2 = say("Call Nikos tonight at 11:30")
        assertEquals(t(23, 30), r2.draft.time)
    }

    @Test fun fridayNightAtOne() {
        val r = VoiceParser.parse("Taxi home Saturday night at 1", morning, askIfUnsure = true)
        assertEquals(t(1), r.draft.time)
        assertEquals(sun, r.draft.date) // the small hours after Saturday night
        assertEquals("Taxi home", r.draft.title)
    }

    @Test fun tomorrowNight() {
        assertEquals(t(23), timeOf("Pack tomorrow night at 11"))
        assertEquals("Pack", say("Pack tomorrow night at 11").draft.title)
        assertEquals("Game night", say("Game night tomorrow at 8 pm").draft.title)
    }

    @Test fun morningTwelveAsks() {
        val r = say("Call the US office tomorrow at 12:30 in the morning")
        val c = r.clarifications.single()
        assertEquals(Clarification.Kind.TIME, c.kind)
        assertEquals(listOf(t(0, 30), t(12, 30)), c.options.map { it.time })
        assertEquals(c.options[0], Assistant.resolve("after midnight", c, eve))
        assertEquals(c.options[1], Assistant.resolve("midday", c, eve))
        assertEquals(c.options[1], Assistant.resolve("το μεσημέρι", c, eve))
    }

    @Test fun ambiguousFiveToSevenStillAsks() {
        for (h in 5..7) {
            val r = say("Meeting tomorrow at $h")
            assertEquals(Clarification.Kind.TIME, r.clarifications.single().kind)
            assertEquals(listOf(t(h), t(h + 12)), r.clarifications.single().options.map { it.time })
        }
        assertEquals(t(15), timeOf("Meeting tomorrow at 3"))
        assertEquals(t(9), timeOf("Meeting tomorrow at 9"))
    }

    // ---------------- Greek ----------------
    @Test fun greekAfternoonAndEvening() {
        assertEquals(t(15), timeOf("Ραντεβού αύριο στις 3 το απόγευμα"))
        assertEquals(t(15), timeOf("Ραντεβού αύριο στις τρεις το απόγευμα"))
        assertEquals(t(21), timeOf("Ραντεβού αύριο στις 9 το βράδυ"))
        assertEquals(t(9), timeOf("Ραντεβού αύριο στις 9 το πρωί"))
        assertEquals(t(13), timeOf("Φαγητό αύριο στη 1 το μεσημέρι"))
        assertEquals(t(12), timeOf("Φαγητό αύριο στις 12 το μεσημέρι"))
        assertEquals(t(19, 30), timeOf("Δείπνο αύριο στις 7 και μισή το βράδυ"))
    }

    @Test fun greekWithoutStis() {
        val r = say("Ραντεβού αύριο 3 το απόγευμα")
        assertEquals(t(15), r.draft.time)
        assertEquals("Ραντεβού", r.draft.title)
        assertEquals(t(15), timeOf("Ραντεβού αύριο τρεις μ.μ."))
        assertEquals(t(10, 30), timeOf("Ραντεβού αύριο 10 και μισή το πρωί"))
    }

    @Test fun greekWrittenAmPm() {
        for (s in listOf("Ραντεβού αύριο στις 3 μ.μ.", "Ραντεβού αύριο στις 3 μμ", "Ραντεβού αύριο 3:00 μ.μ.", "Ραντεβού αύριο στις 3 Μ.Μ.")) {
            val r = say(s)
            assertEquals(s, t(15), r.draft.time)
            assertEquals(s, "Ραντεβού", r.draft.title)
        }
        assertEquals(t(9), timeOf("Ραντεβού αύριο στις 9 π.μ."))
        assertEquals(t(12, 30), timeOf("Ραντεβού αύριο στις 12:30 μ.μ."))
        assertEquals(t(0, 30), timeOf("Ραντεβού αύριο στις 12:30 π.μ."))
    }

    @Test fun greekTwelveAtNightIsMidnight() {
        val r = say("Έλεγχος απόψε στις 12")
        assertEquals(t(0), r.draft.time)
        assertEquals(sat, r.draft.date)
    }

    @Test fun greekTwentyFourHour() {
        assertEquals(t(15, 30), timeOf("Ραντεβού αύριο στις 15:30"))
        assertEquals(t(0, 30), timeOf("Ραντεβού αύριο στις 00:30"))
    }

    // ---------------- the reported bug: "Cardshow Περιστέρι tomorrow at 12:30" at 00:52 ----------------
    @Test fun cardshowJustAfterMidnightAsksWhichDay() {
        for (s in listOf("Cardshow Περιστέρι tomorrow at 12:30", "Cardshow Περιστέρι αύριο στις 12:30", "Cardshow Περιστέρι αύριο στις δώδεκα και μισή")) {
            val r = say(s, lateNight)
            assertEquals(s, "Cardshow Περιστέρι", r.draft.title)
            assertEquals(s, t(12, 30), r.draft.time) // midday, never 00:30
            val c = r.clarifications.single()
            assertEquals(s, Clarification.Kind.DATE, c.kind)
            assertEquals(s, listOf(sat, sun), c.options.map { it.date })
            assertTrue(s, !r.isComplete) // so auto-save waits for the answer
        }
    }

    @Test fun lateNightAnswers() {
        val c = say("Cardshow tomorrow at 12:30", lateNight).clarifications.single()
        assertEquals(sat, Assistant.resolve("today", c, lateNight)?.date)
        assertEquals(sat, Assistant.resolve("Saturday", c, lateNight)?.date)
        assertEquals(sun, Assistant.resolve("tomorrow", c, lateNight)?.date)
        assertEquals(sun, Assistant.resolve("Sunday", c, lateNight)?.date)
        assertEquals(sun, Assistant.resolve("Κυριακή", c, lateNight)?.date)
        assertEquals(sat, Assistant.resolve("σήμερα", c, lateNight)?.date)
    }

    @Test fun lateNightGreekQuestion() {
        val r = say("Cardshow αύριο στις 12:30", lateNight)
        assertTrue(ReadBack.question(r.clarifications.single(), true).startsWith("Είναι μετά τα μεσάνυχτα"))
    }

    @Test fun lateNightTomorrowAlreadyPassedTimeIsTomorrow() {
        // 00:30 today is gone, so "tomorrow at 12:30 am" can only be Sunday
        val r = say("Backup tomorrow at 12:30 am", lateNight)
        assertEquals(sun, r.draft.date)
        assertEquals(t(0, 30), r.draft.time)
        assertTrue(r.clarifications.isEmpty())
    }

    @Test fun afterFiveTomorrowMeansTomorrow() {
        val r = say("Cardshow tomorrow at 12:30", LocalDateTime.of(2026, 12, 5, 6, 0))
        assertEquals(sun, r.draft.date)
        assertTrue(r.clarifications.isEmpty())
    }

    @Test fun editsAndAnswersReadTomorrowLiterally() {
        // without askIfUnsure (moves, answers, queries) nothing changes
        val r = VoiceParser.parse("x tomorrow", lateNight)
        assertEquals(sun, r.draft.date)
        assertTrue(r.clarifications.isEmpty())
    }

    // ---------------- never save into the past silently ----------------
    @Test fun pastTimeTodayAsks() {
        val r = say("Call the bank today at 9", LocalDateTime.of(2026, 12, 4, 13, 0))
        val c = r.clarifications.single()
        assertEquals(Clarification.Kind.DATE, c.kind)
        assertEquals(
            listOf(LocalDateTime.of(fri, t(21)), LocalDateTime.of(sat, t(9)), LocalDateTime.of(fri, t(9))),
            c.options.map { LocalDateTime.of(it.date, it.time) },
        )
        val now = LocalDateTime.of(2026, 12, 4, 13, 0)
        assertEquals(c.options[0], Assistant.resolve("in the evening", c, now))
        assertEquals(c.options[1], Assistant.resolve("tomorrow", c, now))
        assertEquals(c.options[2], Assistant.resolve("keep it", c, now))
        val d = VoiceParser.apply(r, r.draft, c.options[0], now)
        assertEquals(fri, d.date); assertEquals(t(21), d.time)
    }

    @Test fun pastExplicitAmAsksWithoutPmOption() {
        val r = say("Cardshow today at 12:30 am", lateNight)
        val c = r.clarifications.single()
        assertEquals(listOf(sun, sat), c.options.map { it.date })
        assertTrue(c.options.all { it.time == t(0, 30) })
    }

    @Test fun impliedDateStillRollsForward() {
        val r = say("Water the plants at 8 am")
        assertEquals(sat, r.draft.date)
        assertTrue(r.clarifications.isEmpty())
        assertTrue(r.dateImplicit)
    }

    @Test fun recurringNotAskedAboutPast() {
        val r = say("Walk the dog every day at 6 pm")
        assertTrue(r.clarifications.isEmpty())
        assertNull(r.clarifications.firstOrNull())
    }
}
