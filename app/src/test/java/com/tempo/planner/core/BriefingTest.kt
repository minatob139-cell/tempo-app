package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class BriefingTest {
    private val at = LocalTime.of(7, 30)
    private fun on(h: Int, m: Int = 0, day: Int = 7) = LocalDateTime.of(2026, 12, day, h, m)

    // ---------- tile state ----------
    @Test fun beforeTheTimeItIsUpcoming() =
        assertEquals(BriefState.UPCOMING, Briefing.state(true, at, on(6, 59), null))

    @Test fun skippedBriefShowsAsMissed() {
        assertEquals(BriefState.MISSED, Briefing.state(true, at, on(7, 30), null))
        assertEquals(BriefState.MISSED, Briefing.state(true, at, on(21, 0), null))
    }

    @Test fun heardTodayShowsAsHeard() =
        assertEquals(BriefState.HEARD, Briefing.state(true, at, on(10, 0), on(8, 12)))

    @Test fun yesterdaysListenDoesNotCount() =
        assertEquals(BriefState.MISSED, Briefing.state(true, at, on(9, 0), on(8, 0, day = 6)))

    @Test fun earlyListenCountsForToday() =
        assertEquals(BriefState.HEARD, Briefing.state(true, at, on(7, 0), on(6, 45)))

    @Test fun clockMovedBackIsNotHeard() =
        // A listen "in the future" (time changed on the phone) must not hide a missed brief.
        assertEquals(BriefState.MISSED, Briefing.state(true, at, on(9, 0), on(11, 0)))

    @Test fun switchedOffStillOffersIt() {
        assertEquals(BriefState.OFF, Briefing.state(false, at, on(9, 0), null))
        assertEquals(BriefState.HEARD, Briefing.state(false, at, on(9, 0), on(8, 0)))
    }

    @Test fun laterIsHalfAnHourOnTheMinute() =
        assertEquals(on(8, 5), Briefing.laterAt(on(7, 35).withSecond(42)))

    // ---------- voice ----------
    @Test fun asksForTheBrief() {
        listOf(
            "Brief me", "brief me again", "Morning brief", "Play my morning briefing", "Replay the brief",
            "Read me today's briefing", "What was in my morning brief?", "Daily briefing please", "Hey Vektor, brief me",
            "Ενημέρωση", "Ενημέρωσέ με", "Πρωινή ενημέρωση", "Παίξε την ενημέρωση", "Πες μου ξανά την ενημέρωση", "ενημέρωση ξανά",
        ).forEach { assertTrue(it, Briefing.isBriefRequest(it)) }
    }

    @Test fun appointmentsAndMessagesAreNotTheBrief() {
        listOf(
            "Briefing with the board at 10am", "Brief the team tomorrow at 9", "Ενημέρωση πελάτη την Παρασκευή στις 10",
            "Στείλε ενημέρωση στον Νίκο", "What's the news?", "What's my game plan?", "Remind me to read the brief at 5pm",
        ).forEach { assertFalse(it, Briefing.isBriefRequest(it)) }
    }

    // ---------- Deck ----------
    @Test fun briefTileJoinsAfterTodayForSavedLayouts() {
        val saved = "NEXT,WEATHER,TIMER,-TODAY,SHOPPING,PROMISES,BIRTHDAY,NOTES"
        val l = DeckLayout.decode(saved)
        assertEquals(DeckTile.BRIEF, l.order[l.order.indexOf(DeckTile.TODAY) + 1])
        assertTrue(DeckTile.BRIEF in l.visible)
        // Today itself missing from an old layout: both are added, Brief still right after Today.
        val short = DeckLayout.decode("NEXT,WEATHER").order
        assertEquals(DeckTile.BRIEF, short[short.indexOf(DeckTile.TODAY) + 1])
    }

    @Test fun coverStaysTheSame() =
        assertEquals(listOf(DeckTile.NEXT, DeckTile.WEATHER, DeckTile.TIMER), Deck.coverTiles(DeckLayout.DEFAULT))
}
