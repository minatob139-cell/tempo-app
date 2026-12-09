package com.tempo.planner.core

/**
 * Which layout a window gets.
 * - COVER: the small folded screen of a flip phone (or "Cover style" chosen in Settings).
 * - PHONE: a normal phone screen, in portrait or landscape. The Flip6 main screen is always PHONE.
 * - WIDE: a big screen that is wide AND tall enough for two panes: the inner screen of a
 *   book-style foldable (Galaxy Z Fold) or a tablet, in either orientation.
 */
enum class WindowKind { COVER, PHONE, WIDE }

object WideLayout {
    /** At least this wide (dp) for the wide layout: Android's "medium" width class starts here. */
    const val MIN_WIDTH_DP = 600

    /**
     * And at least this tall (dp). A phone turned sideways is wide but short (the Flip6 in
     * landscape is about 960 × 393 dp), so it keeps the phone layout it has always had.
     */
    const val MIN_HEIGHT_DP = 480

    /** Text-heavy screens (lists, the assistant, Day / Week / Month) are never wider than this. */
    const val READABLE_DP = 720

    /** Settings on a wide screen: the menu on the left is this wide, the open page fills the rest. */
    const val SETTINGS_MENU_DP = 340

    /** The Deck's tiles never spread wider than this, however big the tablet. */
    const val DECK_MAX_DP = 1200

    /** The Deck's dock (Add, Ask or tell, mic) stays this wide at most, centred. */
    const val DOCK_MAX_DP = 640

    /**
     * [mode] is Settings → Home screen → Layout: "auto", "compact" (always cover style) or "full".
     * The cover rule is the one the app has always used (under 560 dp tall and under 600 dp wide).
     */
    fun kind(widthDp: Int, heightDp: Int, mode: String = "auto"): WindowKind = when {
        mode == "compact" -> WindowKind.COVER
        mode != "full" && heightDp < 560 && widthDp < 600 -> WindowKind.COVER
        widthDp >= MIN_WIDTH_DP && heightDp >= MIN_HEIGHT_DP -> WindowKind.WIDE
        else -> WindowKind.PHONE
    }

    /**
     * The Deck on a wide screen, as two columns of rows (a row is one wide tile or up to two small ones).
     * Wide tiles (Next up, Today: the day itself) go on the left, the small glance tiles on the right,
     * each column in the order chosen in Settings. If only one kind is shown, the rows are shared
     * between the columns instead, each going to the shorter column so far.
     */
    fun deckColumns(tiles: List<DeckTile>): List<List<List<DeckTile>>> {
        val big = tiles.filter { it.wide }
        val small = tiles.filterNot { it.wide }
        if (big.isNotEmpty() && small.isNotEmpty()) return listOf(big.map { listOf(it) }, Deck.rows(small))
        return balance(Deck.rows(tiles), 2, ::rowWeight)
    }

    /** Rough height of a Deck row, for balancing columns: Today is the tallest, a pair of small tiles the shortest. */
    fun rowWeight(row: List<DeckTile>): Int = row.maxOf {
        when (it) {
            DeckTile.TODAY -> 5
            DeckTile.NEXT -> 3
            else -> 2
        }
    }

    /** Puts [items] into [n] columns in order, each item into the column that is shortest so far (left on a tie). */
    fun <T> balance(items: List<T>, n: Int, weight: (T) -> Int): List<List<T>> {
        val cols = List(n) { mutableListOf<T>() }
        val heights = IntArray(n)
        items.forEach { item ->
            val i = heights.indices.minByOrNull { heights[it] }!!
            cols[i] += item
            heights[i] += weight(item)
        }
        return cols
    }
}
