package com.tempo.planner.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.Entry
import com.tempo.planner.core.GamePlanner
import java.time.LocalDate

/** Promises you made ("I promised Maria the numbers by Thursday"): open ones first, then recently kept. */
@Composable
fun PromisesScreen(vm: MainViewModel, entries: List<Entry>, compact: Boolean) {
    val today = vm.now.toLocalDate()
    val open = GamePlanner.openPromises(entries)
    val kept = entries.filter { it.promise && it.isDoneOn(it.date) && !it.date.isBefore(today.minusDays(14)) }
        .sortedByDescending { it.date }.take(10)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { vm.screen = Screen.HOME }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text("Promises", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader("Open", open.size)
            if (open.isEmpty()) EmptyHint("No open promises. Try “I promised Maria the numbers by Thursday”.")
            open.forEach { e -> PromiseRow(vm, e, today, compact) }
            if (kept.isNotEmpty()) {
                SectionHeader("Kept")
                kept.forEach { e -> PromiseRow(vm, e, today, compact) }
            }
            if (!compact) EmptyHint("You get a reminder the day before each deadline, and on the day.", Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PromiseRow(vm: MainViewModel, e: Entry, today: LocalDate, compact: Boolean) {
    val d = e.date
    val due = when {
        e.isDoneOn(d) -> "Kept"
        d.isBefore(today) -> "Overdue since ${dayLabel(d, today)}"
        else -> "Due ${dayLabel(d, today)}"
    }
    SwipeActions(onDone = if (e.isDoneOn(d)) null else ({ vm.setDone(e, d, true) }), onDelete = { vm.swipeDelete(e, d) }) {
        TaskRow(e, d, compact, onToggle = { vm.setDone(e, d, it) }, onClick = { vm.edit(e, d) }, subtitle = due)
    }
}
