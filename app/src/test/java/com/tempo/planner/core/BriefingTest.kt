package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class BriefingTest {
    private fun on(h: Int, m: Int = 0, day: Int = 7) = LocalDateTime.of(2026, 12, day, h, m)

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
    @Test fun removedBriefTileIsDroppedFromSavedLayouts() {
        // 0.7 saved the Morning brief tile; it is now voice-only, so old layouts simply lose it.
        val l = DeckLayout.decode("NEXT,WEATHER,TIMER,TODAY,BRIEF,SHOPPING,-PROMISES,BIRTHDAY,NOTES")
        assertEquals(DeckTile.values().toList(), l.order)
        assertEquals(setOf(DeckTile.PROMISES), l.hidden)
        assertFalse(l.encode().contains("BRIEF"))
    }

    @Test fun coverStaysTheSame() =
        assertEquals(listOf(DeckTile.NEXT, DeckTile.WEATHER, DeckTile.TIMER), Deck.coverTiles(DeckLayout.DEFAULT))
}
