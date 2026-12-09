package com.tempo.planner.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

// =====================================================================
// Android Auto: what the car screen lists and what the car voice does.
// Pure Kotlin, so every flow is unit-tested (CarVoiceTest). The car screens
// (car/ package) only show these results and carry out the [CarAction].
// =====================================================================

/** One line on the car screen's Today list. */
data class CarRow(
    val entryId: String,
    val date: LocalDate,
    val time: LocalTime?,
    /** What the row shows: "10:30 · Dentist", or "Appointment at 10:30" with details hidden. */
    val title: String,
    /** Second line (place), null when hidden or not set. */
    val detail: String?,
    /** Address for the Navigate button. */
    val location: String?,
    /** "Call Nikos" entries: the name for the Call button. */
    val callName: String?,
    /** Read aloud when the row is tapped. */
    val spoken: String,
)

object CarPlan {
    /** Appointments that started up to this long ago still show (you may be on your way). */
    const val GRACE_MINUTES = 15L

    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Today's remaining appointments (in time order), then today's open tasks and promises.
     * With [hide] ("Hide details on lock screen" or App lock on), rows show only the time, as on the lock screen.
     */
    fun rows(entries: List<Entry>, now: LocalDateTime, hide: Boolean, greek: Boolean, max: Int = 6): List<CarRow> {
        val today = now.toLocalDate()
        val agenda = Schedule.agenda(entries, today, today)
        val timed = agenda.timed
            .filter { !it.isDoneOn(today) && !LocalDateTime.of(today, it.time).isBefore(now.minusMinutes(GRACE_MINUTES)) }
        // Carried-over tasks are open by definition; today's tasks only while not done.
        val tasks = (agenda.carriedOver + agenda.tasks.filter { !it.isDoneOn(today) }).distinctBy { it.id }
        return (timed + tasks).take(max.coerceAtLeast(1)).map { row(it, today, now, hide, greek) }
    }

    private fun row(e: Entry, today: LocalDate, now: LocalDateTime, hide: Boolean, greek: Boolean): CarRow {
        val title = when {
            hide -> Privacy.reminderText(e.time, today, today, startingNow = false, greek = greek)
            e.time != null -> "${e.time.format(hhmm)} · ${e.title}"
            else -> e.title
        }
        return CarRow(
            entryId = e.id,
            date = today,
            time = e.time,
            title = title,
            detail = if (hide) null else e.location,
            location = e.location?.takeIf { it.isNotBlank() },
            callName = Calling.targetOfTitle(e.title)?.name,
            spoken = spoken(e, greek),
        )
    }

    /** "10:30, dentist, at Ygeia Clinic." Read when you tap the row (you asked, so the details are said). */
    fun spoken(e: Entry, greek: Boolean): String {
        val where = e.location?.takeIf { it.isNotBlank() }?.let { if (greek) ", στο $it" else ", at $it" } ?: ""
        val what = e.title.trim().trimEnd('.')
        return when {
            e.time != null -> "${VoiceParser.fmtTime(e.time)}, $what$where."
            e.promise -> (if (greek) "Υπόσχεση: " else "Promise: ") + what + where + "."
            else -> (if (greek) "Εργασία: " else "Task: ") + what + where + "."
        }
    }

    fun emptyText(greek: Boolean) =
        if (greek) "Τίποτα άλλο για σήμερα. Πατήστε το μικρόφωνο για να προσθέσετε κάτι."
        else "Nothing else today. Tap the mic to add something."

    /**
     * A reminder said through the car speakers when it fires. With [hide], only the time is said
     * ("Vektor reminder: appointment at 10:30"), never the title or place: passengers may hear it.
     */
    fun spokenReminder(e: Entry, date: LocalDate, now: LocalDateTime, hide: Boolean, greek: Boolean): String {
        val minutes = e.time?.let { java.time.Duration.between(now, LocalDateTime.of(date, it)).toMinutes() }
        val startingNow = minutes != null && minutes <= 1
        if (hide) return (if (greek) "Υπενθύμιση Vektor: " else "Vektor reminder: ") +
            Privacy.reminderText(e.time, date, now.toLocalDate(), startingNow, greek).replaceFirstChar { it.lowercaseChar() } + "."
        val what = e.title.trim().trimEnd('.')
        val where = e.location?.takeIf { it.isNotBlank() }?.let { if (greek) ", στο $it" else ", at $it" } ?: ""
        return when {
            minutes == null -> (if (greek) "Υπενθύμιση: " else "Reminder: ") + what + where + "."
            startingNow -> (if (greek) "Ξεκινά τώρα: " else "Starting now: ") + what + where + "."
            minutes < 60 -> if (greek) "Σε $minutes λεπτά: $what$where." else "In $minutes minutes: $what$where."
            else -> (if (greek) "Υπενθύμιση: $what στις " else "Reminder: $what at ") + VoiceParser.fmtTime(e.time!!) + where + "."
        }
    }
}

/** Settings the car voice uses, taken from Vektor's settings. */
data class CarSettings(
    val defaultReminder: Int = 15,
    val taskReminderTime: LocalTime = FLEX_REMINDER_TIME,
    val personalLeadDays: Int = PersonalDates.DEFAULT_LEAD_DAYS,
    /** Settings → Save without asking when date and time are clear. */
    val autoSave: Boolean = true,
)

/** What the car voice can see on the phone. Contacts are read only when a call or text needs them. */
interface CarPhone {
    val canReadContacts: Boolean
    fun contacts(): List<Contact>
    val lists: List<ListItem>
}

/** A question the car voice asked and is waiting for (the mic opens again by itself). */
sealed interface CarAsk {
    data class Clarify(val parse: ParseResult, val draft: Draft, val answered: Set<Int>, val index: Int, val retried: Boolean = false) : CarAsk
    data class ConfirmSave(val draft: Draft) : CarAsk
    data class Scope(val ask: SeriesAsk, val retried: Boolean = false) : CarAsk
    data class PickContact(val said: String, val choices: List<Contact>, val body: String?, val forMessage: Boolean, val retried: Boolean = false) : CarAsk
    data class ConfirmCall(val contact: Contact) : CarAsk
    data class MessageBody(val contact: Contact) : CarAsk
    /** Nothing is sent without a clear yes (or the Send button). */
    data class ConfirmMessage(val contact: Contact, val number: String, val body: String) : CarAsk
    /** "How was my day?" asked to move the open tasks to tomorrow. */
    data object ConfirmMove : CarAsk
}

/** What the car screen carries out after a turn. */
sealed interface CarAction {
    data object None : CarAction
    /** Save / move / cancel / done: applied to the schedule, with its undo. */
    data class Apply(val change: Change, val undo: Change) : CarAction
    data class Call(val number: String) : CarAction
    /** Only after the yes. The result is spoken when Android confirms it. */
    data class Sms(val contact: Contact, val number: String, val body: String) : CarAction
    data class Timer(val seconds: Int, val label: String?) : CarAction
    data object CancelTimer : CarAction
    data class SetLists(val items: List<ListItem>) : CarAction
}

data class CarTurn(
    val speech: String,
    val greek: Boolean,
    val ask: CarAsk? = null,
    val action: CarAction = CarAction.None,
) {
    /** A question: listen again once it has been said. */
    val listenAfter: Boolean get() = ask != null
}

object CarVoice {

    fun helpSpeech(greek: Boolean) = if (greek)
        "Στο αυτοκίνητο μπορείτε να πείτε: τι έχω μετά, πρόσθεσε φαγητό με τη Μαρία αύριο στη 1, μετάφερε τον οδοντίατρο την Παρασκευή, " +
            "ακύρωσε το ραντεβού των 5, πάρε τηλέφωνο τον Νίκο, στείλε μήνυμα στη Μαρία ότι αργώ, βάλε γάλα στη λίστα για ψώνια, ή χρονόμετρο 10 λεπτά."
    else
        "In the car you can say: what's next, add lunch with Maria tomorrow at 1, move the dentist to Friday, cancel the 5 o'clock, " +
            "call Nikos, text Maria that I'm running late, add milk to the shopping list, or set a timer for 10 minutes."

    fun phoneOnlySpeech(greek: Boolean) = if (greek)
        "Αυτό γίνεται από το τηλέφωνο. Στο αυτοκίνητο βοηθάω με το πρόγραμμα, κλήσεις, μηνύματα, λίστες και χρονόμετρα."
    else
        "That one works on the phone. In the car I can help with your plan, calls, texts, lists and timers."

    fun needContactsSpeech(greek: Boolean) = if (greek)
        "Για κλήσεις και μηνύματα, επιτρέψτε πρώτα τις επαφές στο Vektor από το τηλέφωνο, όταν είστε σταματημένοι."
    else
        "For calls and texts, first allow contacts in Vektor on the phone, when you're parked."

    fun listeningFailedSpeech(greek: Boolean) =
        if (greek) "Δεν το έπιασα. Πατήστε το μικρόφωνο και δοκιμάστε ξανά." else "I didn't catch that. Tap the mic and try again."

    private fun ok(greek: Boolean) = if (greek) "Εντάξει." else "Okay."
    private fun sorry(greek: Boolean) = if (greek) "Συγγνώμη, δεν κατάλαβα. " else "Sorry, I didn't catch that. "
    private fun words(text: String) = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size

    /**
     * One spoken request in the car. [ask] is the question still open from the last turn, if any:
     * a clear answer settles it, anything else is taken as a new request (and nothing is sent or changed).
     */
    fun handle(
        text: String,
        ask: CarAsk?,
        entries: List<Entry>,
        now: LocalDateTime,
        settings: CarSettings,
        phone: CarPhone,
        greekDefault: Boolean,
    ): CarTurn {
        val greek = Assistant.isGreek(text) || greekDefault
        answer(text, ask, entries, now, settings, phone, greek)?.let { return it }

        if (VoiceCommands.isHelpRequest(text)) return CarTurn(helpSpeech(greek), greek)
        if (Briefing.isBriefRequest(text)) return assistant(if (greek) "τι έχω σήμερα" else "what do i have today", entries, now, settings, greek)
        if (NewsSpeech.isNewsRequest(text) || WeatherSpeech.parse(text, now) != null || Places.parse(text) != null) {
            return CarTurn(phoneOnlySpeech(greek), greek)
        }
        Clock.parse(text, now)?.let { r ->
            val g = r.greek || greek
            return when (r) {
                is ClockRequest.Timer -> CarTurn(Clock.timerSpeech(r), g, action = CarAction.Timer(r.seconds, r.label))
                is ClockRequest.CancelTimer -> CarTurn(if (g) "Το χρονόμετρο ακυρώθηκε." else "Timer cancelled.", g, action = CarAction.CancelTimer)
                is ClockRequest.AlarmOnDay -> next(r.parse, r.parse.draft, emptySet(), settings, now, g)
                is ClockRequest.Alarm, is ClockRequest.AlarmNoTime -> CarTurn(
                    if (g) "Τα ξυπνητήρια μπαίνουν από το τηλέφωνο. Στο αυτοκίνητο μπορώ να βάλω χρονόμετρο ή υπενθύμιση."
                    else "Alarms are set on the phone. In the car I can set a timer or a reminder.", g,
                )
            }
        }
        Messaging.parse(text)?.let { return startMessage(it, text, entries, now, settings, phone, greek) }
        Lists.parse(text)?.let { cmd ->
            val out = Lists.apply(cmd, phone.lists)
            val soft = cmd is ListCommand.Remove && cmd.soft && out.undo == null
            if (!soft) return CarTurn(out.speech, cmd.greek || greek, action = if (out.undo != null) CarAction.SetLists(out.items) else CarAction.None)
        }
        Calling.parse(text, now)?.let { req -> startCall(req, phone, greek)?.let { return it } }
        return assistant(text, entries, now, settings, greek)
    }

    /** The answer to an open question, or null when [text] is a new request. */
    private fun answer(
        text: String, ask: CarAsk?, entries: List<Entry>, now: LocalDateTime, settings: CarSettings, phone: CarPhone, greek: Boolean,
    ): CarTurn? = when (ask) {
        null -> null
        CarAsk.ConfirmMove -> when {
            Assistant.isYes(text) -> {
                val items = Wrap.openItems(entries, now.toLocalDate())
                if (Wrap.movable(items).isEmpty()) CarTurn(ok(greek), greek)
                else {
                    val (change, undo) = Wrap.moveAllToTomorrow(items, now.toLocalDate())
                    CarTurn(Wrap.movedSpeech(change.upserts.size, greek), greek, action = CarAction.Apply(change, undo))
                }
            }
            Assistant.isNo(text) -> CarTurn(if (greek) "Εντάξει, τα αφήνω όπως είναι." else "Okay, I'll leave them as they are.", greek)
            else -> null
        }
        is CarAsk.PickContact -> {
            val c = Calling.pick(text, ask.choices)
            when {
                c != null -> if (ask.forMessage) writeTo(c, ask.body.orEmpty(), greek) else dial(c, greek)
                Assistant.isNo(text) -> CarTurn(ok(greek), greek)
                !ask.retried && words(text) <= 4 && Calling.parse(text) == null ->
                    CarTurn(sorry(greek) + Calling.whichSpeech(ask.said, ask.choices, greek), greek, ask.copy(retried = true))
                else -> null
            }
        }
        is CarAsk.MessageBody -> when {
            Assistant.isNo(text) && words(text) <= 2 -> CarTurn(ok(greek), greek)
            else -> writeTo(ask.contact, text.trim().replaceFirstChar { it.uppercaseChar() }, greek)
        }
        is CarAsk.ConfirmMessage -> when {
            // Only a clear yes sends: "okay, don't send it" must never send.
            Messaging.isSendYes(text) -> sendTurn(ask, greek)
            Messaging.isSendNo(text) -> CarTurn(if (greek) "Εντάξει, δεν το στέλνω." else "Okay, I won't send it.", greek)
            else -> null
        }
        is CarAsk.ConfirmCall -> when {
            Messaging.isSendYes(text) -> dial(ask.contact, greek)
            Messaging.isSendNo(text) -> CarTurn(if (greek) "Εντάξει, δεν καλώ." else "Okay, I won't call.", greek)
            else -> null
        }
        is CarAsk.Scope -> {
            val sc = Series.answer(text)
            when {
                sc != null -> {
                    val r = Assistant.applyScope(ask.ask, sc, now, greek)
                    CarTurn(r.speech, greek, action = CarAction.Apply(r.change, r.undo))
                }
                Assistant.isNo(text) -> CarTurn(if (greek) "Εντάξει, δεν άλλαξα τίποτα." else "Okay, I've left it as it is.", greek)
                !ask.retried && words(text) <= 4 -> CarTurn(sorry(greek) + Series.question(ask.ask, greek), greek, ask.copy(retried = true))
                else -> null
            }
        }
        is CarAsk.Clarify -> {
            val c = ask.parse.clarifications.getOrNull(ask.index)
            val opt = c?.let { Assistant.resolve(text, it, now) }
            when {
                opt != null -> next(ask.parse, VoiceParser.apply(ask.parse, ask.draft, opt, now), ask.answered + ask.index, settings, now, greek)
                Assistant.isNo(text) -> CarTurn(if (greek) "Εντάξει, ακυρώθηκε." else "Okay, cancelled.", greek)
                !ask.retried && c != null && words(text) <= 4 -> CarTurn(sorry(greek) + ReadBack.question(c, greek), greek, ask.copy(retried = true))
                else -> null
            }
        }
        is CarAsk.ConfirmSave -> when {
            Assistant.isYes(text) -> save(ask.draft, now, greek)
            Assistant.isNo(text) -> CarTurn(if (greek) "Εντάξει, δεν το αποθήκευσα." else "Okay, I haven't saved it.", greek)
            else -> null
        }
    }

    /** The Send button, or a spoken yes. */
    fun sendTurn(ask: CarAsk.ConfirmMessage, greek: Boolean) =
        CarTurn(SmsStatus.sendingSpeech(ask.contact, greek), greek, action = CarAction.Sms(ask.contact, ask.number, ask.body))

    private fun assistant(text: String, entries: List<Entry>, now: LocalDateTime, s: CarSettings, greek: Boolean): CarTurn =
        when (val r = Assistant.interpret(text, entries, now, s.defaultReminder, s.taskReminderTime, s.personalLeadDays)) {
            is Reply.Create -> next(r.parse, r.parse.draft, emptySet(), s, now, r.parse.greek || greek)
            is Reply.Answer -> CarTurn(r.speech, greek, if (r.offerMove) CarAsk.ConfirmMove else null)
            is Reply.Act -> CarTurn(r.speech, greek, action = CarAction.Apply(r.change, r.undo))
            is Reply.AskScope -> CarTurn(r.speech, greek, CarAsk.Scope(r.ask))
            is Reply.NotFound -> CarTurn(r.speech, greek)
        }

    /** Ask the next open question, save when clear (and allowed), or ask "Shall I save it?". */
    private fun next(parse: ParseResult, draft: Draft, answered: Set<Int>, s: CarSettings, now: LocalDateTime, greek: Boolean): CarTurn {
        val q = parse.clarifications.indices.firstOrNull { it !in answered }
        if (q != null) return CarTurn(ReadBack.question(parse.clarifications[q], greek), greek, CarAsk.Clarify(parse, draft, answered, q))
        if (draft.title.isBlank()) return CarTurn(if (greek) "Δεν κατάλαβα τι να σημειώσω." else "I didn't catch what to note down.", greek)
        val clear = ((draft.time != null && !parse.dateImplicit) || draft.promise) && !parse.unsupportedRepeat
        if (s.autoSave && clear) return save(draft, now, greek)
        return CarTurn(
            ReadBack.summary(draft, now.toLocalDate(), greek) + (if (greek) " Να το αποθηκεύσω;" else " Shall I save it?"),
            greek, CarAsk.ConfirmSave(draft),
        )
    }

    private fun save(draft: Draft, now: LocalDateTime, greek: Boolean): CarTurn {
        val entry = Commitments.finish(draft).toEntry()
        return CarTurn(
            ReadBack.saved(Draft.from(entry), now.toLocalDate(), greek), greek,
            action = CarAction.Apply(Change(upserts = listOf(entry)), Change(deletes = listOf(entry.id))),
        )
    }

    // ---------- calls ----------
    /** Null when a loose «πάρε …» isn't a contact («πάρε ψωμί»): then it's understood as something else. */
    private fun startCall(req: CallRequest, phone: CarPhone, greek: Boolean): CarTurn? {
        req.number?.let { return CarTurn(Calling.callingNumberSpeech(it, greek), greek, action = CarAction.Call(it)) }
        val said = req.name ?: return null
        if (!phone.canReadContacts) return if (req.loose) null else CarTurn(needContactsSpeech(greek), greek)
        return when (val m = Calling.find(said, phone.contacts())) {
            is ContactMatch.One -> if (m.sure) dial(m.contact, greek)
            else CarTurn(Calling.confirmSpeech(m.contact, greek), greek, CarAsk.ConfirmCall(m.contact))
            is ContactMatch.Several -> CarTurn(Calling.whichSpeech(said, m.contacts, greek), greek, CarAsk.PickContact(said, m.contacts, null, forMessage = false))
            ContactMatch.None -> if (req.loose) null else CarTurn(Calling.notFoundSpeech(said, greek), greek)
        }
    }

    private fun dial(c: Contact, greek: Boolean): CarTurn {
        val number = c.bestNumber ?: return CarTurn(Calling.noNumberSpeech(c, greek), greek)
        return CarTurn(Calling.callingSpeech(c, greek), greek, action = CarAction.Call(number))
    }

    // ---------- texts (SMS only) ----------
    private fun startMessage(
        req: MessageRequest, heard: String, entries: List<Entry>, now: LocalDateTime, s: CarSettings, phone: CarPhone, greek: Boolean,
    ): CarTurn {
        if (!phone.canReadContacts) return CarTurn(needContactsSpeech(greek), greek)
        val contacts = phone.contacts()
        val split = Messaging.split(req, contacts)
        // "Text Maria tomorrow at 10": something to do later, so it becomes a reminder as usual.
        if (Messaging.isForLater(heard, split, now)) return assistant(heard, entries, now, s, greek)
        if (split == null) return CarTurn(Messaging.notFoundSpeech(req.rest, greek), greek)
        return when (val m = Calling.find(split.name, contacts)) {
            is ContactMatch.One -> writeTo(m.contact, split.body, greek)
            is ContactMatch.Several -> CarTurn(
                Calling.whichSpeech(split.name, m.contacts, greek), greek,
                CarAsk.PickContact(split.name, m.contacts, split.body, forMessage = true),
            )
            ContactMatch.None -> CarTurn(Calling.notFoundSpeech(split.name, greek), greek)
        }
    }

    /** Who is settled: ask what to say, or read the text back and wait for a yes. */
    private fun writeTo(c: Contact, body: String, greek: Boolean): CarTurn {
        val number = c.bestNumber ?: return CarTurn(Calling.noNumberSpeech(c, greek), greek)
        if (body.isBlank()) return CarTurn(Messaging.askBodySpeech(c, greek), greek, CarAsk.MessageBody(c))
        return CarTurn(Messaging.confirmSpeech(c, body, greek), greek, CarAsk.ConfirmMessage(c, number, body))
    }
}
