package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** "Just this one, this and the following, or all of them?" for repeats. */
class SeriesTest {
    private val mon = LocalDate.of(2026, 12, 7)
    private val gym = Entry(
        id = "gym", title = "Gym", date = mon, time = LocalTime.of(7, 0), recurrence = Recurrence.WEEKLY,
        weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
        skippedDates = setOf(mon.plusDays(2), mon.plusDays(14)), completedDates = setOf(mon, mon.plusDays(16)),
    )
    private var n = 0
    private val ids = { "new-${++n}" }

    @Test fun deleteThisOneSkipsOnlyThatDay() {
        val r = Series.delete(gym, mon.plusDays(7), SeriesScope.THIS)
        val e = r.change.upserts.single()
        assertFalse(e.occursOn(mon.plusDays(7)))
        assertTrue(e.occursOn(mon.plusDays(9)))
        assertTrue(e.occursOn(mon.plusDays(21)))
        assertEquals(listOf(gym), r.undo.upserts)
    }

    @Test fun deleteFollowingEndsTheSeriesTheDayBefore() {
        val r = Series.delete(gym, mon.plusDays(7), SeriesScope.FOLLOWING)
        val e = r.change.upserts.single()
        assertEquals(mon.plusDays(6), e.until)
        assertTrue(e.occursOn(mon))
        assertFalse(e.occursOn(mon.plusDays(7)))
        assertFalse(e.occursOn(mon.plusDays(9)))
        assertFalse(e.occursOn(LocalDate.of(2030, 1, 7)))
        // Later skipped / done days go with them; earlier ones stay.
        assertEquals(setOf(mon.plusDays(2)), e.skippedDates)
        assertEquals(setOf(mon), e.completedDates)
        assertNull(e.nextOccurrence(mon.plusDays(7)))
        assertNull(e.nextReminder(mon.plusDays(7).atStartOfDay()))
        assertEquals(listOf(gym), r.undo.upserts)
    }

    @Test fun followingFromTheFirstOneIsAll() {
        assertTrue(Series.isFirst(gym, mon))
        assertFalse(SeriesAsk(SeriesAction.DELETE, gym, mon).offerFollowing)
        assertTrue(SeriesAsk(SeriesAction.DELETE, gym, mon.plusDays(7)).offerFollowing)
        assertEquals(listOf("gym"), Series.delete(gym, mon, SeriesScope.FOLLOWING).change.deletes)
        // The first one was skipped: the next one is now the first.
        val g = gym.copy(skippedDates = setOf(mon))
        assertTrue(Series.isFirst(g, mon.plusDays(2)))
    }

    @Test fun deleteAllRemovesItWithUndo() {
        val r = Series.delete(gym, mon.plusDays(7), SeriesScope.ALL)
        assertEquals(listOf("gym"), r.change.deletes)
        assertEquals(listOf(gym), r.undo.upserts)
        assertNull(r.updated)
    }

    @Test fun changeThisOneMakesAOneOff() {
        val occ = mon.plusDays(16) // a Wednesday that was done
        val r = Series.change(gym, occ, SeriesScope.THIS, gym.copy(date = occ, time = LocalTime.of(18, 0)), ids)
        val series = r.change.upserts.first { it.id == "gym" }
        val single = r.change.upserts.first { it.id == "new-1" }
        assertTrue(occ in series.skippedDates)
        assertEquals(Recurrence.NONE, single.recurrence)
        assertEquals(LocalTime.of(18, 0), single.time)
        assertEquals(setOf(occ), single.completedDates)
        assertEquals(Change(upserts = listOf(gym), deletes = listOf("new-1")), r.undo)
    }

    @Test fun changeFollowingSplitsTheSeries() {
        val occ = mon.plusDays(7)
        // Moved a day later and to the evening, from that Monday on.
        val r = Series.change(gym, occ, SeriesScope.FOLLOWING, gym.copy(date = occ.plusDays(1), time = LocalTime.of(19, 0)), ids)
        val old = r.change.upserts.first { it.id == "gym" }
        val next = r.change.upserts.first { it.id == "new-1" }
        assertEquals(occ.minusDays(1), old.until)
        assertEquals(occ.plusDays(1), next.date)
        assertEquals(setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY), next.weekDays)
        assertEquals(LocalTime.of(19, 0), next.time)
        assertEquals(setOf(mon.plusDays(15)), next.skippedDates) // the skipped Monday moved with it
        assertEquals(setOf(mon.plusDays(17)), next.completedDates)
        assertTrue(next.occursOn(occ.plusDays(3)))
        assertFalse(next.occursOn(occ.plusDays(2)))
        assertEquals(Change(upserts = listOf(gym), deletes = listOf("new-1")), r.undo)
    }

    @Test fun changeAllKeepsTheIdAndShiftsEveryOccurrence() {
        val occ = mon.plusDays(9) // a Wednesday
        val time = Series.change(gym, occ, SeriesScope.ALL, gym.copy(date = occ, time = LocalTime.of(6, 30)), ids)
        val t = time.change.upserts.single()
        assertEquals("gym", t.id)
        assertEquals(mon, t.date)
        assertEquals(gym.weekDays, t.weekDays)
        assertEquals(LocalTime.of(6, 30), t.time)
        assertEquals(gym.skippedDates, t.skippedDates)

        val day = Series.change(gym, occ, SeriesScope.ALL, gym.copy(date = occ.plusDays(1)), ids).change.upserts.single()
        assertEquals(mon.plusDays(1), day.date)
        assertEquals(setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY), day.weekDays)
        assertEquals(listOf(gym), Series.change(gym, occ, SeriesScope.ALL, gym, ids).undo.upserts)
    }

    @Test fun changeFollowingKeepsAnEarlierEnd() {
        val ending = gym.copy(until = mon.plusDays(30))
        val r = Series.change(ending, mon.plusDays(7), SeriesScope.FOLLOWING, ending.copy(date = mon.plusDays(7), time = LocalTime.of(8, 0)), ids)
        assertEquals(mon.plusDays(30), r.change.upserts.first { it.id == "new-1" }.until)
    }

    @Test fun spokenAnswers() {
        val cases = mapOf(
            "Just this one" to SeriesScope.THIS, "only this one" to SeriesScope.THIS, "this one" to SeriesScope.THIS,
            "just today" to SeriesScope.THIS, "only once" to SeriesScope.THIS,
            "Μόνο αυτό" to SeriesScope.THIS, "μόνο αυτή τη φορά" to SeriesScope.THIS, "αυτό" to SeriesScope.THIS, "μόνο το σημερινό" to SeriesScope.THIS,
            "All" to SeriesScope.ALL, "all of them" to SeriesScope.ALL, "every one" to SeriesScope.ALL, "the whole series" to SeriesScope.ALL,
            "Όλα" to SeriesScope.ALL, "όλες" to SeriesScope.ALL, "για πάντα" to SeriesScope.ALL, "όλη τη σειρά" to SeriesScope.ALL,
            "this and the following" to SeriesScope.FOLLOWING, "this and following ones" to SeriesScope.FOLLOWING,
            "from now on" to SeriesScope.FOLLOWING, "all the following" to SeriesScope.FOLLOWING, "and the next ones" to SeriesScope.FOLLOWING,
            "αυτό και τα επόμενα" to SeriesScope.FOLLOWING, "από εδώ και πέρα" to SeriesScope.FOLLOWING, "στο εξής" to SeriesScope.FOLLOWING,
        )
        cases.forEach { (said, scope) -> assertEquals(said, scope, Series.answer(said)) }
        listOf("no", "όχι", "what time is it", "").forEach { assertNull(it, Series.answer(it)) }
    }

    @Test fun scopeSaidInTheCommand() {
        assertEquals(SeriesScope.THIS to "Cancel the gym", Series.inCommand("Cancel the gym, just this once"))
        assertEquals(SeriesScope.FOLLOWING to "Cancel the gym on Wednesday", Series.inCommand("Cancel the gym on Wednesday from now on"))
        assertEquals(SeriesScope.ALL to "Ακύρωσε το γυμναστήριο", Series.inCommand("Ακύρωσε το γυμναστήριο για πάντα"))
        assertEquals(SeriesScope.THIS to "Ακύρωσε το γυμναστήριο αύριο", Series.inCommand("Ακύρωσε το γυμναστήριο αύριο, μόνο αυτή τη φορά"))
        assertNull(Series.inCommand("Cancel the gym tomorrow"))
        // A plain «όλα» in a command is not taken as "the whole series".
        assertNull(Series.inCommand("Ακύρωσε όλα τα ραντεβού αύριο"))
    }

    @Test fun questions() {
        val ask = SeriesAsk(SeriesAction.DELETE, gym, mon.plusDays(7))
        assertEquals("Gym repeats. Cancel just this one, this and the following ones, or all of them?", Series.question(ask, false))
        assertEquals("«Gym»: επαναλαμβάνεται. Να ακυρώσω μόνο αυτό, αυτό και τα επόμενα, ή όλα;", Series.question(ask, true))
        assertEquals(listOf("Just this one", "This and following", "All of them"), Series.options(ask, false).map { it.second })
        assertEquals(listOf("Μόνο αυτό", "Όλα"), Series.options(ask.copy(date = mon), true).map { it.second })
        assertEquals("Gym repeats. Move just this one or all of them?", Series.question(ask.copy(action = SeriesAction.MOVE, date = mon), false))
    }
}
