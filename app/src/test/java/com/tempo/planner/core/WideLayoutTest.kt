package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Test

class WideLayoutTest {
    // ---------- which layout ----------
    @Test fun flip6KeepsItsLayoutsInEveryOrientationAndZoom() {
        // Main screen: default, zoomed out, zoomed in, and the same turned sideways.
        listOf(393 to 960, 412 to 1006, 360 to 880).forEach { (w, h) ->
            assertEquals("portrait $w×$h", WindowKind.PHONE, WideLayout.kind(w, h))
            assertEquals("landscape $h×$w", WindowKind.PHONE, WideLayout.kind(h, w))
        }
        // Cover screen.
        assertEquals(WindowKind.COVER, WideLayout.kind(360, 374))
        assertEquals(WindowKind.COVER, WideLayout.kind(374, 360))
    }

    @Test fun foldablesAndTabletsGetTheWideLayout() {
        assertEquals(WindowKind.WIDE, WideLayout.kind(710, 830))   // Galaxy Z Fold inner screen
        assertEquals(WindowKind.WIDE, WideLayout.kind(830, 710))   // ... turned sideways
        assertEquals(WindowKind.WIDE, WideLayout.kind(800, 1280))  // 10-11" tablet
        assertEquals(WindowKind.WIDE, WideLayout.kind(1280, 800))  // ... landscape
        assertEquals(WindowKind.PHONE, WideLayout.kind(412, 904))  // Fold cover screen: a normal phone
    }

    @Test fun layoutSettingStillWins() {
        assertEquals(WindowKind.COVER, WideLayout.kind(800, 1280, "compact"))
        assertEquals(WindowKind.PHONE, WideLayout.kind(360, 374, "full"))
        assertEquals(WindowKind.WIDE, WideLayout.kind(800, 1280, "full"))
    }

    @Test fun matchesTheOldCoverRule() {
        // The app's original rule: compact when under 560 dp tall and under 600 dp wide.
        for (w in 300..1300 step 20) for (h in 300..1300 step 20) {
            val old = h < 560 && w < 600
            assertEquals("$w×$h", old, WideLayout.kind(w, h) == WindowKind.COVER)
        }
    }

    // ---------- Deck columns ----------
    @Test fun dayOnTheLeftGlanceTilesOnTheRight() {
        val cols = WideLayout.deckColumns(DeckLayout.DEFAULT.visible)
        assertEquals(listOf(listOf(DeckTile.NEXT), listOf(DeckTile.TODAY)), cols[0])
        assertEquals(
            listOf(listOf(DeckTile.WEATHER, DeckTile.TIMER), listOf(DeckTile.SHOPPING, DeckTile.PROMISES), listOf(DeckTile.BIRTHDAY, DeckTile.NOTES)),
            cols[1],
        )
    }

    @Test fun chosenOrderIsKeptInsideEachColumn() {
        val tiles = listOf(DeckTile.TODAY, DeckTile.NOTES, DeckTile.NEXT, DeckTile.WEATHER)
        val cols = WideLayout.deckColumns(tiles)
        assertEquals(listOf(listOf(DeckTile.TODAY), listOf(DeckTile.NEXT)), cols[0])
        assertEquals(listOf(listOf(DeckTile.NOTES, DeckTile.WEATHER)), cols[1])
    }

    @Test fun onlySmallTilesAreShared() {
        val tiles = listOf(DeckTile.WEATHER, DeckTile.TIMER, DeckTile.SHOPPING, DeckTile.PROMISES, DeckTile.NOTES)
        val cols = WideLayout.deckColumns(tiles)
        assertEquals(listOf(listOf(DeckTile.WEATHER, DeckTile.TIMER), listOf(DeckTile.NOTES)), cols[0])
        assertEquals(listOf(listOf(DeckTile.SHOPPING, DeckTile.PROMISES)), cols[1])
    }

    @Test fun nothingShownGivesTwoEmptyColumns() {
        assertEquals(listOf(emptyList<List<DeckTile>>(), emptyList()), WideLayout.deckColumns(emptyList()))
    }

    @Test fun everyTileAppearsExactlyOnce() {
        val tiles = DeckTile.values().toList()
        (0 until (1 shl tiles.size)).forEach { mask ->
            val shown = tiles.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
            assertEquals(shown.sorted(), WideLayout.deckColumns(shown).flatten().flatten().sorted())
        }
    }
}
