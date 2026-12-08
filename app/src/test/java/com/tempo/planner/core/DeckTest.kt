package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DeckTest {
    private val all = DeckTile.values().toList()

    // ---------- layout ----------
    @Test fun defaultShowsEveryTile() {
        assertEquals(all, DeckLayout.decode(null).visible)
        assertEquals(all, DeckLayout.decode("").visible)
    }

    @Test fun layoutRoundTrips() {
        val l = DeckLayout.DEFAULT.move(DeckTile.SHOPPING, -1).toggle(DeckTile.NOTES)
        assertEquals(l, DeckLayout.decode(l.encode()))
        assertTrue(DeckTile.NOTES !in l.visible)
    }

    @Test fun unknownNamesSkippedAndNewTilesAdded() {
        val l = DeckLayout.decode("WEATHER,-NEXT,FANCY,WEATHER")
        assertEquals(listOf(DeckTile.WEATHER, DeckTile.NEXT), l.order.take(2))
        assertEquals(all.size, l.order.size)
        assertEquals(setOf(DeckTile.NEXT), l.hidden)
    }

    @Test fun moveStopsAtTheEnds() {
        val l = DeckLayout.DEFAULT
        assertEquals(l, l.move(DeckTile.NEXT, -1))
        assertEquals(l, l.move(DeckTile.NOTES, 1))
        assertEquals(DeckTile.WEATHER, l.move(DeckTile.WEATHER, -1).order.first())
    }

    @Test fun toggleTwiceIsNoChange() {
        assertEquals(DeckLayout.DEFAULT, DeckLayout.DEFAULT.toggle(DeckTile.TIMER).toggle(DeckTile.TIMER))
    }

    // ---------- grid rows ----------
    @Test fun defaultRows() {
        val rows = Deck.rows(all)
        assertEquals(
            listOf(
                listOf(DeckTile.NEXT),
                listOf(DeckTile.WEATHER, DeckTile.TIMER),
                listOf(DeckTile.TODAY),
                listOf(DeckTile.BRIEF),
                listOf(DeckTile.SHOPPING, DeckTile.PROMISES),
                listOf(DeckTile.BIRTHDAY, DeckTile.NOTES),
            ),
            rows,
        )
    }

    @Test fun loneNarrowTileGetsItsOwnRow() {
        val rows = Deck.rows(listOf(DeckTile.WEATHER, DeckTile.TODAY, DeckTile.SHOPPING))
        assertEquals(listOf(listOf(DeckTile.WEATHER), listOf(DeckTile.TODAY), listOf(DeckTile.SHOPPING)), rows)
        assertEquals(emptyList<List<DeckTile>>(), Deck.rows(emptyList()))
    }

    @Test fun coverTakesFirstThreeThatFit() {
        assertEquals(listOf(DeckTile.NEXT, DeckTile.WEATHER, DeckTile.TIMER), Deck.coverTiles(DeckLayout.DEFAULT))
        val l = DeckLayout.DEFAULT.toggle(DeckTile.WEATHER)
        // WEATHER hidden, TODAY too big for a quarter of the cover: the Morning brief tile moves up instead.
        assertEquals(listOf(DeckTile.NEXT, DeckTile.TIMER, DeckTile.BRIEF), Deck.coverTiles(l))
    }

    @Test fun coverNeverHasAHole() {
        val none = DeckTile.values().fold(DeckLayout.DEFAULT) { l, t -> l.toggle(t) }
        assertEquals(3, Deck.coverTiles(none).size)
        assertEquals(3, Deck.coverTiles(none.toggle(DeckTile.BIRTHDAY)).toSet().size)
    }

    // ---------- timers ----------
    @Test fun countdownText() {
        assertEquals("6:12", Deck.countdown(372_000, 0))
        assertEquals("6:12", Deck.countdown(372_000, 500)) // rounds up
        assertEquals("1:02:05", Deck.countdown(3_725_000, 0))
        assertEquals("0:00", Deck.countdown(1_000, 5_000))
    }

    @Test fun activeTimersSoonestFirst() {
        val a = RunningTimer(10_000, "Pasta", 600)
        val b = RunningTimer(5_000, null, 300)
        val done = RunningTimer(1_000, "Eggs", 60)
        assertEquals(listOf(b, a), Deck.active(listOf(a, done, b), 2_000))
    }

    @Test fun timersRoundTrip() {
        val list = listOf(RunningTimer(123_456, "Pasta", 600), RunningTimer(99, null, 60))
        assertEquals(list, Deck.decodeTimers(Deck.encodeTimers(list)))
        assertEquals(emptyList<RunningTimer>(), Deck.decodeTimers("not json"))
        assertEquals(emptyList<RunningTimer>(), Deck.decodeTimers(null))
    }

    @Test fun clearingATimerKeepsTheOthers() {
        val a = RunningTimer(10_000, "Pasta", 600)
        val b = RunningTimer(5_000, null, 300)
        val done = RunningTimer(1_000, "Eggs", 60)
        assertEquals(listOf(a), Deck.without(listOf(a, done, b), b, 2_000))
        assertEquals(emptyList<RunningTimer>(), Deck.without(listOf(a), a, 2_000))
        // Clearing one that already finished changes nothing else.
        assertEquals(listOf(b, a), Deck.without(listOf(a, b), done, 2_000))
    }

    // ---------- next up: who to tell you're late ----------
    @Test fun personFromTitle() {
        assertEquals("Eleni", Deck.personOf("Lunch with Eleni"))
        assertEquals("Eleni", Deck.personOf("Lunch with Eleni at Kifisias 44"))
        assertEquals("Παπαδόπουλο", Deck.personOf("Συνάντηση με τον Παπαδόπουλο"))
        assertEquals("Μαρία", Deck.personOf("Καφές με τη Μαρία"))
        assertEquals("Nikos", Deck.personOf("Call Nikos"))
        assertEquals("Maria Papadopoulou", Deck.personOf("Coffee with Maria Papadopoulou"))
    }

    @Test fun noPersonInTitle() {
        assertNull(Deck.personOf("Gym"))
        assertNull(Deck.personOf("Ops review with the team"))
        assertNull(Deck.personOf("Γυμναστήριο"))
        assertNull(Deck.personOf("Meeting with the regional sales team about the new distribution contract"))
    }

    @Test fun lateText() {
        assertTrue(Deck.lateText(false).contains("late"))
        assertTrue(Deck.lateText(true).contains("Καθυστερώ"))
    }

    // ---------- weather tile ----------
    @Test fun weatherTileRainLater() {
        val d = DayForecast(LocalDate.of(2026, 12, 7), 61, 14.4, 8.0, 80, listOf(18, 19))
        assertEquals("14°" to "Rain from 18:00", Deck.weatherTile(d, 10))
        assertEquals("Rain now", Deck.weatherTile(d, 18).second)
    }

    @Test fun weatherTileDry() {
        val d = DayForecast(LocalDate.of(2026, 7, 7), 0, 31.6, 22.0)
        assertEquals("32°" to "Clear and sunny", Deck.weatherTile(d, 9))
        assertEquals("Λιακάδα", Deck.weatherTile(d, 9, greek = true).second)
    }

    @Test fun todayLineMatchesTheCount() {
        assertEquals("6 appointments · 4 tasks · last at 19:00", Deck.todayLine(6, 4, java.time.LocalTime.of(19, 0)))
        assertEquals("1 appointment · last at 09:30", Deck.todayLine(1, 0, java.time.LocalTime.of(9, 30)))
        assertEquals("1 task", Deck.todayLine(0, 1, java.time.LocalTime.of(19, 0)))
        assertEquals("2 tasks", Deck.todayLine(0, 2, null))
        assertEquals("", Deck.todayLine(0, 0, null))
    }

    @Test fun emptyBirthdayTileSkippedOnCover() {
        val l = DeckLayout.decode("NEXT,BIRTHDAY,WEATHER")
        assertEquals(listOf(DeckTile.NEXT, DeckTile.BIRTHDAY, DeckTile.WEATHER), Deck.coverTiles(l))
        assertEquals(listOf(DeckTile.NEXT, DeckTile.WEATHER, DeckTile.TIMER), Deck.coverTiles(l, empty = setOf(DeckTile.BIRTHDAY)))
    }

    @Test fun leftText() {
        assertEquals("Nothing planned", Deck.leftText(0, 0))
        assertEquals("All done", Deck.leftText(0, 4))
        assertEquals("3 open", Deck.leftText(3, 5))
    }
}
