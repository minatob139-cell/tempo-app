package com.tempo.planner.core

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * A long list cut down to a short window, with counts of what is hidden above and below it.
 * Used to keep busy days compact: "Show 3 earlier" / "Show 12 more".
 */
data class Fold<T>(val visible: List<T>, val hiddenBefore: Int, val hiddenAfter: Int) {
    val hidden: Int get() = hiddenBefore + hiddenAfter
    val isFolded: Boolean get() = hidden > 0
}

object Folding {
    /** Rows shown per day in a Week view card before folding. */
    const val WEEK_CARD = 3

    /** Rows shown in a Day view section or the Month view's day list before folding. */
    const val LIST = 4

    /**
     * Shows at most [limit] items of [items], starting near [focus], unless [expanded].
     * Never hides a single item: "Show 1 more" takes as much room as the item itself.
     */
    fun <T> fold(items: List<T>, limit: Int, expanded: Boolean, focus: Int = 0): Fold<T> {
        if (expanded || limit <= 0 || items.size <= limit + 1) return Fold(items, 0, 0)
        val start = focus.coerceIn(0, items.size - limit)
        return Fold(items.subList(start, start + limit), start, items.size - start - limit)
    }

    /**
     * Where a folded list for [day] should start, so the user sees what still matters.
     * Only today moves the window: it starts at the first appointment that has not finished
     * (started at most 5 minutes ago, like Next up) or the first open task. If everything is
     * over or done, the window shows the end of the day. Other days start at the top.
     */
    fun focusIndex(items: List<Entry>, day: LocalDate, now: LocalDateTime): Int {
        if (day != now.toLocalDate()) return 0
        val i = items.indexOfFirst { e ->
            !e.isDoneOn(day) && (e.time == null || !LocalDateTime.of(day, e.time).isBefore(now.minusMinutes(5)))
        }
        return if (i < 0) items.size else i
    }
}
