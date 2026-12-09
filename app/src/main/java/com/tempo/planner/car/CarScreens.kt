package com.tempo.planner.car

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.tempo.planner.R
import com.tempo.planner.calls.PhoneCalls
import com.tempo.planner.core.AppLanguage
import com.tempo.planner.core.CarAction
import com.tempo.planner.core.CarAsk
import com.tempo.planner.core.CarPlan
import com.tempo.planner.core.CarRow
import com.tempo.planner.core.CarTurn
import com.tempo.planner.core.CarVoice
import com.tempo.planner.core.Calling
import com.tempo.planner.core.Change
import com.tempo.planner.core.ContactMatch
import com.tempo.planner.core.Messaging
import com.tempo.planner.core.SmsOutcome
import com.tempo.planner.core.SmsStatus
import com.tempo.planner.data.Extras
import com.tempo.planner.data.Repo
import com.tempo.planner.reminders.Reminders
import com.tempo.planner.speech.Dictation
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private fun CarContext.icon(res: Int) = CarIcon.Builder(IconCompat.createWithResource(this, res)).build()

private fun applyChange(car: CarContext, c: Change) {
    c.deletes.forEach { Repo.delete(car, it) }
    c.upserts.forEach { Repo.upsert(car, it) }
}

// =====================================================================
// Today: the rest of today's appointments, then open tasks. Mic in the corner.
// =====================================================================
class TodayScreen(car: CarContext, private val session: VektorCarSession) : Screen(car) {
    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                // A change made by voice (or on the phone) shows here at once.
                lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { Repo.entries.collect { invalidate() } } }
            }
            override fun onStop(owner: LifecycleOwner) { session.stopSpeaking(this@TodayScreen) }
        })
    }

    private val listLimit: Int
        get() = runCatching {
            carContext.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6).coerceIn(1, 12)

    override fun onGetTemplate(): Template {
        val now = LocalDateTime.now()
        val greekUi = session.greekUi
        val rows = CarPlan.rows(Repo.entries.value, now, session.hideDetails, greekUi, listLimit)
        val list = ItemList.Builder().setNoItemsMessage(CarPlan.emptyText(greekUi))
        rows.forEach { r ->
            list.addItem(
                Row.Builder().setTitle(r.title).apply { r.detail?.let { addText(it) } }
                    .setOnClickListener {
                        // Tapped: you asked, so the details are read out and shown.
                        session.speak(this, r.spoken, session.speaksGreek)
                        screenManager.push(EntryScreen(carContext, session, r))
                    }
                    .build(),
            )
        }
        val day = now.format(DateTimeFormatter.ofPattern("EEE d MMM", AppLanguage.locale(greekUi)))
        val mic = Action.Builder()
            .setIcon(carContext.icon(R.drawable.ic_mic))
            .setTitle(session.tr("Speak", "Μιλήστε"))
            .setOnClickListener { session.openVoice(VoiceScreen.Start.Listen) }
            .build()
        val readAll = Action.Builder()
            .setTitle(session.tr("Read", "Ανάγνωση"))
            .setOnClickListener {
                val q = if (session.speaksGreek) "τι έχω σήμερα" else "what do i have today"
                val t = CarVoice.handle(q, null, Repo.entries.value, LocalDateTime.now(), session.settings, session.phone(), session.speaksGreek)
                session.speak(this, t.speech, t.greek)
            }
            .build()
        @Suppress("DEPRECATION")
        return ListTemplate.Builder()
            .setTitle(session.tr("Today", "Σήμερα") + " · " + day)
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(ActionStrip.Builder().addAction(readAll).addAction(mic).build())
            .setSingleList(list.build())
            .build()
    }
}

// =====================================================================
// One appointment: details, Navigate / Call / Done.
// =====================================================================
class EntryScreen(car: CarContext, private val session: VektorCarSession, private val row: CarRow) : Screen(car) {
    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { session.stopSpeaking(this@EntryScreen) }
        })
    }

    /** "Call Nikos": only a contact Vektor is sure about gets a button (contacts read on the phone, never saved). */
    private val callNumber: String? by lazy {
        val name = row.callName ?: return@lazy null
        if (!PhoneCalls.canReadContacts(carContext)) return@lazy null
        (Calling.find(name, PhoneCalls.contacts(carContext)) as? ContactMatch.One)?.takeIf { it.sure }?.contact?.bestNumber
    }

    override fun onGetTemplate(): Template {
        val entry = Repo.get(row.entryId)
        val actions = mutableListOf<Action>()
        row.location?.let { place ->
            actions += Action.Builder().setTitle(session.tr("Navigate", "Πλοήγηση")).setOnClickListener {
                runCatching { carContext.startCarApp(Intent(CarContext.ACTION_NAVIGATE, Uri.parse("geo:0,0?q=" + Uri.encode(place)))) }
                    .onFailure { CarToast.makeText(carContext, session.tr("No navigation app found", "Δεν βρέθηκε εφαρμογή πλοήγησης"), CarToast.LENGTH_LONG).show() }
            }.build()
        }
        callNumber?.let { n -> actions += Action.Builder().setTitle(session.tr("Call", "Κλήση")).setOnClickListener { dial(carContext, n) }.build() }
        if (entry != null && actions.size < 2) {
            actions += Action.Builder().setTitle(session.tr("Done", "Έγινε")).setOnClickListener {
                Repo.setDone(carContext, entry.id, row.date, true)
                CarToast.makeText(carContext, session.tr("Marked done", "Σημειώθηκε ως έγινε"), CarToast.LENGTH_SHORT).show()
                screenManager.pop()
            }.build()
        }
        val title = row.time?.let { com.tempo.planner.core.VoiceParser.fmtTime(it) } ?: session.tr("Today", "Σήμερα")
        @Suppress("DEPRECATION")
        return MessageTemplate.Builder(row.spoken)
            .setTitle(title)
            .setHeaderAction(Action.BACK)
            .apply { actions.take(2).forEach { addAction(it) } }
            .build()
    }
}

/** Calls through Android Auto's own phone screen: straight away when allowed, otherwise the dialler with the number. */
internal fun dial(car: CarContext, number: String) {
    val action = if (PhoneCalls.canCall(car)) Intent.ACTION_CALL else Intent.ACTION_DIAL
    runCatching { car.startCarApp(Intent(action, Uri.fromParts("tel", number, null))) }
        .recoverCatching { car.startCarApp(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))) }
}

// =====================================================================
// Voice: one request and Vektor's answer. Each new turn replaces this screen.
// =====================================================================
class VoiceScreen(car: CarContext, private val session: VektorCarSession, private val start: Start) : Screen(car) {
    sealed interface Start {
        /** Mic tapped: listen for a new request. */
        data object Listen : Start
        /** Words heard while a question was open: work them out. */
        data class Heard(val text: String) : Start
        /** Send tapped on a text that was read back. */
        data class Send(val ask: CarAsk.ConfirmMessage) : Start
        /** Yes / No tapped. */
        data class Answer(val yes: Boolean) : Start
    }

    private val listener = CarListener(car)
    private var loadingTitle: String? = session.tr("Listening…", "Ακούω…")
    private var heard: String? = null
    private var shown: CarTurn? = null
    private var undo: Change? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) { begin() }
            override fun onStop(owner: LifecycleOwner) {
                listener.cancel()
                session.stopSpeaking(this@VoiceScreen)
            }
        })
    }

    private fun begin() {
        when (val s = start) {
            Start.Listen -> listenNew()
            is Start.Heard -> process(s.text)
            is Start.Send -> { session.ask = null; perform(CarVoice.sendTurn(s.ask, session.speaksGreek)) }
            is Start.Answer -> process(if (session.speaksGreek) (if (s.yes) "ναι" else "όχι") else (if (s.yes) "yes" else "no"), echo = false)
        }
    }

    private fun hasMic() = ContextCompat.checkSelfPermission(carContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun listenNew() {
        if (!hasMic()) {
            // Android Auto shows the question on the phone.
            carContext.requestPermissions(listOf(Manifest.permission.RECORD_AUDIO)) { granted, _ ->
                if (Manifest.permission.RECORD_AUDIO in granted) listenNew()
                else show(CarTurn(session.tr("Vektor needs the microphone. Allow it on the phone when you're parked.",
                    "Το Vektor χρειάζεται το μικρόφωνο. Επιτρέψτε το στο τηλέφωνο όταν σταματήσετε."), session.speaksGreek))
            }
            return
        }
        listener.start(session.listenLanguage,
            onResult = { text ->
                if (text.isNullOrBlank()) {
                    // A question that waits for a yes keeps waiting (it's still on the phone's mind); others are dropped.
                    if (session.ask !is CarAsk.ConfirmMessage && session.ask !is CarAsk.ConfirmCall) session.ask = null
                    show(CarTurn(CarVoice.listeningFailedSpeech(session.speaksGreek), session.speaksGreek))
                } else process(text)
            },
            onError = { code -> show(CarTurn(Dictation.message(code, session.speaksGreek), session.speaksGreek)) },
        )
    }

    private fun process(text: String, echo: Boolean = true) {
        if (echo) heard = text
        loadingTitle = session.tr("Thinking…", "Σκέφτομαι…")
        invalidate()
        val turn = CarVoice.handle(text, session.ask, Repo.entries.value, LocalDateTime.now(), session.settings, session.phone(), session.speaksGreek)
        session.ask = turn.ask
        perform(turn)
    }

    /** Carry out what the turn decided, then show and say it. */
    private fun perform(turn: CarTurn) {
        val greek = turn.greek
        when (val a = turn.action) {
            CarAction.None -> show(turn)
            is CarAction.Apply -> { applyChange(carContext, a.change); undo = a.undo; show(turn) }
            is CarAction.Call -> show(turn) { dial(carContext, a.number) }
            is CarAction.Sms -> {
                if (!PhoneCalls.canSendSms(carContext)) {
                    // The car can't open the Messages app for you: nothing is sent.
                    show(CarTurn(if (greek) "Για να στέλνω μηνύματα, επιτρέψτε πρώτα τα SMS στο Vektor από το τηλέφωνο, όταν σταματήσετε. Δεν στάλθηκε τίποτα."
                    else "To send texts, first allow SMS in Vektor on the phone, when you're parked. Nothing was sent.", greek))
                    return
                }
                loadingTitle = SmsStatus.sendingSpeech(a.contact, greek)
                invalidate()
                PhoneCalls.sendSms(carContext, a.number, a.body) { outcome ->
                    val t = when (outcome) {
                        SmsOutcome.Sent -> Messaging.sentSpeech(a.contact, greek)
                        is SmsOutcome.Failed -> SmsStatus.failedSpeech(a.contact, outcome.reason, greek)
                        SmsOutcome.NoAnswer -> SmsStatus.noAnswerSpeech(a.contact, greek)
                    }
                    show(CarTurn(t, greek))
                }
            }
            is CarAction.Timer -> { Reminders.scheduleCarTimer(carContext, a.seconds, a.label); show(turn) }
            CarAction.CancelTimer -> { Reminders.cancelCarTimer(carContext); show(turn) }
            is CarAction.SetLists -> { Extras.setLists(carContext, a.items); show(turn) }
        }
    }

    private fun show(turn: CarTurn, afterSpeech: (() -> Unit)? = null) {
        loadingTitle = null
        shown = turn
        invalidate()
        session.speak(this, turn.speech, turn.greek) {
            afterSpeech?.invoke()
            if (turn.listenAfter && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) listenForAnswer()
        }
    }

    /** The question stays on screen (with its buttons) while Vektor listens for the answer. */
    private fun listenForAnswer() {
        if (!hasMic()) return
        listener.start(session.listenLanguage,
            onResult = { text -> if (!text.isNullOrBlank()) session.openVoice(Start.Heard(text)) },
            onError = { },
        )
    }

    override fun onGetTemplate(): Template {
        val title = session.tr("Vektor", "Vektor")
        loadingTitle?.let { t ->
            @Suppress("DEPRECATION")
            return MessageTemplate.Builder(t).setTitle(title).setHeaderAction(Action.BACK).setLoading(true).build()
        }
        val turn = shown ?: CarTurn("", session.speaksGreek)
        val message = listOfNotNull(heard?.let { "“$it”" }, turn.speech.ifBlank { null }).joinToString("\n").ifBlank { "…" }
        val actions = mutableListOf<Action>()
        when (val ask = turn.ask) {
            is CarAsk.ConfirmMessage -> {
                actions += Action.Builder().setTitle(session.tr("Send", "Αποστολή")).setOnClickListener { listener.cancel(); session.openVoice(Start.Send(ask)) }.build()
                actions += Action.Builder().setTitle(session.tr("Cancel", "Άκυρο")).setOnClickListener {
                    listener.cancel(); session.ask = null
                    CarToast.makeText(carContext, session.tr("Not sent", "Δεν στάλθηκε"), CarToast.LENGTH_SHORT).show()
                    screenManager.pop()
                }.build()
            }
            is CarAsk.ConfirmSave, is CarAsk.ConfirmCall, CarAsk.ConfirmMove -> {
                actions += Action.Builder().setTitle(session.tr("Yes", "Ναι")).setOnClickListener { listener.cancel(); session.openVoice(Start.Answer(true)) }.build()
                actions += Action.Builder().setTitle(session.tr("No", "Όχι")).setOnClickListener { listener.cancel(); session.openVoice(Start.Answer(false)) }.build()
            }
            else -> {
                actions += Action.Builder().setIcon(carContext.icon(R.drawable.ic_mic)).setTitle(session.tr("Speak", "Μιλήστε"))
                    .setOnClickListener { listener.cancel(); session.openVoice(Start.Listen) }.build()
                undo?.let { u ->
                    actions += Action.Builder().setTitle(session.tr("Undo", "Αναίρεση")).setOnClickListener {
                        applyChange(carContext, u)
                        undo = null
                        CarToast.makeText(carContext, session.tr("Undone", "Αναιρέθηκε"), CarToast.LENGTH_SHORT).show()
                        screenManager.pop()
                    }.build()
                }
            }
        }
        @Suppress("DEPRECATION")
        return MessageTemplate.Builder(message)
            .setTitle(title)
            .setHeaderAction(Action.BACK)
            .apply { actions.take(2).forEach { addAction(it) } }
            .build()
    }
}

// =====================================================================
// Switched off in Settings → Modes & places → Android Auto.
// =====================================================================
class OffScreen(car: CarContext) : Screen(car) {
    override fun onGetTemplate(): Template {
        val greek = com.tempo.planner.data.AppLang.isGreek(carContext)
        @Suppress("DEPRECATION")
        return MessageTemplate.Builder(
            if (greek) "Το Vektor είναι απενεργοποιημένο για το Android Auto. Ενεργοποιήστε το στο τηλέφωνο: Vektor → Ρυθμίσεις → Λειτουργίες & μέρη → Android Auto."
            else "Vektor is switched off for Android Auto. Turn it on in the phone: Vektor → Settings → Modes & places → Android Auto.",
        ).setTitle("Vektor").setHeaderAction(Action.APP_ICON).build()
    }
}
