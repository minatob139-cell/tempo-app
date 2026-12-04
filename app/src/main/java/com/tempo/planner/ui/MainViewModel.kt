package com.tempo.planner.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.tempo.planner.core.ClarOption
import com.tempo.planner.core.Draft
import com.tempo.planner.core.Entry
import com.tempo.planner.core.ParseResult
import com.tempo.planner.core.VoiceParser
import com.tempo.planner.data.Prefs
import com.tempo.planner.data.Repo
import com.tempo.planner.reminders.Reminders
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

enum class Screen { HOME, TODAY_LIST, SETTINGS }

/** The entry being confirmed (after voice / quick add) or edited. */
data class FormState(
    val draft: Draft,
    val parse: ParseResult? = null,
    val existing: Entry? = null,
    /** clarification index -> chosen option label */
    val answered: Map<Int, String> = emptyMap(),
) {
    val pendingQuestions: Int get() = (parse?.clarifications?.size ?: 0) - answered.size
    val canSave: Boolean get() = pendingQuestions <= 0 && draft.title.isNotBlank()
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    val entries = Repo.entries

    var screen by mutableStateOf(Screen.HOME)
    var selectedDate by mutableStateOf(LocalDate.now())
    var now by mutableStateOf(LocalDateTime.now())
    var form by mutableStateOf<FormState?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    var language by mutableStateOf(prefs.language)
        private set
    var layoutMode by mutableStateOf(prefs.layoutMode)
        private set
    var defaultReminder by mutableIntStateOf(prefs.defaultReminder)
        private set

    fun changeLanguage(l: String) { language = l; prefs.language = l }
    fun changeLayout(m: String) { layoutMode = m; prefs.layoutMode = m }
    fun changeDefaultReminder(m: Int) { defaultReminder = m; prefs.defaultReminder = m }

    fun tick() {
        val n = LocalDateTime.now()
        if (n.toLocalDate() != now.toLocalDate() && selectedDate == now.toLocalDate()) selectedDate = n.toLocalDate()
        now = n
    }

    // ----- entry flows -----
    fun onTranscript(text: String) {
        val r = VoiceParser.parse(text, LocalDateTime.now(), defaultReminder)
        form = FormState(draft = r.draft, parse = r)
    }

    fun newManual() {
        form = FormState(draft = Draft(date = selectedDate))
    }

    fun edit(e: Entry) { form = FormState(draft = Draft.from(e), existing = e) }

    fun updateDraft(f: (Draft) -> Draft) { form = form?.let { it.copy(draft = f(it.draft)) } }

    fun answer(index: Int, option: ClarOption) {
        val f = form ?: return
        val p = f.parse ?: return
        form = f.copy(draft = VoiceParser.apply(p, f.draft, option), answered = f.answered + (index to option.label))
    }

    fun dismissForm() { form = null }

    fun save() {
        val f = form ?: return
        if (!f.canSave) return
        val e = f.draft.toEntry(f.existing)
        Repo.upsert(getApplication(), e)
        form = null
        selectedDate = e.nextOccurrence(LocalDate.now()) ?: e.date
        val next = e.nextReminder(LocalDateTime.now())
        val fmt = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
        message = when {
            next != null -> "Saved · reminder ${next.second.format(fmt)}"
            e.reminderMinutesBefore != null -> "Saved · reminder time has already passed"
            else -> "Saved"
        }
    }

    fun delete() {
        val e = form?.existing ?: return
        Repo.delete(getApplication(), e.id)
        form = null
        message = "Deleted"
    }

    fun setDone(e: Entry, date: LocalDate, done: Boolean) = Repo.setDone(getApplication(), e.id, date, done)

    fun moveTo(e: Entry, date: LocalDate) {
        Repo.upsert(getApplication(), e.copy(date = date))
        message = "Moved to ${date.format(DateTimeFormatter.ofPattern("EEE d MMM"))}"
    }

    fun testReminder(seconds: Int) {
        Reminders.scheduleTest(getApplication(), seconds)
        message = if (seconds < 60) "Test reminder in $seconds s — lock the phone now" else "Test reminder in ${seconds / 60} min — fold & lock the phone"
    }
}
