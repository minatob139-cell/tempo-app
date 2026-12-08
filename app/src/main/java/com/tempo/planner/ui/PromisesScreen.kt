package com.tempo.planner.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
            IconButton(onClick = { vm.screen = Screen.HOME }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, tr("Back", "Πίσω")) }
            Text(tr("Promises", "Υποσχέσεις"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            NewPromiseButton(compact) { vm.newPromise() }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader(tr("Open", "Ανοιχτές"), open.size)
            if (open.isEmpty()) EmptyHint(tr("No open promises. Tap New promise, or say “I promised Maria the numbers by Thursday”.", "Καμία ανοιχτή υπόσχεση. Πατήστε Νέα υπόσχεση ή πείτε «υποσχέθηκα στη Μαρία τα νούμερα μέχρι την Πέμπτη»."))
            open.forEach { e -> PromiseRow(vm, e, today, compact) }
            if (kept.isNotEmpty()) {
                SectionHeader(tr("Kept", "Τηρήθηκαν"))
                kept.forEach { e -> PromiseRow(vm, e, today, compact) }
            }
            if (!compact) EmptyHint(tr("You get a reminder the day before each deadline, and on the day.", "Λαμβάνετε υπενθύμιση την προηγούμενη μέρα κάθε προθεσμίας και την ίδια μέρα."), Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Orange "+ New promise" pill in the header: opens the promise form (what, to whom, by when). */
@Composable
private fun NewPromiseButton(compact: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Tempo.Orange, contentColor = Tempo.OnAccent),
        contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
        modifier = Modifier.padding(end = 12.dp).height(44.dp),
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (compact) tr("New", "Νέα") else tr("New promise", "Νέα υπόσχεση"), fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun PromiseRow(vm: MainViewModel, e: Entry, today: LocalDate, compact: Boolean) {
    val d = e.date
    val due = when {
        e.isDoneOn(d) -> tr("Kept", "Τηρήθηκε")
        d.isBefore(today) -> tr("Overdue since ", "Εκπρόθεσμη από ") + dayLabel(d, today)
        else -> tr("Due ", "Προθεσμία: ") + dayLabel(d, today)
    }
    SwipeActions(onDone = if (e.isDoneOn(d)) null else ({ vm.setDone(e, d, true) }), onDelete = { vm.swipeDelete(e, d) }) {
        TaskRow(e, d, compact, onToggle = { vm.setDone(e, d, it) }, onClick = { vm.edit(e, d) }, subtitle = due)
    }
}
