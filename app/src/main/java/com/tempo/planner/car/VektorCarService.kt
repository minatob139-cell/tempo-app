package com.tempo.planner.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.tempo.planner.calls.PhoneCalls
import com.tempo.planner.core.CarAsk
import com.tempo.planner.core.CarPhone
import com.tempo.planner.core.CarSettings
import com.tempo.planner.core.Contact
import com.tempo.planner.core.ListItem
import com.tempo.planner.data.AppLang
import com.tempo.planner.data.Extras
import com.tempo.planner.data.Prefs
import com.tempo.planner.data.Repo
import com.tempo.planner.data.SmartPrefs
import com.tempo.planner.speech.Speaker

/**
 * Vektor on the car screen (Android Auto). Started only by Android Auto, only while the phone is
 * connected to a car: nothing runs otherwise. Templates only (Today list, mic, details), as Android Auto requires.
 */
class VektorCarService : CarAppService() {
    /**
     * Only Android Auto itself (Google's signed host) may open Vektor's car screen, so no other app can read
     * the schedule through it. Debug builds accept any host, for Google's Desktop Head Unit test tool.
     */
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        else HostValidator.Builder(applicationContext).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build()

    override fun onCreateSession(): Session = VektorCarSession()
}

/** One drive: the screens, the voice and the open question share this. */
class VektorCarSession : Session() {
    private var speaker: Speaker? = null
    private var speechOwner: Any? = null
    private var releaseFocus: (() -> Unit)? = null

    /** The car voice's open question ("Shall I send it?"), kept between screens. */
    var ask: CarAsk? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                CarLink.screenOpen = true
                Repo.init(carContext)
                Extras.reload(carContext)
            }
            override fun onDestroy(owner: LifecycleOwner) {
                CarLink.screenOpen = false
                releaseFocus?.invoke(); releaseFocus = null
                speaker?.shutdown(); speaker = null
            }
        })
    }

    override fun onCreateScreen(intent: Intent): Screen =
        if (SmartPrefs(carContext).autoEnabled) TodayScreen(carContext, this) else OffScreen(carContext)

    // ---------- shared helpers for the screens ----------
    /** Car screen labels follow the app language. */
    val greekUi: Boolean get() = AppLang.isGreek(carContext)
    fun tr(en: String, el: String) = if (greekUi) el else en

    /** Spoken replies and listening follow the listening language, as on the phone. */
    val listenLanguage: String get() = Prefs(carContext).language
    val speaksGreek: Boolean get() = listenLanguage == "el"

    val hideDetails: Boolean get() = CarLink.hidesDetails(carContext)

    val settings: CarSettings
        get() {
            val p = Prefs(carContext)
            return CarSettings(p.defaultReminder, p.taskReminderTime, SmartPrefs(carContext).personalLeadDays, p.autoSave)
        }

    /** Contacts are read from the phone only when a call or text needs them, and only once per request. */
    fun phone(): CarPhone = object : CarPhone {
        private var cache: List<Contact>? = null
        override val canReadContacts: Boolean get() = PhoneCalls.canReadContacts(carContext)
        override fun contacts(): List<Contact> = cache ?: PhoneCalls.contacts(carContext).also { cache = it }
        override val lists: List<ListItem> get() = Extras.lists.value
    }

    /** Say [text] through the car speakers (music ducks meanwhile). [owner] can stop only its own speech. */
    fun speak(owner: Any, text: String, greek: Boolean, onDone: (() -> Unit)? = null) {
        if (text.isBlank()) { onDone?.invoke(); return }
        val sp = speaker ?: Speaker(carContext, Prefs(carContext).voiceSettings).also { speaker = it }
        speechOwner = owner
        releaseFocus?.invoke()
        releaseFocus = CarAudio.duckOthers(carContext)
        sp.speak(text, greek) {
            if (speechOwner === owner) { releaseFocus?.invoke(); releaseFocus = null; speechOwner = null }
            onDone?.invoke()
        }
    }

    fun stopSpeaking(owner: Any) {
        if (speechOwner !== owner) return
        speaker?.stop()
        speechOwner = null
        releaseFocus?.invoke(); releaseFocus = null
    }

    /**
     * Open the voice screen for a new turn. A voice screen on top is replaced (back one, forward one),
     * so a conversation never runs into Android Auto's limit of five screens in a row.
     */
    fun openVoice(start: VoiceScreen.Start) {
        val sm = carContext.getCarService(androidx.car.app.ScreenManager::class.java)
        if (sm.top is VoiceScreen) sm.pop()
        sm.push(VoiceScreen(carContext, this, start))
    }
}
