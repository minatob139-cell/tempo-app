package com.tempo.planner.ui

import com.tempo.planner.core.AppLanguage
import com.tempo.planner.widget.TempoWidget
import com.tempo.planner.data.AlertSoundStore
import com.tempo.planner.data.AppLang
import com.tempo.planner.data.AppVersion
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tempo.planner.calls.PhoneCalls
import com.tempo.planner.core.Assistant
import com.tempo.planner.core.Intro
import com.tempo.planner.core.IntroKind
import com.tempo.planner.core.ReleaseNotes
import com.tempo.planner.core.Briefing
import com.tempo.planner.core.CallRequest
import com.tempo.planner.core.AddKind
import com.tempo.planner.core.AddMenu
import com.tempo.planner.core.Calling
import com.tempo.planner.core.Contact
import com.tempo.planner.core.ContactMatch
import com.tempo.planner.core.MessageRequest
import com.tempo.planner.core.Messaging
import com.tempo.planner.core.SmsOutcome
import com.tempo.planner.core.SmsStatus
import com.tempo.planner.core.Change
import com.tempo.planner.core.Commitments
import com.tempo.planner.core.ClarOption
import com.tempo.planner.core.Draft
import com.tempo.planner.core.Deck
import com.tempo.planner.core.DeckLayout
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Forecast
import com.tempo.planner.core.NewsChoice
import com.tempo.planner.core.NewsTopic
import com.tempo.planner.core.RunningTimer
import com.tempo.planner.core.Headline
import com.tempo.planner.core.QuickAdd
import com.tempo.planner.core.NewsSpeech
import com.tempo.planner.core.GamePlanner
import com.tempo.planner.core.ParseResult
import com.tempo.planner.core.ReadBack
import com.tempo.planner.core.Recurrence
import com.tempo.planner.core.Reply
import com.tempo.planner.core.Series
import com.tempo.planner.core.SeriesAsk
import com.tempo.planner.core.SeriesScope
import com.tempo.planner.core.VoiceCommands
import com.tempo.planner.core.VoiceSettings
import com.tempo.planner.core.Voices
import com.tempo.planner.data.NewsStore
import com.tempo.planner.data.Prefs
import com.tempo.planner.data.Repo
import com.tempo.planner.core.SettingsMenu
import com.tempo.planner.core.SettingsPage
import com.tempo.planner.data.SmartPrefs
import com.tempo.planner.core.Wrap
import com.tempo.planner.core.Clock
import com.tempo.planner.core.ClockRequest
import com.tempo.planner.core.ListCommand
import com.tempo.planner.core.ListItem
import com.tempo.planner.core.Lists
import com.tempo.planner.core.Place
import com.tempo.planner.core.PlaceReminder
import com.tempo.planner.core.Places
import com.tempo.planner.core.WeatherAsk
import com.tempo.planner.core.WeatherFreshness
import com.tempo.planner.core.WeatherSpeech
import com.tempo.planner.core.VoiceParser
import com.tempo.planner.data.ContactBirthdaySync
import com.tempo.planner.data.Extras
import com.tempo.planner.data.ExtrasPrefs
import com.tempo.planner.data.WeatherStore
import com.tempo.planner.location.Geofences
import kotlinx.coroutines.delay
import com.tempo.planner.reminders.Reminders
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * An intro on screen. [version] is recorded as seen when it closes (0 when opened from Settings).
 * [notes] are the versions listed on a What's new card.
 */
data class IntroState(
    val kind: IntroKind,
    val version: Int,
    val notes: List<ReleaseNotes> = emptyList(),
    val fromSettings: Boolean = false,
)

enum class Screen { HOME, TODAY_LIST, SETTINGS, PROMISES, VOICE_HELP, LISTS, CALENDAR }
enum class ViewMode { DAY, WEEK, MONTH }
/** A repeat waiting for "Just this one, or all of them?" after a swipe or the form's Delete / Save. */
data class ScopeQuestion(val entry: Entry, val date: LocalDate, val saving: Boolean) {
    val offerFollowing: Boolean get() = !Series.isFirst(entry, date)
}

/** The entry being confirmed (after voice / quick add) or edited. */
/** Long swipes before the "Swipe right to complete" hint goes away. */
private const val SWIPE_HINT_UNTIL = 3

data class FormState(
    val draft: Draft,
    val parse: ParseResult? = null,
    val existing: Entry? = null,
    /** For recurring entries opened from a specific day. */
    val occurrence: LocalDate? = null,
    /** clarification index -> chosen option label */
    val answered: Map<Int, String> = emptyMap(),
    /** Heading of a new entry picked from the Add sheet ("New appointment"); null = the usual one. */
    val heading: String? = null,
) {
    val pendingQuestions: Int get() = (parse?.clarifications?.size ?: 0) - answered.size
    val canSave: Boolean get() = pendingQuestions <= 0 && draft.title.isNotBlank()
    val isRecurringEdit: Boolean get() = existing?.isRecurring == true && occurrence != null
    fun firstOpenQuestion(): Int? = parse?.clarifications?.indices?.firstOrNull { it !in answered }
}

/** What the assistant overlay shows after you speak. */
data class Convo(
    val heard: String = "",
    val reply: String = "",
    val answer: Reply.Answer? = null,
    val act: Reply.Act? = null,
    /** "Just this one, or all of them?": tap an answer, or say it. */
    val scope: SeriesAsk? = null,
    val scopeGreek: Boolean = false,
    val failed: Boolean = false,
    /** Headlines shown under the briefing (tap one to open the article). */
    val news: List<Headline> = emptyList(),
    val newsLoading: Boolean = false,
    /** "Which Maria?": the people to choose from (tap one to call, or to message). */
    val contacts: List<Contact> = emptyList(),
    /** A message waiting for your yes (Send / Cancel). */
    val message: PendingMessage? = null,
    /** A list or notes read out ("Shopping: milk, eggs"), shown as lines. */
    val items: List<String> = emptyList(),
    val itemsTitle: String? = null,
)

/** A message read back to you, sent only after a yes or a tap on Send. */
data class PendingMessage(val contact: Contact, val number: String, val body: String)

/** One-shot request to the activity for weather, places, birthdays and the Clock app. */
sealed interface ExtraEffect {
    /**
     * Ask for location. [places] = precise + "all the time" (place reminders), else rough (weather).
     * Then say [retry] again, or set [setPlace] to where the phone is.
     */
    data class NeedLocation(val places: Boolean, val retry: String? = null, val setPlace: Place? = null, val id: Long = System.nanoTime()) : ExtraEffect
    /** Ask for contacts (birthdays from contacts). */
    data class NeedContacts(val id: Long = System.nanoTime()) : ExtraEffect
    /** Hand a timer or an alarm to the phone's Clock app. */
    data class SetClock(val request: ClockRequest, val id: Long = System.nanoTime()) : ExtraEffect
    /** Messages app with [body] typed in; you pick who it goes to. */
    data class OpenSms(val body: String, val id: Long = System.nanoTime()) : ExtraEffect
    /** Maps with directions to [place]. */
    data class OpenMap(val place: String, val id: Long = System.nanoTime()) : ExtraEffect
    /** The Clock app's running timers. */
    data class ShowTimers(val id: Long = System.nanoTime()) : ExtraEffect
}

data class UiMessage(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null)

/** One-shot request to the activity about calling. */
sealed interface CallEffect {
    /** Ask for the contacts permission, then carry on with [request]. */
    data class NeedContacts(val request: CallRequest, val heard: String, val message: MessageRequest? = null) : CallEffect
    /** Send the SMS (or open Messages with it ready if SMS permission was refused). */
    data class Send(val message: PendingMessage, val greek: Boolean, val id: Long = System.nanoTime()) : CallEffect
    /** Place the call (or open the dialler). */
    data class Dial(val number: String, val id: Long = System.nanoTime()) : CallEffect
}

/** One-shot request to the activity: speak text, optionally listen afterwards. */
data class SpeakEffect(val text: String, val greek: Boolean, val listenAfter: Boolean, val id: Long = System.nanoTime())

private sealed interface FollowUp {
    data class Clarify(val index: Int) : FollowUp
    data object ConfirmSave : FollowUp
    data object ConfirmWrap : FollowUp
    /** "Which Maria?" — then call her, or (with [body]) write to her. */
    data class PickContact(
        val said: String,
        val choices: List<Contact>,
        val body: String? = null,
        /** True while writing a message (otherwise the pick is for a call). */
        val forMessage: Boolean = false,
    ) : FollowUp
    data class ConfirmCall(val contact: Contact) : FollowUp
    data class MessageBody(val contact: Contact) : FollowUp
    data class ConfirmMessage(val message: PendingMessage) : FollowUp
    /** "Set an alarm" → "What time?" */
    data object AlarmTime : FollowUp
    /** "Just this one, or all of them?" for a repeat being cancelled or moved. */
    data class Scope(val ask: SeriesAsk) : FollowUp
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    val entries = Repo.entries

    var screen by mutableStateOf(Screen.HOME)
    var view by mutableStateOf(runCatching { ViewMode.valueOf(prefs.view.uppercase()) }.getOrDefault(ViewMode.DAY))
        private set
    var selectedDate by mutableStateOf(LocalDate.now())
    var now by mutableStateOf(LocalDateTime.now())
    var form by mutableStateOf<FormState?>(null)
        private set
    var convo by mutableStateOf<Convo?>(null)
    var message by mutableStateOf<UiMessage?>(null)
    var effect by mutableStateOf<SpeakEffect?>(null)
    var callEffect by mutableStateOf<CallEffect?>(null)
    var extraEffect by mutableStateOf<ExtraEffect?>(null)

    /** Listening language ("en"/"el"): speech recognition and spoken replies. */
    var language by mutableStateOf(prefs.language)
        private set
    /** App language choice ("system"/"en"/"el") for screens and notifications; separate from [language]. */
    var appLanguage by mutableStateOf(AppLang.choice(app))
        private set
    /** Screens in Greek right now (the choice, or the phone's language when following the phone). */
    var uiGreek by mutableStateOf(AppLang.isGreek(app).also { UiLang.greek = it })
        private set
    var layoutMode by mutableStateOf(prefs.layoutMode)
        private set
    var defaultReminder by mutableIntStateOf(prefs.defaultReminder)
        private set
    var taskReminderTime by mutableStateOf(prefs.taskReminderTime)
        private set
    var autoSave by mutableStateOf(prefs.autoSave)
        private set
    var readBack by mutableStateOf(prefs.readBack)
        private set
    var notifyAtStart by mutableStateOf(prefs.notifyAtStart)
        private set
    var alarmClockTiming by mutableStateOf(prefs.alarmClockTiming)
        private set
    var briefingEnabled by mutableStateOf(prefs.briefingEnabled)
        private set
    var briefingTime by mutableStateOf(prefs.briefingTime)
        private set

    var newsEnabled by mutableStateOf(prefs.newsEnabled)
        private set
    var newsSpeak by mutableStateOf(prefs.newsSpeak)
        private set
    /** Topics, region and number of headlines (Settings → News in the briefing). */
    var newsChoice by mutableStateOf(prefs.newsChoice)
        private set
    var voice by mutableStateOf(prefs.voiceSettings)
        private set

    private var followUp: FollowUp? = null
    private var retries = 0
    private val smart = SmartPrefs(app)

    /** The evening "What's still open?" sheet is showing. */
    var wrapOpen by mutableStateOf(false)

    // ----- weather, lists, places, birthdays -----
    private val extras = ExtrasPrefs(app)
    val lists = Extras.lists
    val placeReminders = Extras.placeReminders
    var weatherInBriefing by mutableStateOf(extras.weatherInBriefing)
        private set
    var contactBirthdays by mutableStateOf(extras.contactBirthdays)
        private set
    /** How many birthdays come from contacts (shown in Settings). */
    var contactBirthdayCount by mutableIntStateOf(0)
        private set
    /** Bumped when home/work change, so Settings reads them again. */
    var placesVersion by mutableIntStateOf(0)
        private set
    /** The list open on the Lists screen. */
    var openList by mutableStateOf(Lists.SHOPPING)

    // ----- Deck (home screen as live tiles) -----
    var deckHome by mutableStateOf(extras.deckHome)
        private set
    var deckLayout by mutableStateOf(DeckLayout.decode(extras.deckLayout))
        private set
    /** Timers Vektor handed to the Clock app (finished ones are dropped when the next starts). */
    var timers by mutableStateOf(Deck.decodeTimers(extras.timersJson))
        private set
    /** Today's forecast for the weather tile; null while Weather is off or not loaded yet. */
    var forecast by mutableStateOf<Forecast?>(null)
        private set

    init {
        Extras.reload(app)
    }

    // ----- settings -----
    fun changeLanguage(l: String) { language = l; prefs.language = l }
    fun changeAppLanguage(choice: String) {
        val ctx = getApplication<Application>()
        AppLang.set(ctx, choice)
        refreshAppLanguage()
    }
    /** Reads the app language again (it can also be changed in the phone's settings) and relabels what lives outside the app. */
    fun refreshAppLanguage() {
        val ctx = getApplication<Application>()
        val greek = AppLang.isGreek(ctx)
        appLanguage = AppLang.choice(ctx)
        // Keep Vektor's own copy in step (it goes into backups) when the language was changed in the phone's settings.
        if (prefs.appLanguage != appLanguage) prefs.appLanguage = appLanguage
        if (greek != uiGreek) {
            uiGreek = greek
            UiLang.greek = greek
            AlertSoundStore.relabelAll(ctx)
            TempoWidget.refresh(ctx)
        }
    }
    fun changeLayout(m: String) { layoutMode = m; prefs.layoutMode = m }
    fun changeDefaultReminder(m: Int) { defaultReminder = m; prefs.defaultReminder = m }
    fun changeTaskReminderTime(t: LocalTime) { taskReminderTime = t; prefs.taskReminderTime = t }
    fun changeAutoSave(b: Boolean) { autoSave = b; prefs.autoSave = b }
    fun changeReadBack(b: Boolean) { readBack = b; prefs.readBack = b }
    fun changeAlarmClockTiming(b: Boolean) {
        alarmClockTiming = b; prefs.alarmClockTiming = b
        Reminders.rescheduleAll(getApplication())
    }
    fun changeNotifyAtStart(b: Boolean) {
        notifyAtStart = b; prefs.notifyAtStart = b
        Reminders.rescheduleAll(getApplication())
    }
    fun changeVoice(v: VoiceSettings) {
        voice = v.copy(rate = Voices.clampRate(v.rate), pitch = Voices.clampPitch(v.pitch))
        prefs.voiceSettings = voice
    }
    fun changeView(v: ViewMode) { view = v; prefs.view = v.name.lowercase() }
    fun changeBriefing(enabled: Boolean, time: LocalTime = briefingTime) {
        briefingEnabled = enabled; briefingTime = time
        prefs.briefingEnabled = enabled; prefs.briefingTime = time
        Reminders.scheduleBriefing(getApplication())
    }
    fun changeNews(b: Boolean) {
        newsEnabled = b; prefs.newsEnabled = b
        if (!b) NewsStore.clear(getApplication())
        refreshHeadline()
    }
    /**
     * New topics, region or count. The saved headlines are dropped, so the next briefing or "what's
     * the news?" downloads from the newly chosen feeds only.
     */
    fun changeNewsChoice(c: NewsChoice) {
        if (c.topics.isEmpty() || c == newsChoice) return
        newsChoice = c; prefs.newsChoice = c
        NewsStore.clear(getApplication())
        refreshHeadline()
    }

    /** Topic chip tapped: adds or removes it (the last topic stays, so there is always one). */
    fun toggleNewsTopic(t: NewsTopic) = changeNewsChoice(newsChoice.toggle(t))

    /** Top headline for the Day view (News on only). */
    var headline by mutableStateOf<Headline?>(null)
        internal set

    /** Loads the Day view's headline in the background; called when the app comes to the front. */
    fun refreshHeadline() {
        if (!newsEnabled) { headline = null; return }
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            headline = withContext(Dispatchers.IO) { runCatching { NewsStore.top(ctx) }.getOrNull() }
        }
    }

    fun changeNewsSpeak(b: Boolean) { newsSpeak = b; prefs.newsSpeak = b }

    fun tick() {
        val n = LocalDateTime.now()
        if (n.toLocalDate() != now.toLocalDate() && selectedDate == now.toLocalDate()) selectedDate = n.toLocalDate()
        now = n
        // Keep the weather tile current while the app is on screen: every hour (no background downloads;
        // the activity only ticks while it is started).
        val f = forecast
        if (weatherInBriefing && (f == null || WeatherFreshness.due(f.fetchedAt, n)) &&
            System.currentTimeMillis() - forecastTriedAt >= WeatherFreshness.RETRY_AFTER_MIN * 60_000L
        ) refreshForecast()
    }

    /** Spoken replies follow the listening language (you hear the language you speak). */
    private val greekUi: Boolean get() = language == "el"
    /** On-screen text (snackbars, labels) follows the app language. */
    fun ui(en: String, el: String) = tr(en, el)
    private val undoLabel: String get() = ui("Undo", "Αναίρεση")

    private fun say(text: String, greek: Boolean, listenAfter: Boolean = false) {
        if (!readBack) return
        effect = SpeakEffect(text, greek, listenAfter)
    }

    // =====================================================================
    // Voice conversation
    // =====================================================================
    /** Called with every recognised utterance. */
    fun onUtterance(text: String) {
        val greek = Assistant.isGreek(text) || greekUi
        // A message card still on screen waits for its yes, even if the question's own listening was lost
        // (for example the mic was tapped again to answer).
        val fu = followUp ?: convo?.message?.let { FollowUp.ConfirmMessage(it) }
        followUp = null
        if (fu == FollowUp.ConfirmWrap) {
            when {
                Assistant.isYes(text) -> { wrapMoveAll(spoken = true, greek = greek); return }
                Assistant.isNo(text) -> {
                    wrapOpen = false
                    effect = SpeakEffect(if (greek) "Εντάξει, τα αφήνω όπως είναι." else "Okay, I'll leave them as they are.", greek, false)
                    return
                }
                else -> wrapOpen = false // a new command: fall through
            }
        }
        if (fu == FollowUp.AlarmTime) {
            val t = Clock.alarmTime(VoiceParser.normalize(text))
            when {
                t != null -> { followUp = null; clock(Clock.alarmFor(text, t, greek), heard = text); return }
                Assistant.isNo(text) -> { convo = null; say(if (greek) "Εντάξει." else "Okay.", greek); return }
                else -> Unit // a new command: fall through
            }
        }
        when (fu) {
            is FollowUp.PickContact -> {
                val c = Calling.pick(text, fu.choices)
                when {
                    c != null -> {
                        retries = 0
                        if (fu.forMessage) writeTo(c, fu.body.orEmpty(), heard = text, greek = greek) else dial(c, heard = text, greek = greek)
                        return
                    }
                    Assistant.isNo(text) -> { retries = 0; convo = null; say(if (greek) "Εντάξει." else "Okay.", greek); return }
                    retries < 1 && text.trim().split(Regex("\\s+")).size <= 4 && Calling.parse(text) == null -> {
                        retries++
                        followUp = fu
                        say((if (greek) "Συγγνώμη, δεν κατάλαβα. " else "Sorry, I didn't catch that. ") + Calling.whichSpeech(fu.said, fu.choices, greek), greek, listenAfter = true)
                        return
                    }
                    else -> retries = 0 // a new command: fall through
                }
            }
            is FollowUp.MessageBody -> when {
                Assistant.isNo(text) && text.trim().split(Regex("\\s+")).size <= 2 -> { convo = null; say(if (greek) "Εντάξει." else "Okay.", greek); return }
                else -> { writeTo(fu.contact, text.trim().replaceFirstChar { it.uppercaseChar() }, heard = text, greek = greek); return }
            }
            is FollowUp.ConfirmMessage -> when {
                // Only a clear yes sends: "okay, don't send it" must never send.
                Messaging.isSendYes(text) -> { sendMessage(fu.message, greek); return }
                Messaging.isSendNo(text) -> { convo = null; say(if (greek) "Εντάξει, δεν το στέλνω." else "Okay, I won't send it.", greek); return }
                else -> Unit // a new command: fall through (nothing is sent)
            }
            is FollowUp.Scope -> {
                val sc = Series.answer(text)
                when {
                    sc != null -> { retries = 0; pickScope(fu.ask, sc, heard = text, greek = greek); return }
                    Assistant.isNo(text) -> {
                        retries = 0
                        convo = null
                        say(if (greek) "Εντάξει, δεν άλλαξα τίποτα." else "Okay, I've left it as it is.", greek)
                        return
                    }
                    retries < 1 && text.trim().split(Regex("\\s+")).size <= 4 -> {
                        retries++
                        followUp = fu
                        say((if (greek) "Συγγνώμη, δεν κατάλαβα. " else "Sorry, I didn't catch that. ") + Series.question(fu.ask, greek), greek, listenAfter = true)
                        return
                    }
                    else -> retries = 0 // a new command: fall through (nothing changed)
                }
            }
            is FollowUp.ConfirmCall -> when {
                Messaging.isSendYes(text) -> { dial(fu.contact, heard = text, greek = greek); return }
                Messaging.isSendNo(text) -> { convo = null; say(if (greek) "Εντάξει, δεν καλώ." else "Okay, I won't call.", greek); return }
                else -> Unit // a new command: fall through
            }
            else -> Unit
        }
        val f = form
        if (fu != null && f != null) {
            when (fu) {
                is FollowUp.Clarify -> {
                    val c = f.parse?.clarifications?.getOrNull(fu.index)
                    val opt = c?.let { Assistant.resolve(text, it, LocalDateTime.now()) }
                    when {
                        opt != null -> { retries = 0; answer(fu.index, opt); nextStep(greek); return }
                        Assistant.isNo(text) -> { dismissForm(); say(if (greek) "Εντάξει, ακυρώθηκε." else "Okay, cancelled.", greek); return }
                        retries < 1 && c != null -> {
                            retries++
                            followUp = fu
                            say((if (greek) "Συγγνώμη, δεν κατάλαβα. " else "Sorry, I didn't catch that. ") + ReadBack.question(c, greek), greek, listenAfter = true)
                            return
                        }
                        else -> { retries = 0; return } // leave the card open for tapping
                    }
                }
                FollowUp.ConfirmWrap, is FollowUp.PickContact, is FollowUp.ConfirmCall, FollowUp.AlarmTime, is FollowUp.Scope,
                is FollowUp.MessageBody, is FollowUp.ConfirmMessage -> Unit
                FollowUp.ConfirmSave -> {
                    when {
                        Assistant.isYes(text) -> { save(); return }
                        Assistant.isNo(text) -> { say(if (greek) "Εντάξει. Αλλάξτε ό,τι θέλετε." else "Okay. Change anything you like.", greek); return }
                        else -> { dismissForm() } // a new command: fall through
                    }
                }
            }
        }
        retries = 0
        if (VoiceCommands.isHelpRequest(text)) {
            lastWasNews = false
            convo = null
            openVoiceHelp()
            say(VoiceCommands.openSpeech(greek), greek)
            return
        }
        if (Briefing.isBriefRequest(text)) { lastWasNews = false; briefing(); return }
        if (NewsSpeech.isNewsRequest(text) || NewsSpeech.isMoreNews(text, afterNews = lastWasNews)) { news(heard = text, speak = true); return }
        lastWasNews = false
        WeatherSpeech.parse(text, LocalDateTime.now())?.let { weather(it, heard = text); return }
        Clock.parse(text)?.let { clock(it, heard = text); return }
        Places.parse(text)?.let { placeReminder(it, heard = text, greek = greek); return }
        Messaging.parse(text)?.let { startMessage(it, heard = text, greek = greek); return }
        Lists.parse(text)?.let { if (listCommand(it, heard = text)) return }
        Calling.parse(text)?.let { if (startCall(it, heard = text, greek = greek)) return }
        interpretAndShow(text, greek)
    }

    private fun interpretAndShow(text: String, greek: Boolean) {
        val reply = Assistant.interpret(text, entries.value, LocalDateTime.now(), defaultReminder, taskReminderTime, smart.personalLeadDays)
        when (reply) {
            is Reply.Create -> {
                convo = null
                form = FormState(draft = reply.parse.draft, parse = reply.parse)
                nextStep(reply.parse.greek || greekUi)
            }
            is Reply.Answer -> {
                convo = Convo(heard = text, reply = reply.speech, answer = reply)
                // Day recap asked "Shall I move them to tomorrow?": a yes is handled like the end-of-day wrap.
                // Only when the question was actually spoken, so a later "OK ..." can't move tasks by surprise.
                val ask = reply.offerMove && readBack
                if (ask) followUp = FollowUp.ConfirmWrap
                say(reply.speech, greek, listenAfter = ask)
            }
            is Reply.Act -> {
                apply(reply.change)
                convo = Convo(heard = text, reply = reply.speech, act = reply)
                message = UiMessage(reply.speech, undoLabel) { apply(reply.undo) }
                say(reply.speech, greek)
            }
            is Reply.AskScope -> {
                followUp = FollowUp.Scope(reply.ask)
                convo = Convo(heard = text, reply = reply.speech, scope = reply.ask, scopeGreek = greek)
                say(reply.speech, greek, listenAfter = true)
            }
            is Reply.NotFound -> {
                convo = Convo(heard = text, reply = reply.speech, failed = true)
                say(reply.speech, greek)
            }
        }
    }

    /** After a create or an answered question: ask the next question, auto-save, or ask to save. */
    private fun nextStep(greek: Boolean) {
        val f = form ?: return
        val p = f.parse ?: return
        val today = LocalDate.now()
        val q = f.firstOpenQuestion()
        if (q != null) {
            followUp = FollowUp.Clarify(q)
            say(ReadBack.question(p.clarifications[q], greek), greek, listenAfter = true)
            return
        }
        // A promise with its deadline settled is clear too (it has no time of day).
        val clear = f.draft.title.isNotBlank() && ((f.draft.time != null && !p.dateImplicit) || f.draft.promise)
        if (autoSave && clear) {
            save(spokenGreek = greek)
            return
        }
        if (readBack) {
            followUp = FollowUp.ConfirmSave
            say(ReadBack.summary(f.draft, today, greek) + (if (greek) " Να το αποθηκεύσω;" else " Shall I save it?"), greek, listenAfter = true)
        }
    }

    /** Listening failed: drop the question, except a message or call still waiting for its yes on screen. */
    fun onListeningFailed() {
        if (followUp !is FollowUp.ConfirmMessage && followUp !is FollowUp.ConfirmCall) followUp = null
    }

    /** The answer to "Just this one, or all of them?", said or tapped in the assistant overlay. */
    fun pickScope(ask: SeriesAsk, scope: SeriesScope, heard: String = convo?.heard.orEmpty(), greek: Boolean = convo?.scopeGreek ?: greekUi) {
        if (followUp is FollowUp.Scope) followUp = null
        val r = Assistant.applyScope(ask, scope, LocalDateTime.now(), greek)
        apply(r.change)
        convo = Convo(heard = heard, reply = r.speech, act = r)
        message = UiMessage(r.speech, undoLabel) { apply(r.undo) }
        say(r.speech, greek)
    }

    fun undo(a: Reply.Act) {
        apply(a.undo)
        convo = null
        message = UiMessage(ui("Undone", "Αναιρέθηκε"))
    }

    fun dismissConvo() {
        convo = null
        if (followUp is FollowUp.PickContact || followUp is FollowUp.ConfirmCall || followUp is FollowUp.MessageBody ||
            followUp is FollowUp.ConfirmMessage || followUp == FollowUp.AlarmTime || followUp is FollowUp.Scope
        ) followUp = null
    }

    // ---------- Voice commands list ----------
    /** Where Back goes from the Voice commands list (Settings when opened from there). */
    private var helpReturn = Screen.HOME

    fun openVoiceHelp(from: Screen = screen) {
        helpReturn = if (from == Screen.VOICE_HELP) helpReturn else from
        screen = Screen.VOICE_HELP
    }

    /** Back from any secondary screen. */
    fun back() {
        if (screen == Screen.SETTINGS) {
            SettingsMenu.back(settingsPage)?.let { settingsPage = it; return }
        }
        screen = if (screen == Screen.VOICE_HELP) helpReturn else Screen.HOME
        if (screen != Screen.SETTINGS) settingsPage = SettingsPage.MENU
    }

    /** Which Settings page is open: the menu of groups, or one group. */
    var settingsPage by mutableStateOf(SettingsPage.MENU)

    fun openSettings(page: SettingsPage = SettingsPage.MENU) { settingsPage = page; screen = Screen.SETTINGS }

    // =====================================================================
    // Welcome cards, "What's new" and "What Vektor can do"
    // =====================================================================
    /** The intro on screen, or null. */
    var intro by mutableStateOf<IntroState?>(null)
        private set

    /**
     * Once per app start: the welcome cards on a new install, or "What's new" after an update.
     * [current] is this version's versionCode; [freshInstall] says the app was installed, not updated.
     */
    fun checkIntro(current: Int, freshInstall: Boolean) {
        val seen = prefs.introSeenVersion
        val fresh = freshInstall && entries.value.isEmpty()
        when (Intro.decide(current, seen, fresh)) {
            IntroKind.WELCOME -> intro = IntroState(IntroKind.WELCOME, current)
            IntroKind.WHATS_NEW -> intro = IntroState(IntroKind.WHATS_NEW, current, notes = Intro.whatsNew(seen, current))
            // Nothing to show: remember this version so a later update compares against it.
            null -> if (seen < current) prefs.introSeenVersion = current
        }
    }

    /** From Settings: the welcome cards again. */
    fun openWelcome() { intro = IntroState(IntroKind.WELCOME, 0, fromSettings = true) }

    /** From Settings: every version's notes, newest first. */
    fun openWhatsNew() { intro = IntroState(IntroKind.WHATS_NEW, 0, notes = Intro.releases, fromSettings = true) }

    /** Skip, Get started or Got it: the card never comes back for this version (Settings can still open it). */
    fun closeIntro() {
        val i = intro ?: return
        if (i.version > prefs.introSeenVersion) prefs.introSeenVersion = i.version
        intro = null
    }

    // Declared after [intro], so its state exists when this runs.
    init {
        // Welcome or What's new, once per start. Not when the app was opened for a voice command
        // or from a notification: it shows the next time Vektor is opened normally.
        val launchedForAction = LaunchSignals.voice || LaunchSignals.briefing || LaunchSignals.news ||
            LaunchSignals.wrap || LaunchSignals.call != null
        if (!launchedForAction) runCatching { checkIntro(AppVersion.code(getApplication()), AppVersion.freshInstall(getApplication())) }
    }

    /** "What Vektor can do" from the What's new card. */
    fun introToWelcome() {
        val i = intro ?: return
        if (i.version > prefs.introSeenVersion) prefs.introSeenVersion = i.version
        intro = IntroState(IntroKind.WELCOME, 0, fromSettings = true)
    }

    // =====================================================================
    // "+" Add sheet
    // =====================================================================
    var addMenuOpen by mutableStateOf(false)

    fun openAddMenu() { convo = null; addMenuOpen = true }
    fun closeAddMenu() { addMenuOpen = false }

    /** From the Add sheet: the form set up for [kind], or the list for shopping and notes. */
    fun addNew(kind: AddKind) {
        addMenuOpen = false
        convo = null
        AddMenu.list(kind)?.let { list -> listFocus = true; openLists(list); return }
        val d = AddMenu.draft(kind, LocalDate.now(), LocalDateTime.now(), defaultReminder, taskReminderTime, smart.personalLeadDays) ?: return
        form = FormState(draft = d, heading = kind.heading(uiGreek))
    }

    /** The Add sheet's "type a sentence" link: Quick add. */
    fun addBySentence() { addMenuOpen = false; openQuickAdd() }

    /** Put the cursor in the list's input once, when the list was opened from the Add sheet. */
    var listFocus by mutableStateOf(false)

    // =====================================================================
    // Contacts check for the Call button on Next up
    // =====================================================================
    private val contactChecks = java.util.concurrent.ConcurrentHashMap<String, Pair<Boolean, Long>>()

    /**
     * Whether [name] matches someone in the phone's contacts. False without contacts access.
     * Read off the main thread and kept for 10 minutes; nothing leaves the phone.
     */
    suspend fun hasContact(name: String): Boolean {
        val now = System.currentTimeMillis()
        contactChecks[name]?.let { (ok, at) -> if (now - at < 10 * 60_000L) return ok }
        val ctx = getApplication<Application>()
        val ok = withContext(Dispatchers.IO) {
            runCatching { PhoneCalls.canReadContacts(ctx) && Calling.find(name, PhoneCalls.contacts(ctx)) != ContactMatch.None }.getOrDefault(false)
        }
        contactChecks[name] = ok to now
        return ok
    }

    // =====================================================================
    // Deck home
    // =====================================================================
    fun changeDeckHome(b: Boolean) { deckHome = b; extras.deckHome = b }

    /** Settings → Home screen → Animated tiles. */
    var animatedTiles by mutableStateOf(extras.animatedTiles)
        private set
    fun changeAnimatedTiles(b: Boolean) { animatedTiles = b; extras.animatedTiles = b }

    /** Settings → Home screen → Hide empty tiles. */
    var hideEmptyTiles by mutableStateOf(extras.hideEmptyTiles)
        private set
    fun changeHideEmptyTiles(b: Boolean) { hideEmptyTiles = b; extras.hideEmptyTiles = b }

    fun changeDeckLayout(l: DeckLayout) { deckLayout = l; extras.deckLayout = l.encode() }

    /** Day / Week / Month, from the Deck. */
    fun openCalendar(day: LocalDate? = null) {
        if (day != null) { selectedDate = day; changeView(ViewMode.DAY) }
        convo = null
        screen = Screen.CALENDAR
    }

    /** The Clock app took the timer: remember when it rings, for the timer tile. */
    fun timerStarted(r: ClockRequest.Timer) {
        val now = System.currentTimeMillis()
        timers = Deck.active(timers, now) + RunningTimer(now + r.seconds * 1000L, r.label, r.seconds)
        extras.timersJson = Deck.encodeTimers(timers)
    }

    /** Timer chip on the tile: same as saying "timer 10 minutes". */
    fun startTimer(minutes: Int) = clock(ClockRequest.Timer(minutes * 60, null, greekUi), heard = "")

    fun showTimers() { extraEffect = ExtraEffect.ShowTimers() }

    /**
     * The ✕ on the timer tile. Android gives apps no way to read or stop the Clock app's timers, so a timer
     * stopped there keeps counting here until it is cleared. Clearing it here doesn't stop it in the Clock
     * app, so the message offers to open it.
     */
    fun clearTimer(t: RunningTimer) {
        timers = Deck.without(timers, t, System.currentTimeMillis())
        extras.timersJson = Deck.encodeTimers(timers)
        message = UiMessage(ui("Timer cleared from Vektor", "Το χρονόμετρο βγήκε από το Vektor"), ui("Open Clock", "Ρολόι")) { showTimers() }
    }

    private var forecastTriedAt = 0L
    /** True while the weather is being downloaded (the refresh button spins). */
    var forecastLoading by mutableStateOf(false)
        private set

    /**
     * Loads today's forecast for the weather tile: from the phone when it's under an hour old, else
     * downloaded again (online only while Weather is on). Offline, the last forecast stays on the tile.
     * [force] = the refresh button: download now, and say so if it fails.
     */
    fun refreshForecast(force: Boolean = false) {
        val ctx = getApplication<Application>()
        if (!weatherInBriefing || WeatherStore.spot(ctx) == null) { forecast = null; return }
        if (forecastLoading) return
        forecastLoading = true
        forecastTriedAt = System.currentTimeMillis()
        if (force) WeatherStore.refreshSpot(ctx)
        viewModelScope.launch {
            try {
                val started = LocalDateTime.now().minusSeconds(2)
                val f = withContext(Dispatchers.IO) { runCatching { WeatherStore.forecast(ctx, force = force) }.getOrNull() }
                // Keep what's on the tile when the download fails and nothing is cached.
                if (f != null || forecast?.on(LocalDate.now()) == null) forecast = f
                if (force && (f == null || f.fetchedAt.isBefore(started))) {
                    message = UiMessage(ui("Couldn't update the weather. Check your connection.", "Δεν έγινε ενημέρωση του καιρού. Ελέγξτε τη σύνδεση."))
                }
            } finally {
                forecastLoading = false
            }
        }
    }

    /** The weather tile's refresh button: today's weather downloaded now (repeated taps within 30 s reuse it). */
    fun refreshWeatherNow() {
        if (!weatherInBriefing) { changeWeatherInBriefing(true); refreshForecast(); return }
        if (!WeatherFreshness.manualAllowed(forecast?.fetchedAt, LocalDateTime.now())) return
        refreshForecast(force = true)
    }

    /** Tap on the weather tile: today's weather out loud. */
    fun weatherToday() {
        if (!weatherInBriefing) { changeWeatherInBriefing(true); refreshForecast(); return }
        weather(WeatherAsk(LocalDate.now(), aboutRain = false, greek = greekUi, dateSaid = false), heard = "")
    }

    /**
     * "Running late" on the Next up tile. With a person in the title ("Lunch with Eleni") it writes to
     * them, read back first as always; otherwise Messages opens with the text and you pick who.
     */
    fun runningLate(e: Entry) {
        val greek = greekUi || Assistant.isGreek(e.title)
        val body = Deck.lateText(greek)
        val who = Deck.personOf(e.title)
        if (who != null) startMessage(MessageRequest("$who $body", name = who, body = body, greek = greek), heard = "", greek = greek)
        else extraEffect = ExtraEffect.OpenSms(body)
    }

    fun directions(e: Entry) { e.location?.let { extraEffect = ExtraEffect.OpenMap(it) } }

    /** "Call" on the Next up tile. */
    fun callAbout(e: Entry) { Deck.personOf(e.title)?.let { callByName(it) } }

    /** Read an example aloud, so you hear how to say it (always, even with Talk back off). */
    fun speakExample(text: String, greek: Boolean) { effect = SpeakEffect(text, greek, listenAfter = false) }

    /** Ask a question from the list as if it was said (questions only: they never change anything). */
    fun tryExample(text: String) {
        screen = Screen.HOME
        onUtterance(text)
    }

    // =====================================================================
    // Weather
    // =====================================================================
    /** "What's the weather tomorrow?" Asks for the rough location the first time. */
    private fun weather(ask: WeatherAsk, heard: String) {
        val ctx = getApplication<Application>()
        val greek = ask.greek || greekUi
        if (WeatherStore.spot(ctx) == null && !WeatherStore.hasLocationPermission(ctx)) {
            val t = WeatherSpeech.noPlaceSpeech(greek)
            convo = Convo(heard = heard, reply = t)
            extraEffect = ExtraEffect.NeedLocation(places = false, retry = heard)
            return
        }
        WeatherStore.refreshSpot(ctx)
        val waiting = Convo(heard = heard, reply = if (greek) "Κοιτάζω τον καιρό…" else "Checking the weather…")
        convo = waiting
        viewModelScope.launch {
            // The very first time, the phone may need a moment to tell where it is.
            var tries = 0
            while (WeatherStore.spot(ctx) == null && tries++ < 10) delay(300)
            val f = withContext(Dispatchers.IO) { runCatching { WeatherStore.forecast(ctx) }.getOrNull() }
            if (convo !== waiting) return@launch
            val reply = if (WeatherStore.spot(ctx) == null) {
                if (greek) "Δεν μπορώ να βρω πού βρίσκεστε. Ανοίξτε την Τοποθεσία του τηλεφώνου και ρωτήστε ξανά."
                else "I can't tell where you are. Please turn on the phone's Location and ask again."
            } else WeatherSpeech.answer(ask.copy(greek = greek), f, LocalDateTime.now())
            convo = Convo(heard = heard, reply = reply, failed = f == null)
            say(reply, greek)
        }
    }

    /** Answer to a location request. */
    fun onLocationResult(e: ExtraEffect.NeedLocation, granted: Boolean) {
        val ctx = getApplication<Application>()
        val greek = greekUi
        if (!granted) {
            convo = Convo(
                failed = true,
                reply = if (e.places) (if (greek) "Χωρίς τοποθεσία «πάντα» το τηλέφωνο δεν μπορεί να σας θυμίσει όταν φτάνετε ή φεύγετε. Μπορείτε να την επιτρέψετε από τις Ρυθμίσεις του τηλεφώνου → Εφαρμογές → Vektor → Άδειες."
                else "Without location set to “Allow all the time”, the phone can't remind you when you arrive or leave. You can allow it in the phone's Settings → Apps → Vektor → Permissions.")
                else (if (greek) "Χωρίς την κατά προσέγγιση τοποθεσία δεν μπορώ να βρω τον καιρό." else "Without your rough location I can't get the weather."),
            )
            return
        }
        WeatherStore.refreshSpot(ctx)
        Geofences.sync(ctx)
        // The rough position arrives a moment later: then fill the weather tile.
        viewModelScope.launch {
            var tries = 0
            while (WeatherStore.spot(ctx) == null && tries++ < 10) delay(300)
            refreshForecast()
        }
        e.setPlace?.let { setPlaceHere(it); return }
        e.retry?.let { convo = null; onUtterance(it) }
    }

    fun changeWeatherInBriefing(b: Boolean) {
        weatherInBriefing = b
        extras.weatherInBriefing = b
        val ctx = getApplication<Application>()
        if (b && !WeatherStore.hasLocationPermission(ctx)) extraEffect = ExtraEffect.NeedLocation(places = false)
        refreshForecast()
    }

    // =====================================================================
    // Timers and alarms (the phone's Clock app)
    // =====================================================================
    private fun clock(r: ClockRequest, heard: String) {
        val greek = r.greek || greekUi
        when (r) {
            is ClockRequest.AlarmNoTime -> {
                followUp = FollowUp.AlarmTime
                val q = Clock.askTimeSpeech(greek)
                convo = Convo(heard = heard, reply = q)
                say(q, greek, listenAfter = true)
            }
            is ClockRequest.AlarmOnDay -> {
                // Another day or a repeat: a Vektor reminder at that time, shown for a check as usual.
                followUp = null
                convo = null
                form = FormState(draft = r.parse.draft, parse = r.parse)
                nextStep(greek)
            }
            is ClockRequest.CancelTimer -> {
                // Vektor can't stop the Clock app's timer: clear the tile and open the Clock app's timers.
                followUp = null
                val had = Deck.active(timers, System.currentTimeMillis()).isNotEmpty()
                timers = emptyList()
                extras.timersJson = Deck.encodeTimers(timers)
                val t = Clock.cancelTimerSpeech(greek, had)
                convo = Convo(heard = heard, reply = t)
                say(t, greek)
                // Leaving Vektor stops the voice, so let the short line be heard first.
                viewModelScope.launch {
                    if (readBack) delay(2500)
                    extraEffect = ExtraEffect.ShowTimers()
                }
            }
            is ClockRequest.Timer, is ClockRequest.Alarm -> {
                val t = if (r is ClockRequest.Timer) Clock.timerSpeech(r) else Clock.alarmSpeech(r as ClockRequest.Alarm)
                convo = Convo(heard = heard, reply = t)
                extraEffect = ExtraEffect.SetClock(r)
                say(t, greek)
            }
        }
    }

    /** No clock app took the timer or alarm. */
    fun onClockFailed(greek: Boolean) {
        convo = Convo(heard = convo?.heard.orEmpty(), reply = Clock.noClockSpeech(greek), failed = true)
    }

    // =====================================================================
    // Lists and notes
    // =====================================================================
    /** Returns false when it wasn't about a list after all ("I bought a present" with no such item). */
    private fun listCommand(cmd: ListCommand, heard: String): Boolean {
        val ctx = getApplication<Application>()
        val greek = cmd.greek || greekUi
        val before = Extras.lists.value
        val out = Lists.apply(cmd, before)
        if (cmd is ListCommand.Remove && cmd.soft && out.undo == null) return false
        if (out.undo != null) Extras.setLists(ctx, out.items)
        val listKey = when (cmd) {
            is ListCommand.Add -> cmd.list
            is ListCommand.Read -> cmd.list
            is ListCommand.Remove -> cmd.list
            is ListCommand.Clear -> cmd.list
            is ListCommand.Note -> Lists.NOTES
        }
        openList = listKey
        convo = Convo(
            heard = heard, reply = out.speech,
            items = if (cmd is ListCommand.Read) out.shown else emptyList(),
            itemsTitle = Lists.name(listKey, greek),
        )
        out.undo?.let { undo -> message = UiMessage(out.speech, undoLabel) { Extras.setLists(ctx, undo) } }
        say(out.speech, greek)
        return true
    }

    fun openLists(list: String = openList) { openList = list; convo = null; screen = Screen.LISTS }

    fun addListItems(list: String, text: String) {
        if (text.isBlank()) return
        val ctx = getApplication<Application>()
        val cmd = if (list == Lists.NOTES) ListCommand.Note(text.trim().replaceFirstChar { it.titlecase() }, greekUi)
        else ListCommand.Add(list, Lists.items(text), greekUi)
        Extras.setLists(ctx, Lists.apply(cmd, Extras.lists.value).items)
    }

    fun removeListItem(item: ListItem) {
        val ctx = getApplication<Application>()
        val before = Extras.lists.value
        Extras.setLists(ctx, before.filterNot { it.id == item.id })
        message = UiMessage(ui("Removed ", "Αφαιρέθηκε: ") + item.text, undoLabel) { Extras.setLists(ctx, before) }
    }

    fun clearList(list: String) {
        val ctx = getApplication<Application>()
        val before = Extras.lists.value
        Extras.setLists(ctx, before.filterNot { it.list == list })
        message = UiMessage(ui("Cleared ", "Καθαρίστηκε: ") + Lists.name(list, uiGreek), undoLabel) { Extras.setLists(ctx, before) }
    }

    // =====================================================================
    // Place reminders
    // =====================================================================
    private fun placeReminder(r: PlaceReminder, heard: String, greek: Boolean) {
        val ctx = getApplication<Application>()
        val before = Extras.placeReminders.value
        Extras.setPlaceReminders(ctx, before + r)
        val placeSet = extras.point(r.place) != null
        val t = Places.savedSpeech(r, greek, placeSet)
        convo = Convo(heard = heard, reply = t)
        message = if (placeSet) UiMessage(ui("Place reminder saved", "Η υπενθύμιση τοποθεσίας αποθηκεύτηκε"), undoLabel) { Extras.setPlaceReminders(ctx, before) }
        else UiMessage(ui("Set ${Places.placeName(r.place, false).lowercase()} in Settings", "Ορίστε το μέρος (${Places.placeName(r.place, true).lowercase()}) στις Ρυθμίσεις"), ui("Settings", "Ρυθμίσεις")) { openSettings(SettingsPage.MODES) }
        say(t, greek)
        if (!Geofences.canWatch(ctx)) extraEffect = ExtraEffect.NeedLocation(places = true)
    }

    fun removePlaceReminder(r: PlaceReminder) {
        val ctx = getApplication<Application>()
        val before = Extras.placeReminders.value
        Extras.setPlaceReminders(ctx, before.filterNot { it.id == r.id })
        message = UiMessage(ui("Removed", "Αφαιρέθηκε"), undoLabel) { Extras.setPlaceReminders(ctx, before) }
    }

    fun placePoint(p: Place) = extras.point(p)

    /** Ask the phone again to watch the places (after turning Location on, for example). */
    fun retryPlaceReminders() {
        Geofences.sync(getApplication<Application>())
    }

    /** "Set home here": the phone's current position becomes home (or work). */
    fun setPlaceHere(p: Place) {
        val ctx = getApplication<Application>()
        if (!Geofences.canWatch(ctx)) { extraEffect = ExtraEffect.NeedLocation(places = true, setPlace = p); return }
        message = UiMessage(ui("Finding where you are…", "Εντοπίζω πού βρίσκεστε…"))
        Geofences.here(ctx) { pt ->
            if (pt == null) {
                message = UiMessage(ui("Couldn't tell where you are. Turn on Location and try again.", "Δεν βρέθηκε η θέση σας. Ενεργοποιήστε την Τοποθεσία και δοκιμάστε ξανά."))
            } else {
                extras.setPoint(p, pt)
                placesVersion++
                Geofences.sync(ctx)
                message = UiMessage(ui("${Places.placeName(p, false)} set to where you are now", "${Places.placeName(p, true)}: ορίστηκε εκεί που βρίσκεστε τώρα"))
            }
        }
    }

    fun clearPlace(p: Place) {
        val ctx = getApplication<Application>()
        extras.setPoint(p, null)
        placesVersion++
        Geofences.sync(ctx)
    }

    // =====================================================================
    // Birthdays from contacts
    // =====================================================================
    fun changeContactBirthdays(b: Boolean) {
        contactBirthdays = b
        extras.contactBirthdays = b
        val ctx = getApplication<Application>()
        if (b && !ContactBirthdaySync.canRead(ctx)) { extraEffect = ExtraEffect.NeedContacts(); return }
        syncBirthdays(force = true)
    }

    fun syncBirthdays(force: Boolean = false) {
        val ctx = getApplication<Application>()
        val greek = greekUi
        viewModelScope.launch {
            contactBirthdayCount = withContext(Dispatchers.IO) { runCatching { ContactBirthdaySync.run(ctx, greek, force) }.getOrDefault(0) }
        }
    }

    /** Every time the app comes to the front: rough position for the weather, birthdays from contacts. */
    fun onResumeExtras() {
        val ctx = getApplication<Application>()
        WeatherStore.refreshSpot(ctx)
        syncBirthdays()
        refreshForecast()
        // The phone drops geofences when Location is switched off: set waiting place reminders up again.
        if (Extras.placeReminders.value.isNotEmpty()) Geofences.sync(ctx)
    }

    // =====================================================================
    // Calls
    // =====================================================================
    /**
     * "Call Maria": find her in the phone's contacts and dial. Asks which one when several fit, and
     * "Shall I call Marina?" for a near miss. Returns false when [req] was a loose «πάρε …» that isn't
     * a contact («πάρε ψωμί»), so it can be understood as something else.
     */
    private fun startCall(req: CallRequest, heard: String, greek: Boolean): Boolean {
        val ctx = getApplication<Application>()
        req.number?.let { n ->
            convo = Convo(heard = heard, reply = Calling.callingNumberSpeech(n, greek))
            callEffect = CallEffect.Dial(n)
            return true
        }
        val said = req.name ?: return false
        if (!PhoneCalls.canReadContacts(ctx)) {
            convo = Convo(heard = heard, reply = Calling.needContactsSpeech(greek))
            callEffect = CallEffect.NeedContacts(req, heard)
            return true
        }
        when (val m = Calling.find(said, PhoneCalls.contacts(ctx))) {
            is ContactMatch.One -> if (m.sure) dial(m.contact, heard, greek) else {
                followUp = FollowUp.ConfirmCall(m.contact)
                val q = Calling.confirmSpeech(m.contact, greek)
                convo = Convo(heard = heard, reply = q, contacts = listOf(m.contact))
                say(q, greek, listenAfter = true)
            }
            is ContactMatch.Several -> {
                followUp = FollowUp.PickContact(said, m.contacts)
                val q = Calling.whichSpeech(said, m.contacts, greek)
                convo = Convo(heard = heard, reply = q, contacts = m.contacts)
                say(q, greek, listenAfter = true)
            }
            ContactMatch.None -> {
                if (req.loose) return false
                val t = Calling.notFoundSpeech(said, greek)
                convo = Convo(heard = heard, reply = t, failed = true)
                say(t, greek)
            }
        }
        return true
    }

    /** Tapped in the "Which Maria?" list, or settled by voice. */
    fun dial(c: Contact, heard: String = convo?.heard.orEmpty(), greek: Boolean = greekUi) {
        followUp = null
        val number = c.bestNumber
        if (number == null) {
            convo = Convo(heard = heard, reply = Calling.noNumberSpeech(c, greek), failed = true)
            return
        }
        convo = Convo(heard = heard, reply = Calling.callingSpeech(c, greek))
        callEffect = CallEffect.Dial(number)
    }

    // ---------- messages ----------
    /** "Text Maria I'm running late": find Maria, then read it back and wait for a yes. */
    private fun startMessage(req: MessageRequest, heard: String, greek: Boolean) {
        val ctx = getApplication<Application>()
        if (!PhoneCalls.canReadContacts(ctx)) {
            convo = Convo(heard = heard, reply = Calling.needContactsSpeech(greek))
            callEffect = CallEffect.NeedContacts(CallRequest(req.name ?: req.rest, greek = greek), heard, req)
            return
        }
        val contacts = PhoneCalls.contacts(ctx)
        val split = Messaging.split(req, contacts)
        // "Text Maria tomorrow at 10": something to do later, so it becomes a task or reminder as usual.
        if (Messaging.isForLater(heard, split)) { convo = null; interpretAndShow(heard, greek); return }
        if (split == null) {
            val t = Messaging.notFoundSpeech(req.rest, greek)
            convo = Convo(heard = heard, reply = t, failed = true)
            say(t, greek)
            return
        }
        when (val m = Calling.find(split.name, contacts)) {
            is ContactMatch.One -> writeTo(m.contact, split.body, heard, greek)
            is ContactMatch.Several -> {
                followUp = FollowUp.PickContact(split.name, m.contacts, split.body, forMessage = true)
                val q = Calling.whichSpeech(split.name, m.contacts, greek)
                convo = Convo(heard = heard, reply = q, contacts = m.contacts)
                say(q, greek, listenAfter = true)
            }
            ContactMatch.None -> {
                val t = Calling.notFoundSpeech(split.name, greek)
                convo = Convo(heard = heard, reply = t, failed = true)
                say(t, greek)
            }
        }
    }

    /** Who is settled: ask what to say if nothing was said yet, otherwise read it back. */
    private fun writeTo(c: Contact, body: String, heard: String, greek: Boolean) {
        val number = c.bestNumber
        if (number == null) {
            followUp = null
            convo = Convo(heard = heard, reply = Calling.noNumberSpeech(c, greek), failed = true)
            return
        }
        if (body.isBlank()) {
            followUp = FollowUp.MessageBody(c)
            val q = Messaging.askBodySpeech(c, greek)
            convo = Convo(heard = heard, reply = q)
            say(q, greek, listenAfter = true)
            return
        }
        val pm = PendingMessage(c, number, body)
        followUp = FollowUp.ConfirmMessage(pm)
        val q = Messaging.confirmSpeech(c, body, greek)
        convo = Convo(heard = heard, reply = q, message = pm)
        // Always asked out loud, even with Talk back off: nothing is sent without a yes.
        effect = SpeakEffect(q, greek, listenAfter = true)
    }

    /** Tapped "Which Maria?" while writing a message. */
    fun pickForMessage(c: Contact) {
        val fu = followUp as? FollowUp.PickContact ?: return dial(c)
        if (!fu.forMessage) return dial(c)
        writeTo(c, fu.body.orEmpty(), heard = convo?.heard.orEmpty(), greek = greekUi)
    }

    /** The yes: tapped Send, or said "yes". */
    fun sendMessage(m: PendingMessage, greek: Boolean = greekUi) {
        followUp = null
        convo = convo?.copy(message = null)
        callEffect = CallEffect.Send(m, greek)
    }

    /** Result from the activity after sending or opening the app. */
    fun messageDone(m: PendingMessage, sent: Boolean, opened: Boolean, greek: Boolean) {
        val t = when {
            sent -> Messaging.sentSpeech(m.contact, greek)
            opened -> Messaging.openedSpeech(greek)
            else -> if (greek) "Δεν μπόρεσα να στείλω το μήνυμα." else "I couldn't send the message."
        }
        convo = Convo(heard = convo?.heard.orEmpty(), reply = t, failed = !sent && !opened)
        say(t, greek)
    }

    /** Shown while Android sends the text; the real result follows through [messageResult]. */
    fun messageSending(m: PendingMessage, greek: Boolean) {
        convo = Convo(heard = convo?.heard.orEmpty(), reply = SmsStatus.sendingSpeech(m.contact, greek))
    }

    /** Android's own answer for a text sent from the phone. */
    fun messageResult(m: PendingMessage, outcome: SmsOutcome, greek: Boolean) {
        val t = when (outcome) {
            SmsOutcome.Sent -> Messaging.sentSpeech(m.contact, greek)
            is SmsOutcome.Failed -> SmsStatus.failedSpeech(m.contact, outcome.reason, greek)
            SmsOutcome.NoAnswer -> SmsStatus.noAnswerSpeech(m.contact, greek)
        }
        convo = Convo(heard = convo?.heard.orEmpty(), reply = t, failed = outcome !is SmsOutcome.Sent)
        say(t, greek)
    }

    fun cancelMessage() {
        if (followUp is FollowUp.ConfirmMessage) followUp = null
        convo = null
    }

    /** Answer to the contacts permission request. */
    fun onContactsPermission(granted: Boolean, pending: CallEffect.NeedContacts) {
        val greek = pending.request.greek || greekUi
        pending.message?.let { msg ->
            if (granted) startMessage(msg, pending.heard, greek)
            else convo = Convo(heard = pending.heard, failed = true, reply = Calling.notFoundSpeech(msg.name ?: msg.rest, greek))
            return
        }
        when {
            granted -> if (!startCall(pending.request, pending.heard, greek)) { convo = null; interpretAndShow(pending.heard, greek) }
            // «Πάρε το ψωμί» without contacts: just the normal meaning.
            pending.request.loose && pending.heard.isNotBlank() -> { convo = null; interpretAndShow(pending.heard, greek) }
            else -> convo = Convo(
                heard = pending.heard, failed = true,
                reply = if (greek) "Χωρίς πρόσβαση στις επαφές δεν μπορώ να βρω ποιον να καλέσω. Μπορείτε να την επιτρέψετε από τις Ρυθμίσεις του τηλεφώνου."
                else "Without access to contacts I can't find who to call. You can allow it in the phone's Settings → Apps → Vektor → Permissions.",
            )
        }
    }

    /** The Call button on a reminder, when Vektor has to look the person up first. */
    fun callByName(name: String) {
        val greek = Assistant.isGreek(name) || greekUi
        val req = CallRequest(name = name, greek = greek)
        startCall(req, heard = "", greek = greek)
    }

    // =====================================================================
    // End-of-day wrap
    // =====================================================================
    /** From the evening notification: show what's open and ask by voice whether to move it to tomorrow. */
    fun wrapPrompt() {
        val items = Wrap.openItems(entries.value, LocalDate.now())
        convo = null
        wrapOpen = true
        if (Wrap.movable(items).isNotEmpty()) followUp = FollowUp.ConfirmWrap
        effect = SpeakEffect(Wrap.speech(items, greekUi), greekUi, listenAfter = Wrap.movable(items).isNotEmpty())
    }

    fun wrapMoveAll(spoken: Boolean = false, greek: Boolean = greekUi) {
        val items = Wrap.openItems(entries.value, LocalDate.now())
        wrapOpen = false
        followUp = null
        if (Wrap.movable(items).isEmpty()) return
        val (change, undo) = Wrap.moveAllToTomorrow(items, LocalDate.now())
        apply(change)
        val t = Wrap.movedSpeech(change.upserts.size, greek)
        message = UiMessage(t, undoLabel) { apply(undo) }
        if (spoken) effect = SpeakEffect(t, greek, false)
    }

    fun closeWrap() { wrapOpen = false; if (followUp == FollowUp.ConfirmWrap) followUp = null }

    /** Spoken morning game plan: meetings, the big one, free time, tasks and promises due. */
    fun briefing() {
        val now = LocalDateTime.now()
        // Counts as heard for today: a "Later" brief notification still pending is skipped.
        prefs.briefingHeardAt = now
        // Heard here, so the brief notification has done its job.
        runCatching { androidx.core.app.NotificationManagerCompat.from(getApplication<Application>()).cancel(com.tempo.planner.reminders.Notifications.BRIEFING_ID) }
        val plan = GamePlanner.build(entries.value, now, greekUi)
        val hello = if (greekUi) (if (now.hour < 12) "Καλημέρα." else "Γεια σας.")
        else (if (now.hour < 12) "Good morning." else "Hello.")
        // Hello, today's weather, the game plan; headlines follow when News is on (see withNews).
        fun go(weatherLine: String?) {
            val speech = (listOf(hello, weatherLine.orEmpty(), plan.speech) + briefingExtras(greekUi)).filter { it.isNotBlank() }.joinToString(" ")
            val answer = Reply.Answer(if (greekUi) "Το πλάνο της ημέρας" else "Today's game plan", plan.lines, speech)
            // Briefing always speaks when asked.
            withNews(heard = "", base = speech, answer = answer, speakNews = newsSpeak)
        }
        val ctx = getApplication<Application>()
        if (!weatherInBriefing || WeatherStore.spot(ctx) == null) { go(null); return }
        val waiting = Convo(reply = hello, newsLoading = newsEnabled)
        convo = waiting
        viewModelScope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { WeatherStore.forecast(ctx) }.getOrNull() }
            if (convo !== waiting) return@launch // closed meanwhile
            go(WeatherSpeech.briefingLine(f, LocalDateTime.now(), greekUi))
        }
    }

    /**
     * Headlines on their own: from the headlines notification, "what's the news?" or "more news".
     * Each time gives the next headlines (as many as chosen) you haven't heard yet (downloaded fresh), and says when there are none.
     */
    fun news(heard: String = "", speak: Boolean = newsSpeak) {
        val greek = greekUi
        if (!newsEnabled) {
            val t = if (greek) "Οι ειδήσεις είναι απενεργοποιημένες. Ενεργοποιήστε τις στις Ρυθμίσεις."
            else "News is turned off. You can turn it on in Settings."
            convo = Convo(heard = heard, reply = t)
            effect = SpeakEffect(t, greek, listenAfter = false)
            return
        }
        val again = lastWasNews
        val ctx = getApplication<Application>()
        val waiting = Convo(heard = heard, newsLoading = true)
        convo = waiting
        viewModelScope.launch {
            val page = withContext(Dispatchers.IO) { runCatching { NewsStore.next(ctx) }.getOrNull() }
            if (convo !== waiting) return@launch // closed meanwhile
            val reply = when {
                page == null || page.offline ->
                    if (greek) "Δεν μπόρεσα να φέρω ειδήσεις τώρα. Ελέγξτε τη σύνδεση και δοκιμάστε ξανά."
                    else "I couldn't get the headlines right now. Please check your connection and try again."
                page.nothingNew ->
                    if (greek) "Δεν υπάρχουν νέοι τίτλοι από την τελευταία φορά. Δοκιμάστε ξανά αργότερα."
                    else "No new headlines since last time. Try again a bit later."
                again -> if (greek) "Οι επόμενοι τίτλοι." else "Here are the next headlines."
                else -> if (greek) "Οι τελευταίοι τίτλοι ειδήσεων." else "Here are the latest headlines."
            }
            val news = page?.headlines.orEmpty()
            convo = Convo(heard = heard, reply = reply, news = news)
            lastWasNews = news.isNotEmpty() || page?.nothingNew == true
            val newsTalk = if (speak) NewsSpeech.speech(news, greek).removePrefix("Here are the headlines. ").removePrefix("Οι τίτλοι ειδήσεων. ") else ""
            effect = SpeakEffect(listOf(reply, newsTalk).filter { it.isNotBlank() }.joinToString(" "), greek, listenAfter = false)
        }
    }

    /** The last thing shown was headlines, so a bare "more" means more news. */
    private var lastWasNews = false

    /**
     * The briefing: [base] (your day) plus this morning's headlines, downloaded if needed
     * (a few seconds at most). If that fails, the rest still works.
     */
    private fun withNews(heard: String, base: String, answer: Reply.Answer?, speakNews: Boolean) {
        val greek = greekUi
        if (!newsEnabled) {
            convo = Convo(heard = heard, reply = base, answer = answer)
            effect = SpeakEffect(base, greek, listenAfter = false)
            return
        }
        val ctx = getApplication<Application>()
        val waiting = Convo(heard = heard, reply = base, answer = answer, newsLoading = true)
        convo = waiting
        viewModelScope.launch {
            val news = withContext(Dispatchers.IO) { runCatching { NewsStore.briefing(ctx) }.getOrDefault(emptyList()) }
            if (convo !== waiting) return@launch // closed meanwhile
            convo = Convo(heard = heard, reply = base, answer = answer, news = news)
            lastWasNews = news.isNotEmpty()
            val newsTalk = if (speakNews) NewsSpeech.speech(news, greek) else ""
            effect = SpeakEffect(listOf(base, newsTalk).filter { it.isNotBlank() }.joinToString(" "), greek, listenAfter = false)
        }
    }

    /** Extra spoken sections appended after the game plan (hook for e.g. news headlines). */
    private fun briefingExtras(greek: Boolean): List<String> = emptyList()

    private fun apply(c: Change) {
        val ctx = getApplication<Application>()
        c.deletes.forEach { Repo.delete(ctx, it) }
        c.upserts.forEach { Repo.upsert(ctx, it) }
    }

    // =====================================================================
    // Forms
    // =====================================================================
    fun newManual() { convo = null; form = FormState(draft = Draft(date = selectedDate, taskReminderTime = null)) }

    /** "+ New promise" on the Promises screen: what, to whom, by when. Nudged at the usual task reminder time. */
    fun newPromise() { convo = null; form = FormState(draft = Commitments.newDraft(LocalDate.now(), taskReminderTime)) }

    /** Typed text in quick add: same understanding as voice, but no speaking. */
    fun parseTyped(text: String) {
        if (VoiceCommands.isHelpRequest(text)) { form = null; openVoiceHelp(); return }
        if (Briefing.isBriefRequest(text)) { form = null; briefing(); return }
        val r = Assistant.interpret(text, entries.value, LocalDateTime.now(), defaultReminder, taskReminderTime, smart.personalLeadDays)
        if (r is Reply.Create) form = FormState(draft = r.parse.draft, parse = r.parse)
        else { form = null; onUtterance(text) }
    }

    fun edit(e: Entry, occurrence: LocalDate? = null) {
        convo = null
        val occ = if (e.isRecurring) occurrence else null
        form = FormState(draft = Commitments.forForm(Draft.from(e, occ)), existing = e, occurrence = occ)
    }

    fun updateDraft(f: (Draft) -> Draft) { form = form?.let { it.copy(draft = f(it.draft)) } }

    fun answer(index: Int, option: ClarOption) {
        val f = form ?: return
        val p = f.parse ?: return
        form = f.copy(draft = com.tempo.planner.core.VoiceParser.apply(p, f.draft, option), answered = f.answered + (index to option.label))
    }

    fun dismissForm() { form = null; followUp = null }

    fun save(spokenGreek: Boolean? = null) {
        val f0 = form ?: return
        if (!f0.canSave) return
        val f = f0.copy(draft = Commitments.finish(f0.draft, f0.existing))
        followUp = null
        val ctx = getApplication<Application>()
        val ex = f.existing
        val occ = f.occurrence
        if (ex != null && occ != null && f.isRecurringEdit) {
            // A repeat opened from one day: nothing changed closes it; otherwise ask which ones to change.
            if (f.draft == Draft.from(ex, occ)) { form = null; return }
            scopeQuestion = ScopeQuestion(ex, occ, saving = true)
            return
        }
        val saved = f.draft.toEntry(ex)
        Repo.upsert(ctx, saved)
        afterSave(saved, if (ex != null) Change(upserts = listOf(ex)) else Change(deletes = listOf(saved.id)), spokenGreek)
    }

    /** Save the form's change to a repeat for the scope picked in [scopeQuestion]. */
    private fun saveScoped(scope: SeriesScope) {
        val f = form ?: return
        val ex = f.existing ?: return
        val occ = f.occurrence ?: return
        val r = Series.change(ex, occ, scope, f.draft.toEntry(ex))
        apply(r.change)
        afterSave(r.updated ?: ex, r.undo, null)
    }

    private fun afterSave(saved: Entry, undo: Change, spokenGreek: Boolean?) {
        form = null
        selectedDate = saved.nextOccurrence(LocalDate.now()) ?: saved.date
        val next = saved.nextReminder(LocalDateTime.now())
        val fmt = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", AppLanguage.locale(uiGreek))
        // Always say WHEN it was saved for, so a misheard time is obvious at a glance.
        val whenText = saved.time?.let { ui("Saved for ", "Αποθηκεύτηκε για ") + LocalDateTime.of(saved.nextOccurrence(LocalDate.now()) ?: saved.date, it).format(fmt) } ?: ui("Saved", "Αποθηκεύτηκε")
        val text = when {
            next != null -> "$whenText · " + ui("reminder ", "υπενθύμιση ") + next.second.format(DateTimeFormatter.ofPattern("HH:mm"))
            saved.hasReminder -> "$whenText · " + ui("that time has already passed", "η ώρα αυτή έχει ήδη περάσει")
            else -> whenText
        }
        message = UiMessage(text, undoLabel) { apply(undo) }
        if (spokenGreek != null) say(ReadBack.saved(Draft.from(saved), LocalDate.now(), spokenGreek), spokenGreek)
    }

    fun delete() {
        val f = form ?: return
        val e = f.existing ?: return
        val occ = f.occurrence
        if (e.isRecurring && occ != null) { scopeQuestion = ScopeQuestion(e, occ, saving = false); return }
        Repo.delete(getApplication(), e.id)
        form = null
        message = UiMessage(ui("Deleted", "Διαγράφηκε"), undoLabel) { Repo.upsert(getApplication(), e) }
    }

    /** A repeat waiting for "Just this one, or all of them?" (swipe, or the form's Delete / Save). */
    var scopeQuestion by mutableStateOf<ScopeQuestion?>(null)
        private set

    /** The answer from the dialog; null = Cancel (nothing changes, the form stays open). */
    fun answerScope(scope: SeriesScope?) {
        val q = scopeQuestion ?: return
        scopeQuestion = null
        if (scope == null) return
        if (q.saving) { saveScoped(scope); return }
        val r = Series.delete(q.entry, q.date, scope)
        apply(r.change)
        if (form?.existing?.id == q.entry.id) form = null
        val what = when (Series.effective(q.entry, q.date, scope)) {
            SeriesScope.THIS -> ui("Removed this one", "Αφαιρέθηκε αυτό")
            SeriesScope.FOLLOWING -> ui("Removed this and the following", "Αφαιρέθηκαν αυτό και τα επόμενα")
            SeriesScope.ALL -> ui("Deleted all", "Διαγράφηκαν όλα")
        }
        message = UiMessage("$what · ${q.entry.title}", undoLabel) { apply(r.undo) }
    }

    // ----- list gestures -----
    fun setDone(e: Entry, date: LocalDate, done: Boolean) {
        Repo.setDone(getApplication(), e.id, date, done)
        if (done) message = UiMessage(ui("Completed · ", "Ολοκληρώθηκε · ") + e.title, undoLabel) { Repo.setDone(getApplication(), e.id, date, false) }
    }

    fun swipeDelete(e: Entry, date: LocalDate) {
        if (e.isRecurring) {
            scopeQuestion = ScopeQuestion(e, date, saving = false)
        } else {
            Repo.delete(getApplication(), e.id)
            message = UiMessage(ui("Deleted · ", "Διαγράφηκε · ") + e.title, undoLabel) { Repo.upsert(getApplication(), e) }
        }
    }

    /** Swipe → Tomorrow: a one-off entry moves a day later (repeating ones aren't offered this). */
    fun moveToNextDay(e: Entry, from: LocalDate) {
        if (e.isRecurring) return
        moveTo(e, from.plusDays(1))
    }

    /** Show the swipe hint until a few long swipes have been used. */
    var showSwipeHint by mutableStateOf(prefs.swipesUsed < SWIPE_HINT_UNTIL)
        private set

    fun swipeUsed() {
        val n = prefs.swipesUsed + 1
        runCatching { prefs.swipesUsed = n }
        if (n >= SWIPE_HINT_UNTIL) showSwipeHint = false
    }

    // ----- quick add -----
    /** The Quick add sheet is open, with this text to start from. */
    var quickAdd by mutableStateOf<String?>(null)
        private set

    fun openQuickAdd(text: String = "") { convo = null; quickAdd = text }
    fun closeQuickAdd() { quickAdd = null }

    /** Save from Quick add, or open the full form when something still needs answering. */
    fun quickSave(r: QuickAdd.Result) {
        quickAdd = null
        if (r.needsForm) { form = FormState(draft = r.draft, parse = r.parse); return }
        form = FormState(draft = r.draft)
        save()
    }

    /** "More options": the full form with everything filled in so far. */
    fun quickMore(r: QuickAdd.Result?) {
        quickAdd = null
        form = when {
            r == null || r.draft.title.isBlank() -> FormState(draft = Draft(date = selectedDate, taskReminderTime = null))
            r.needsForm -> FormState(draft = r.draft, parse = r.parse)
            else -> FormState(draft = r.draft)
        }
    }

    fun moveTo(e: Entry, date: LocalDate) {
        Repo.upsert(getApplication(), e.copy(date = date))
        message = UiMessage(ui("Moved to ", "Μετακινήθηκε: ") + date.format(DateTimeFormatter.ofPattern("EEE d MMM", AppLanguage.locale(uiGreek))), undoLabel) {
            Repo.upsert(getApplication(), e)
        }
    }

    fun testReminder(seconds: Int) {
        Reminders.scheduleTest(getApplication(), seconds)
        message = UiMessage(if (seconds < 60) ui("Test reminder in $seconds s — lock the phone now", "Δοκιμαστική υπενθύμιση σε $seconds δλ — κλειδώστε τώρα το τηλέφωνο") else ui("Test reminder in ${seconds / 60} min — fold & lock the phone", "Δοκιμαστική υπενθύμιση σε ${seconds / 60} λεπτά — κλείστε και κλειδώστε το τηλέφωνο"))
    }
}
