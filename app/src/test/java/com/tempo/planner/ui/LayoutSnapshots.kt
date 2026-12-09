package com.tempo.planner.ui

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityOptionsCompat
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import com.tempo.planner.R
import com.tempo.planner.core.AnswerLine
import com.tempo.planner.core.Category
import com.tempo.planner.core.Commitments
import com.tempo.planner.core.Draft
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Headline
import com.tempo.planner.core.NewsTopic
import com.tempo.planner.core.Recurrence
import com.tempo.planner.core.SettingsPage
import com.tempo.planner.core.Reply
import com.tempo.planner.core.VoiceOption
import com.tempo.planner.core.VoiceParser
import com.tempo.planner.speech.Dictation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Layout check: renders every screen on the Galaxy Z Flip6 main and cover screens, at several
 * display-zoom and font-size settings. Images land in app/build/reports/paparazzi/.
 * Plain `test` only renders (nothing to compare against), so it never fails a build on looks.
 */
@RunWith(Parameterized::class)
class LayoutSnapshots(private val c: Cfg) {

    /** One phone setup: screen size in pixels, density (Samsung "screen zoom") and font scale. */
    data class Cfg(
        val name: String, val w: Int, val h: Int, val density: Density, val font: Float,
        val cover: Boolean, val landscape: Boolean = false,
        /** A big screen (Fold inner screen, tablet) that gets the wide layout. */
        val wide: Boolean = false,
    ) {
        override fun toString() = name
    }

    companion object {
        // Flip6 main screen 1080 × 2640 px, cover screen 720 × 748 px. Sizes are given in dp
        // (what the layout sees) and rendered at 3× so they read sharp: default ≈ 393 × 960 dp,
        // Samsung "screen zoom" out ≈ 412 dp wide, zoom in ≈ 360 dp wide. Cover ≈ 360 × 374 dp.
        private fun main(name: String, wDp: Int, font: Float, landscape: Boolean = false): Cfg {
            val hDp = wDp * 2640 / 1080
            return if (landscape) Cfg(name, hDp * 3, wDp * 3, Density.XXHIGH, font, cover = false, landscape = true)
            else Cfg(name, wDp * 3, hDp * 3, Density.XXHIGH, font, cover = false)
        }

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun configs() = listOf(
            main("main_default", 393, 1.0f),
            main("main_zoomout", 412, 1.0f),
            main("main_zoomin", 360, 1.0f),
            main("main_font130", 393, 1.3f),
            main("main_font200_zoomin", 360, 2.0f),
            main("main_landscape", 393, 1.0f, landscape = true),
            main("main_landscape_font130", 393, 1.3f, landscape = true),
            Cfg("cover_default", 720, 748, Density.XHIGH, 1.0f, cover = true),
            Cfg("cover_font130", 720, 748, Density.XHIGH, 1.3f, cover = true),
            Cfg("cover_font200", 720, 748, Density.XHIGH, 2.0f, cover = true),
            // Big screens (wide layout). Galaxy Z Fold inner screen ≈ 710 × 830 dp; a 10-11" tablet 800 × 1280 dp.
            Cfg("wide_fold", 710 * 3, 830 * 3, Density.XXHIGH, 1.0f, cover = false, wide = true),
            Cfg("wide_fold_landscape", 830 * 3, 710 * 3, Density.XXHIGH, 1.0f, cover = false, landscape = true, wide = true),
            Cfg("wide_tablet", 800 * 2, 1280 * 2, Density.XHIGH, 1.0f, cover = false, wide = true),
            Cfg("wide_tablet_landscape", 1280 * 2, 800 * 2, Density.XHIGH, 1.0f, cover = false, landscape = true, wide = true),
        )

        val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 7, 10, 30) // a Monday
        val TODAY: LocalDate = NOW.toLocalDate()

        /** Sample headline for the Day view's news line (made-up text, no real outlet). */
        val HEADLINE = Headline(
            title = "Winter tourism in Athens reaches a new high as more flights are added for the holidays",
            link = "https://example.com/story", source = "World news", topic = NewsTopic.TOP, published = null,
        )

        fun sample(): List<Entry> {
            val t = TODAY
            return listOf(
                Entry(title = "Weekly sales pipeline review with the regional team", date = t, time = LocalTime.of(8, 30), location = "Board room 3, 4th floor", reminders = listOf(15)),
                Entry(title = "Coffee with Nikos", date = t, time = LocalTime.of(9, 45), category = Category.PERSONAL),
                Entry(title = "Συνάντηση με τον Παπαδόπουλο για την ανανέωση της σύμβασης συνεργασίας", date = t, time = LocalTime.of(11, 0), location = "Γραφεία Αθηνών, Λεωφόρος Κηφισίας 124", reminders = listOf(60, 15)),
                Entry(title = "Call with Visa", date = t, time = LocalTime.of(12, 30), recurrence = Recurrence.WEEKLY, weekDays = setOf(DayOfWeek.MONDAY)),
                Entry(title = "Lunch", date = t, time = LocalTime.of(13, 30), category = Category.PERSONAL),
                Entry(title = "Operations KPI dashboard sign-off", date = t, time = LocalTime.of(15, 0)),
                Entry(title = "Γυμναστήριο", date = t, time = LocalTime.of(19, 0), category = Category.PERSONAL),
                Entry(title = "Send the revised commercial proposal to the partner", date = t, taskReminderTime = LocalTime.of(9, 0)),
                Entry(title = "Πληρωμή λογαριασμού ρεύματος και ενοικίου", date = t, category = Category.PERSONAL),
                Entry(title = "Approve Q1 budget", date = t),
                Entry(title = "Follow up with the logistics supplier about the delayed shipment", date = t.minusDays(2)),
                Entry(title = "Send the pricing sheet to Nikos", date = t, promise = true, promisedTo = "Nikos"),
                Entry(title = "Στείλε τα νούμερα στη Μαρία", date = t.plusDays(1), promise = true, promisedTo = "Μαρία"),
                Entry(title = "Dentist", date = t.plusDays(1), time = LocalTime.of(17, 30), category = Category.PERSONAL),
                Entry(title = "Board meeting", date = t.plusDays(3), time = LocalTime.of(10, 0)),
                Entry(title = "Γενέθλια Μαρίας", date = t.plusDays(5), category = Category.PERSONAL),
            )
        }
    }

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = deviceFor(c.h),
        theme = "android:Theme.Material.NoActionBar",
        maxPercentDifference = 100.0,
    )

    private fun deviceFor(heightPx: Int) = DeviceConfig(
        screenWidth = c.w, screenHeight = heightPx,
        xdpi = c.density.dpiValue, ydpi = c.density.dpiValue,
        density = c.density, fontScale = c.font,
        orientation = if (c.landscape) ScreenOrientation.LANDSCAPE else ScreenOrientation.PORTRAIT,
        softButtons = false,
    )

    private fun vm(): MainViewModel {
        val app = Application()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
            .apply { isAccessible = true }.invoke(app, paparazzi.context)
        return MainViewModel(app).apply { now = NOW; selectedDate = TODAY; headline = HEADLINE }
    }

    /** Sets the Day/Week/Month view without saving it (preferences are read-only in the renderer). */
    @Suppress("UNCHECKED_CAST")
    private fun MainViewModel.withView(mode: ViewMode) = apply {
        (MainViewModel::class.java.getDeclaredField("view\$delegate").apply { isAccessible = true }.get(this)
            as androidx.compose.runtime.MutableState<ViewMode>).value = mode
    }

    private val noResults = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) = Unit
        }
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        paparazzi.snapshot(name) {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides noResults) {
                TempoTheme { Box(Modifier.fillMaxSize().background(Tempo.Ink)) { content() } }
            }
        }
    }

    /** The one-column screens as the app shows them on a big screen: a readable width, centred (see App). */
    @Composable
    private fun framed(content: @Composable () -> Unit) = ReadableWidth(c.wide) { content() }

    /** Bottom sheets (forms, quick add, + Add) are at most 640 dp wide on a big screen, like Material's sheet. */
    @Composable
    private fun sheet(content: @Composable () -> Unit) = ReadableWidth(c.wide, maxWidth = 640.dp) { content() }

    /** Extra-tall screen for whole scrolling pages: a third as tall again on big screens, to keep the images small. */
    private val tall get() = if (c.wide) 2 else 3

    private val status = SetupStatus(notifications = true, exactAlarms = true, battery = false, microphone = true, speech = true)
    private val okStatus = SetupStatus(notifications = true, exactAlarms = true, battery = true, microphone = true, speech = true)
    private val voiceUi = VoiceUi(
        voices = listOf(VoiceOption("en-gb-x-gba-local", "en-GB"), VoiceOption("el-gr-x-vfz-local", "el-GR")),
        loaded = true, engineName = "Speech Services by Google", onPreview = { _, _, _, _ -> }, onOpenSpeechSettings = {},
    )

    @Test
    fun home() {
        val e = sample()
        if (c.cover) {
            shot("cover_home") { HomeCover(vm(), e, OrbState.IDLE) {} }
            shot("cover_today") { CoverToday(vm(), e) }
        } else {
            ViewMode.values().forEach { mode ->
                val m = vm().withView(mode)
                shot("home_${mode.name.lowercase()}") { framed { HomeFull(m, e, SnackbarHostState(), OrbState.IDLE) {} } }
            }
            shot("home_empty") { framed { HomeFull(vm().withView(ViewMode.DAY), emptyList(), SnackbarHostState(), OrbState.IDLE) {} } }
        }
    }

    /** Puts sample values into a view-model state the renderer can't load (weather, timers). */
    @Suppress("UNCHECKED_CAST")
    private fun <T> MainViewModel.setState(name: String, value: T) = apply {
        (MainViewModel::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }.get(this)
            as androidx.compose.runtime.MutableState<T>).value = value
    }

    /** The Deck with sample weather, a running timer and a shopping list. */
    private fun deckVm(): MainViewModel {
        // The view-model loads the (empty) saved lists when it starts, so the sample goes in after.
        val m = vm()
        @Suppress("UNCHECKED_CAST")
        (com.tempo.planner.data.Extras::class.java.getDeclaredField("_lists").apply { isAccessible = true }.get(com.tempo.planner.data.Extras)
            as kotlinx.coroutines.flow.MutableStateFlow<List<com.tempo.planner.core.ListItem>>).value = listOf(
            com.tempo.planner.core.ListItem(list = "shopping", text = "Milk"),
            com.tempo.planner.core.ListItem(list = "shopping", text = "Eggs (12)"),
            com.tempo.planner.core.ListItem(list = "shopping", text = "Bread"),
            com.tempo.planner.core.ListItem(list = "shopping", text = "Coffee beans"),
            com.tempo.planner.core.ListItem(list = "notes", text = "Nikos' new number is 694 000 0000"),
        )
        val f = com.tempo.planner.core.Forecast(
            listOf(com.tempo.planner.core.DayForecast(TODAY, 61, 14.4, 8.0, 80, listOf(18, 19, 20))), NOW,
        )
        val t = com.tempo.planner.core.RunningTimer(System.currentTimeMillis() + 372_000L, "Pasta", 600)
        return m.setState("forecast", f).setState("timers", listOf(t))
    }

    /** The sample day plus a yearly birthday, so the Birthday tile shows. */
    private fun deckSample() = sample() + Entry(
        title = "Maria's birthday", date = TODAY.plusDays(3).minusYears(30), recurrence = Recurrence.YEARLY, category = Category.PERSONAL, advanceDays = 3,
    )

    /** Welcome cards (first launch), What's new (after an update) and the history from Settings, in English and Greek. */
    @Test
    fun intro() {
        fun all(suffix: String) {
            com.tempo.planner.core.Intro.welcome.indices.forEach { p ->
                shot("intro_welcome_${p + 1}$suffix") {
                    IntroOverlay(IntroState(com.tempo.planner.core.IntroKind.WELCOME, 16), c.cover, { _, _ -> }, {}, {}, startPage = p)
                }
            }
            shot("intro_whats_new$suffix") {
                IntroOverlay(
                    IntroState(com.tempo.planner.core.IntroKind.WHATS_NEW, 16, notes = com.tempo.planner.core.Intro.whatsNew(0, 16)),
                    c.cover, { _, _ -> }, {}, {},
                )
            }
            shot("intro_whats_new_history$suffix") {
                IntroOverlay(
                    IntroState(com.tempo.planner.core.IntroKind.WHATS_NEW, 0, notes = com.tempo.planner.core.Intro.releases, fromSettings = true),
                    c.cover, { _, _ -> }, {}, {},
                )
            }
        }
        all("")
        if (c.landscape) return
        paparazzi.unsafeUpdateConfig(deviceConfig = deviceFor(c.h).copy(locale = "el"))
        UiLang.greek = true
        try { all("_el") } finally { UiLang.greek = false }
    }

    @Test
    fun deck() {
        val e = deckSample()
        if (c.cover) {
            shot("cover_deck") { DeckCover(deckVm(), e, OrbState.IDLE) {} }
            shot("cover_deck_empty") { DeckCover(vm(), emptyList(), OrbState.IDLE) {} }
        } else {
            shot("deck_home") { DeckHome(deckVm(), e, OrbState.IDLE) {} }
            shot("deck_home_empty") {
                // A fresh install: no entries, lists or timers, weather not loaded yet.
                (com.tempo.planner.data.Extras::class.java.getDeclaredField("_lists").apply { isAccessible = true }.get(com.tempo.planner.data.Extras)
                    as kotlinx.coroutines.flow.MutableStateFlow<List<com.tempo.planner.core.ListItem>>).value = emptyList()
                DeckHome(vm(), emptyList(), OrbState.IDLE) {}
            }
        }
    }

    /** The same screens with Settings → App language set to Ελληνικά (README shows deck_home_el). */
    @Test
    fun greek() {
        if (c.landscape) return
        paparazzi.unsafeUpdateConfig(deviceConfig = deviceFor(c.h).copy(locale = "el"))
        val e = deckSample()
        // Made before switching: a new view-model reads the language from the (empty) settings.
        // The Deck's view-model comes last: each new view-model reloads the (empty) saved lists.
        val plain = vm()
        val day = vm().withView(ViewMode.DAY)
        val deck = deckVm()
        UiLang.greek = true
        try {
            if (c.cover) {
                shot("cover_deck_el") { DeckCover(deck, e, OrbState.IDLE) {} }
            } else {
                shot("deck_home_el") { DeckHome(deck, e, OrbState.IDLE) {} }
                shot("home_day_el") { framed { HomeFull(day, sample(), SnackbarHostState(), OrbState.IDLE) {} } }
                // README language.png: the Voice & language page, which starts with the language choices.
                plain.settingsPage = SettingsPage.VOICE
                shot("settings_el") { SettingsScreen(plain, c.cover, status, voiceUi, {}, {}, {}, {}) }
                plain.settingsPage = SettingsPage.MENU
                shot("settings_menu_el") { SettingsScreen(plain, c.cover, okStatus, voiceUi, {}, {}, {}, {}) }
                shot("add_menu_el") { sheet { AddMenuContent(compact = false, onPick = {}, onSentence = {}, onClose = {}) } }
                paparazzi.unsafeUpdateConfig(deviceConfig = deviceFor(c.h * tall).copy(locale = "el"))
                SettingsPage.values().filter { it != SettingsPage.MENU }.forEach { p ->
                    plain.settingsPage = p
                    shot("settings_${p.name.lowercase()}_all_el") { SettingsScreen(plain, c.cover, status, voiceUi, {}, {}, {}, {}) }
                }
            }
        } finally {
            UiLang.greek = false
        }
    }

    /** Every weather scene of the Deck's Weather tile, drawn as a still frame. */
    @Test
    fun weatherScenes() {
        if (c.cover || c.wide) return
        shot("weather_scenes") {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.background(Tempo.Ink).padding(12.dp),
            ) {
                com.tempo.planner.core.WeatherScene.values().toList().chunked(2).forEach { row ->
                    androidx.compose.foundation.layout.Row {
                        row.forEach { k ->
                            androidx.compose.foundation.layout.Box(
                                androidx.compose.ui.Modifier.weight(1f).height(96.dp).padding(4.dp)
                                    .background(Tempo.Card, androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                                    .drawBehind { weatherScene(k, 1.3f, compact = false) }
                                    .padding(14.dp),
                            ) {
                                androidx.compose.material3.Text(k.name.lowercase(), color = Tempo.Paper)
                            }
                        }
                    }
                }
            }
        }
    }

    /** The whole scrolling page, on an extra-tall screen of the same width. */
    @Test
    fun fullPages() {
        if (c.landscape) return
        paparazzi.unsafeUpdateConfig(deviceConfig = deviceFor(c.h * tall))
        val e = sample()
        // The menu, then every page of Settings in full.
        shot("settings_all") { SettingsScreen(vm(), c.cover, status, voiceUi, {}, {}, {}, {}) }
        SettingsPage.values().filter { it != SettingsPage.MENU }.forEach { p ->
            shot("settings_${p.name.lowercase()}_all") { SettingsScreen(vm().apply { settingsPage = p }, c.cover, status, voiceUi, {}, {}, {}, {}) }
        }
        shot("voice_commands_all") { framed { VoiceCommandsScreen(vm(), c.cover) } }
        shot("voice_commands_el_all") { framed { VoiceCommandsScreen(vm(), c.cover, startGreek = true) } }
        if (c.cover) {
            shot("cover_today_all") { CoverToday(vm(), e) }
        } else {
            shot("deck_home_all") { DeckHome(deckVm(), deckSample(), OrbState.IDLE) {} }
            shot("home_day_all") { framed { HomeFull(vm().withView(ViewMode.DAY), e, SnackbarHostState(), OrbState.IDLE) {} } }
            shot("home_week_all") { framed { HomeFull(vm().withView(ViewMode.WEEK), e, SnackbarHostState(), OrbState.IDLE) {} } }
        }
    }

    /** Settings rows that pair a hint or label with a button (permissions, places, phone setup). */
    @Test
    fun permissionRows() {
        if (c.landscape || c.wide) return
        // The cover screen is short: render it taller so every row is in the picture.
        if (c.cover) paparazzi.unsafeUpdateConfig(deviceConfig = deviceFor(c.h * 3))
        val pad = if (c.cover) 12.dp else 20.dp
        @Composable
        fun page(content: @Composable () -> Unit) =
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = pad, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { content() }
        shot("settings_contacts_rows") {
            page {
                ContactBirthdaysCard(vm(), allowed = false, blocked = false, onAllow = {}, onOpenSettings = {})
                ContactBirthdaysCard(vm(), allowed = false, blocked = true, onAllow = {}, onOpenSettings = {})
            }
        }
        shot("settings_status_rows") {
            page {
                PremiumCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlaceRow("Home", isSet = true, onClear = {}, onHere = {})
                        PlaceRow("Work", isSet = false, onClear = {}, onHere = {})
                        StatusRow("Notifications allowed", false, "Allow") {}
                        StatusRow("Exact alarm timing", false, "Allow") {}
                        StatusRow("Battery: unrestricted", false, "Fix") {}
                        StatusRow("Microphone", false, "Allow") {}
                        StatusRow("Speech recognition", true, null, null)
                    }
                }
            }
        }
    }

    @Test
    fun forms() {
        listOf("quick_add" to "Lunch with Eleni tomorrow 13:30", "quick_add_empty" to "").forEach { (name, text) ->
            shot(name) { sheet {
                QuickAddContent(
                    initial = text, selectedDate = TODAY, now = NOW, defaultReminder = 15, taskReminderTime = LocalTime.of(9, 0),
                    onSave = {}, onMore = {}, autoFocus = false,
                )
            } }
        }
        val parsed = VoiceParser.parse("Meeting with the regional sales team on Tuesday at 5 about the new distribution contract", NOW)
        val greek = VoiceParser.parse("Συνάντηση με τον Παπαδόπουλο την Πέμπτη στις 11 στα γραφεία της Κηφισίας", NOW)
        val existing = sample()[2]
        listOf(
            "form_new" to FormState(parsed.draft, parsed),
            "form_greek" to FormState(greek.draft, greek),
            "form_edit_series" to FormState(Draft(title = "Call with Visa", date = TODAY, time = LocalTime.of(12, 30), recurrence = Recurrence.WEEKLY), existing = sample()[3], occurrence = TODAY),
            "form_birthday" to VoiceParser.parse("Maria's birthday is on 12 March", NOW).let { FormState(it.draft, it) },
            "form_edit" to FormState(Draft(title = existing.title, date = existing.date, time = existing.time, location = existing.location, reminders = existing.reminders), existing = existing),
            "form_promise_new" to FormState(Commitments.newDraft(TODAY, LocalTime.of(9, 0))),
            "form_promise_filled" to FormState(Commitments.newDraft(TODAY, LocalTime.of(9, 0)).copy(title = "Send the Q4 numbers", promisedTo = "Maria", date = TODAY.plusDays(4))),
        ).forEach { (name, f) ->
            shot(name) { sheet {
                Column(Modifier.fillMaxSize()) {
                    VoiceBar(OrbState.IDLE, "", 0f) {}
                    EntryForm(f, c.cover, TODAY, {}, { _, _ -> }, {}, {}, {}, if (f.existing != null) ({}) else null)
                }
            } }
        }
    }

    @Test
    fun promises() {
        val open = listOf(
            Entry(title = "Send the Q4 numbers for Maria", date = TODAY.plusDays(1), promise = true, promisedTo = "Maria", taskReminderTime = LocalTime.of(9, 0)),
            Entry(title = "Τα συμβόλαια για τον Νίκο", date = TODAY.plusDays(4), promise = true, promisedTo = "Νίκο", taskReminderTime = LocalTime.of(9, 0)),
        )
        shot("promises") { framed { PromisesScreen(vm(), open, c.cover) } }
        shot("promises_empty") { framed { PromisesScreen(vm(), emptyList(), c.cover) } }
    }

    @Test
    fun overlays() {
        val lines = sample().filter { it.time != null && it.date == TODAY }.map { AnswerLine(it.date, it.time, it.title, it.id) }
        val answer = Reply.Answer("Today · ${lines.size} appointments", lines, "")
        shot("overlay_answer") {
            AssistantOverlay(Dictation.State.Idle, OrbState.SPEAKING, Convo(heard = "What do I have today?", reply = "You have 7 appointments today. Next is the meeting with Papadopoulos at 11.", answer = answer), "en", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
        shot("overlay_listening") {
            AssistantOverlay(Dictation.State.Listening("Μετέφερε την κλήση με τη Visa για την Πέμπτη στις πέντε το απόγευμα", 0.5f), OrbState.LISTENING, null, "el", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
        shot("overlay_failed") {
            AssistantOverlay(Dictation.State.Failed("Didn't catch that. Check your connection or try again.", true), OrbState.IDLE, null, "en", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
        shot("overlay_which_contact") {
            val people = listOf(
                com.tempo.planner.core.Contact("1", "Μαρία Ιωάννου-Παπαγεωργοπούλου", listOf(com.tempo.planner.core.Contact.Phone("+30 694 412 3456", mobile = true))),
                com.tempo.planner.core.Contact("2", "Maria Papadopoulou", listOf(com.tempo.planner.core.Contact.Phone("+30 210 123 4567"))),
            )
            AssistantOverlay(Dictation.State.Idle, OrbState.SPEAKING, Convo(heard = "Πάρε τη Μαρία τηλέφωνο", reply = "Ποιον από τους 2; Μαρία Ιωάννου-Παπαγεωργοπούλου ή Maria Papadopoulou;", contacts = people), "el", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
        shot("overlay_message") {
            val maria = com.tempo.planner.core.Contact("1", "Μαρία Ιωάννου-Παπαγεωργοπούλου", listOf(com.tempo.planner.core.Contact.Phone("+30 694 412 3456", mobile = true)))
            val m = PendingMessage(maria, "+30 694 412 3456", "Θα αργήσω 10 λεπτά, ξεκινήστε χωρίς εμένα και τα λέμε στη σύσκεψη")
            AssistantOverlay(Dictation.State.Idle, OrbState.SPEAKING, Convo(heard = "Στείλε μήνυμα στη Μαρία ότι θα αργήσω 10 λεπτά", reply = "Μήνυμα προς Μαρία Ιωάννου-Παπαγεωργοπούλου: «Θα αργήσω 10 λεπτά». Να το στείλω;", message = m), "el", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
        shot("alert_sound_picker") {
            SoundPicker(com.tempo.planner.core.AlertKind.STARTING, com.tempo.planner.core.AlertSounds.defaultFor(com.tempo.planner.core.AlertKind.STARTING), false, {}, {})
        }
        shot("alert_sound_picker_el") {
            SoundPicker(com.tempo.planner.core.AlertKind.BIRTHDAY, com.tempo.planner.core.SoundChoice.Phone("content://media/internal/audio/media/42", "Spacebar"), true, {}, {})
        }
        shot("settings_menu") { SettingsScreen(vm(), c.cover, okStatus, voiceUi, {}, {}, {}, {}) }
        shot("settings_menu_fix") { SettingsScreen(vm(), c.cover, status, voiceUi, {}, {}, {}, {}) }
        shot("settings_reminders") { SettingsScreen(vm().apply { settingsPage = SettingsPage.REMINDERS }, c.cover, okStatus, voiceUi, {}, {}, {}, {}) }
        shot("add_menu") {
            if (c.cover) AddMenuContent(compact = true, onPick = {}, onSentence = {}, onClose = {})
            else androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                androidx.compose.foundation.layout.Box(Modifier.background(Tempo.Card)) { sheet { AddMenuContent(compact = false, onPick = {}, onSentence = {}, onClose = {}) } }
            }
        }
        shot("settings_alert_sounds") {
            AlertSoundsPage(c.cover)
        }
        shot("settings_news") {
            // Default choice: Top stories + Economy, World, 5.
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) { NewsSettings(vm(), c.cover) }
        }
        shot("lock") { LockScreen {} }
        shot("wrap_dialog") {
            val open = listOf(
                Entry(title = "Send the signed contract to Papadopoulos", date = TODAY),
                Entry(title = "Call the bank", date = TODAY.minusDays(2)),
                Entry(title = "Book flights for Thessaloniki", date = TODAY),
                // A promise: listed, but it keeps its deadline (no "Tomorrow" button).
                Entry(title = "Quarterly numbers to Maria", date = TODAY, promise = true, promisedTo = "Maria"),
            )
            WrapDialog(vm(), open)
        }
        shot("overlay_sms_sending") {
            val maria = com.tempo.planner.core.Contact("1", "Μαρία Ιωάννου-Παπαγεωργοπούλου", listOf(com.tempo.planner.core.Contact.Phone("+30 694 412 3456", mobile = true)))
            AssistantOverlay(Dictation.State.Idle, OrbState.IDLE, Convo(heard = "ναι", reply = com.tempo.planner.core.SmsStatus.sendingSpeech(maria, true)), "el", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
        shot("overlay_sms_failed") {
            val maria = com.tempo.planner.core.Contact("1", "Μαρία Ιωάννου-Παπαγεωργοπούλου", listOf(com.tempo.planner.core.Contact.Phone("+30 694 412 3456", mobile = true)))
            AssistantOverlay(Dictation.State.Idle, OrbState.SPEAKING,
                Convo(heard = "ναι", reply = com.tempo.planner.core.SmsStatus.failedSpeech(maria, com.tempo.planner.core.SmsFailure.NO_SERVICE, true), failed = true),
                "el", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
    }

    @Test
    fun repeatScope() {
        // "Just this one, or all of them?" for a repeat: said by voice, and the dialog after a swipe / Delete / Save.
        val gym = Entry(id = "gym", title = "Γυμναστήριο με τον προσωπικό γυμναστή στο κέντρο", date = TODAY.minusDays(7), time = LocalTime.of(7, 0),
            recurrence = Recurrence.WEEKLY, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val ask = com.tempo.planner.core.SeriesAsk(com.tempo.planner.core.SeriesAction.DELETE, gym, TODAY)
        shot("overlay_repeat_scope") {
            AssistantOverlay(Dictation.State.Idle, OrbState.SPEAKING,
                Convo(heard = "Ακύρωσε το γυμναστήριο σήμερα", reply = com.tempo.planner.core.Series.question(ask, true), scope = ask, scopeGreek = true),
                "el", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
        shot("overlay_repeat_scope_en") {
            val en = ask.copy(entry = gym.copy(title = "Gym"))
            AssistantOverlay(Dictation.State.Idle, OrbState.SPEAKING,
                Convo(heard = "Cancel the gym today", reply = com.tempo.planner.core.Series.question(en, false), scope = en),
                "en", c.cover, {}, {}, null, {}, {}, { _, _ -> })
        }
        shot("repeat_scope_dialog") {
            Box(Modifier.fillMaxSize().background(Tempo.Ink), contentAlignment = androidx.compose.ui.Alignment.Center) {
                SeriesScopeCard(ScopeQuestion(gym.copy(title = "Team standup"), TODAY, saving = false), greek = false, onPick = {})
            }
        }
        shot("repeat_scope_dialog_save_el") {
            Box(Modifier.fillMaxSize().background(Tempo.Ink), contentAlignment = androidx.compose.ui.Alignment.Center) {
                SeriesScopeCard(ScopeQuestion(gym, TODAY, saving = true), greek = true, onPick = {})
            }
        }
    }

    @Test
    fun widget() {
        if (c.landscape || c.wide) return
        // Widget sizes in dp: smallest allowed, typical home screen 3×2 / 4×2, and the cover-screen panel.
        listOf(180 to 110, 250 to 110, 340 to 160, 360 to 300).forEach { (w, h) ->
            val v = View.inflate(paparazzi.context, R.layout.widget_next, null)
            v.findViewById<TextView>(R.id.widget_title).text = "Συνάντηση με τον Παπαδόπουλο για την ανανέωση της σύμβασης"
            v.findViewById<TextView>(R.id.widget_when).text = "Today · 11:00 · Γραφεία Αθηνών, Λεωφόρος Κηφισίας 124"
            v.findViewById<TextView>(R.id.widget_today).text = "Today · 9 open"
            v.findViewById<TextView>(R.id.widget_countdown).apply { text = "in 42:07"; visibility = View.VISIBLE }
            val d = paparazzi.context.resources.displayMetrics.density
            val frame = FrameLayout(paparazzi.context).apply {
                setBackgroundColor(0xFF2A2A2A.toInt())
                setPadding(0, (8 * d).toInt(), 0, 0)
                addView(v, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt()))
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            paparazzi.snapshot(frame, "widget_${w}x$h")
        }
    }
}
