@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.tempo.planner.ui

import com.tempo.planner.data.AlertSoundStore
import com.tempo.planner.data.AppLang
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.tempo.planner.core.WideLayout
import com.tempo.planner.core.WindowKind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tempo.planner.calls.PhoneCalls
import com.tempo.planner.data.Prefs
import com.tempo.planner.reminders.Notifications
import com.tempo.planner.reminders.Reminders
import com.tempo.planner.speech.Dictation
import com.tempo.planner.speech.Speaker
import com.tempo.planner.widget.TempoWidget
import kotlinx.coroutines.delay

/** Requests coming from outside the UI (widget mic, briefing notification). */
object LaunchSignals {
    var voice by mutableStateOf(false)
    var briefing by mutableStateOf(false)
    var backupNudge by mutableStateOf(false)
    var news by mutableStateOf(false)
    var wrap by mutableStateOf(false)
    /** Call button on a reminder: who to look up and call. */
    var call by mutableStateOf<String?>(null)
}

// FragmentActivity (a ComponentActivity) is needed for the fingerprint prompt.
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        handle(intent)
        UiLang.greek = AppLang.isGreek(this)
        setContent {
            TempoTheme {
                if (AppLock.locked) LockScreen { AppLock.unlock(this) }
                else App()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        when (i?.action) {
            ACTION_VOICE -> LaunchSignals.voice = true
            ACTION_BRIEFING -> LaunchSignals.briefing = true
            ACTION_NEWS -> LaunchSignals.news = true
            ACTION_WRAP -> LaunchSignals.wrap = true
            // Only from Vektor's own reminder: another app must not be able to make Vektor place a call.
            ACTION_CALL_CONTACT -> if (i.getStringExtra(EXTRA_CALL_TOKEN) == Prefs(this).callToken) {
                LaunchSignals.call = i.getStringExtra(EXTRA_CALL_NAME)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLock.onStart(this)
    }

    override fun onStop() {
        super.onStop()
        AppLock.onStop()
    }

    override fun onResume() {
        super.onResume()
        AppLock.onResume(this)
        AlertSoundStore.relabelAll(this) // in case the language was changed in the phone's settings
        Reminders.rescheduleAll(this)
        TempoWidget.refresh(this)
        if (BackupUi.nudgeDue(this)) LaunchSignals.backupNudge = true
    }

    companion object {
        const val ACTION_VOICE = "com.tempo.planner.VOICE"
        const val ACTION_BRIEFING = "com.tempo.planner.BRIEFING"
        const val ACTION_NEWS = "com.tempo.planner.NEWS"
        const val ACTION_WRAP = "com.tempo.planner.WRAP"
        const val ACTION_CALL_CONTACT = "com.tempo.planner.CALL_CONTACT"
        const val EXTRA_CALL_NAME = "call_name"
        const val EXTRA_CALL_TOKEN = "call_token"
    }
}

/** Folded Flip6 cover screen ≈ 360×370 dp; unfolded ≈ 412×1000 dp. Rule in core/WideLayout. */
@Composable
private fun isCompact(mode: String): Boolean {
    val c = LocalConfiguration.current
    return WideLayout.kind(c.screenWidthDp, c.screenHeightDp, mode) == WindowKind.COVER
}

private fun granted(ctx: Context, perm: String) =
    ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

private fun readStatus(ctx: Context) = SetupStatus(
    notifications = Notifications.canPost(ctx),
    exactAlarms = Reminders.canScheduleExact(ctx),
    battery = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName),
    microphone = granted(ctx, Manifest.permission.RECORD_AUDIO),
    speech = SpeechRecognizer.isRecognitionAvailable(ctx),
)

@Composable
fun App(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val entries by vm.entries.collectAsState()
    val dictation = remember { Dictation(ctx) }
    val speaker = remember { Speaker(ctx, vm.voice) }
    SideEffect { speaker.settings = vm.voice }
    val snackbar = remember { SnackbarHostState() }
    val compact = isCompact(vm.layoutMode)
    var statusTick by remember { mutableIntStateOf(0) }
    val status = remember(statusTick) { readStatus(ctx) }

    DisposableEffect(Unit) { onDispose { dictation.release(); speaker.shutdown() } }
    // Ticks only while the app is on screen, so the hourly weather refresh never runs in the background.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { vm.tick(); delay(20_000) } } }
    // Re-read voices on return, e.g. after downloading one in the phone's speech settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { statusTick++; vm.tick(); speaker.refreshVoices(); vm.refreshHeadline(); vm.onResumeExtras(); vm.refreshAppLanguage() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { speaker.stop() }

    LaunchedEffect(vm.message) {
        val m = vm.message ?: return@LaunchedEffect
        val r = snackbar.showSnackbar(m.text, m.action, withDismissAction = false, duration = if (m.action != null) SnackbarDuration.Long else SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed) m.onAction?.invoke()
        vm.message = null
    }

    // ---------- permissions ----------
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { statusTick++ }
    // Asked once the welcome cards are closed, so the dialog never covers them.
    LaunchedEffect(vm.intro == null) {
        if (vm.intro != null) return@LaunchedEffect
        val prefs = Prefs(ctx)
        if (Build.VERSION.SDK_INT >= 33 && !granted(ctx, Manifest.permission.POST_NOTIFICATIONS) && !prefs.askedNotifications) {
            prefs.askedNotifications = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val listen: () -> Unit = {
        speaker.stop()
        dictation.start(vm.language, vm::onUtterance)
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        statusTick++
        if (ok) listen() else vm.message = UiMessage(vm.ui("Microphone permission is needed for voice. You can still type (typing never sends audio anywhere).", "Χρειάζεται η άδεια μικροφώνου για τη φωνή. Μπορείτε πάντα να πληκτρολογείτε (η πληκτρολόγηση δεν στέλνει ποτέ ήχο πουθενά)."))
    }
    val systemVoice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(vm::onUtterance)
    }
    val startVoice: () -> Unit = {
        if (granted(ctx, Manifest.permission.RECORD_AUDIO)) listen() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // ---------- speak requests from the assistant ----------
    LaunchedEffect(vm.effect) {
        val e = vm.effect ?: return@LaunchedEffect
        vm.effect = null
        speaker.speak(e.text, e.greek) { if (e.listenAfter) startVoice() }
    }
    // ---------- calls ----------
    var pendingContacts by remember { mutableStateOf<CallEffect.NeedContacts?>(null) }
    var pendingNumber by remember { mutableStateOf<String?>(null) }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        pendingContacts?.let { vm.onContactsPermission(ok, it) }
        pendingContacts = null
    }
    // Whatever the answer, the call goes ahead: by itself if allowed, otherwise through the phone's dialler.
    val callLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingNumber?.let { PhoneCalls.call(ctx, it) }
        pendingNumber = null
    }
    var pendingSms by remember { mutableStateOf<CallEffect.Send?>(null) }
    val sendSms: (CallEffect.Send) -> Unit = { e ->
        val m = e.message
        if (PhoneCalls.canSendSms(ctx)) {
            // "Sending…" until Android confirms each part; then Sent, or why it failed.
            vm.messageSending(m, e.greek)
            PhoneCalls.sendSms(ctx, m.number, m.body) { outcome ->
                val noSim = outcome is com.tempo.planner.core.SmsOutcome.Failed &&
                    outcome.reason == com.tempo.planner.core.SmsFailure.NO_DEFAULT_SIM
                // Dual SIM with no SIM chosen for texts: the Messages app lets you pick one and send.
                if (noSim) runCatching { ctx.startActivity(PhoneCalls.smsAppIntent(m.number, m.body)) }
                vm.messageResult(m, outcome, e.greek)
            }
        } else {
            // No permission: the Messages app opens with everything filled in, you press send.
            val opened = runCatching { ctx.startActivity(PhoneCalls.smsAppIntent(m.number, m.body)) }.isSuccess
            vm.messageDone(m, sent = false, opened = opened, greek = e.greek)
        }
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingSms?.let(sendSms)
        pendingSms = null
    }
    LaunchedEffect(vm.callEffect) {
        val e = vm.callEffect ?: return@LaunchedEffect
        vm.callEffect = null
        dictation.cancel()
        when (e) {
            is CallEffect.NeedContacts -> {
                pendingContacts = e
                contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
            is CallEffect.Send -> {
                speaker.stop()
                // Messages go out as SMS only.
                val prefs = Prefs(ctx)
                if (!PhoneCalls.canSendSms(ctx) && !prefs.askedSendSms) {
                    prefs.askedSendSms = true
                    pendingSms = e
                    smsLauncher.launch(Manifest.permission.SEND_SMS)
                } else sendSms(e)
            }
            is CallEffect.Dial -> {
                speaker.stop()
                val prefs = Prefs(ctx)
                if (!PhoneCalls.canCall(ctx) && !prefs.askedCallPhone) {
                    // Asked once; if you say no, Vektor opens the dialler with the number ready instead.
                    prefs.askedCallPhone = true
                    pendingNumber = e.number
                    callLauncher.launch(Manifest.permission.CALL_PHONE)
                } else if (!PhoneCalls.call(ctx, e.number)) {
                    vm.message = UiMessage(vm.ui("No app on this phone can make calls", "Καμία εφαρμογή σε αυτό το τηλέφωνο δεν μπορεί να κάνει κλήσεις"))
                }
            }
        }
    }

    // ---------- weather, places, birthdays, timers and alarms ----------
    ExtrasEffects(vm)

    LaunchedEffect(dictation.state) {
        if (dictation.state is Dictation.State.Failed) vm.onListeningFailed()
    }

    // ---------- outside requests (widget mic, briefing tap) ----------
    LaunchedEffect(LaunchSignals.voice) {
        if (LaunchSignals.voice) { LaunchSignals.voice = false; delay(300); startVoice() }
    }
    LaunchedEffect(LaunchSignals.backupNudge) {
        if (LaunchSignals.backupNudge) {
            LaunchSignals.backupNudge = false
            delay(1500)
            vm.message = UiMessage(vm.ui("It's been a month since your last backup.", "Πέρασε ένας μήνας από το τελευταίο αντίγραφο ασφαλείας."), vm.ui("Back up", "Αντίγραφο")) { vm.openSettings(com.tempo.planner.core.SettingsPage.PRIVACY) }
        }
    }
    LaunchedEffect(LaunchSignals.briefing) {
        if (LaunchSignals.briefing) { LaunchSignals.briefing = false; delay(300); vm.briefing() }
    }
    LaunchedEffect(LaunchSignals.wrap) {
        if (LaunchSignals.wrap) { LaunchSignals.wrap = false; delay(300); vm.wrapPrompt() }
    }
    LaunchedEffect(LaunchSignals.call) {
        val name = LaunchSignals.call ?: return@LaunchedEffect
        LaunchSignals.call = null
        delay(300)
        vm.callByName(name)
    }
    LaunchedEffect(LaunchSignals.news) {
        if (LaunchSignals.news) { LaunchSignals.news = false; delay(300); vm.news() }
    }

    val ds = dictation.state
    val orbState = when {
        ds is Dictation.State.Listening -> OrbState.LISTENING
        ds is Dictation.State.Processing -> OrbState.THINKING
        speaker.speaking -> OrbState.SPEAKING
        else -> OrbState.IDLE
    }
    val onOrb: () -> Unit = {
        when (ds) {
            is Dictation.State.Listening, is Dictation.State.Processing -> dictation.finish()
            else -> { dictation.dismissError(); startVoice() }
        }
    }

    // ---------- back navigation (last registered wins) ----------
    val wide = isWideScreen(compact)
    BackHandler(enabled = vm.screen != Screen.HOME && vm.form == null) {
        // Wide Settings shows the menu beside the page, so Back leaves Settings in one step.
        if (wide && vm.screen == Screen.SETTINGS) vm.settingsPage = com.tempo.planner.core.SettingsPage.MENU
        vm.back()
    }
    BackHandler(enabled = vm.form != null && compact) { vm.dismissForm(); speaker.stop(); dictation.cancel() }
    BackHandler(enabled = vm.convo != null || ds != Dictation.State.Idle) { dictation.cancel(); speaker.stop(); vm.dismissConvo() }
    BackHandler(enabled = vm.intro != null) { speaker.stop(); vm.closeIntro() }

    val today = vm.now.toLocalDate()

    Box(Modifier.fillMaxSize().background(Tempo.Ink)) {
        when (vm.screen) {
            Screen.SETTINGS -> SettingsScreen(
                vm, compact, status,
                voiceUi = VoiceUi(
                    voices = speaker.voices, loaded = speaker.loaded, engineName = speaker.engineName,
                    onPreview = { greek, name, rate, pitch ->
                        speaker.preview(greek, name, rate, pitch)
                        if (greek && !speaker.isGreekAvailable()) vm.message = UiMessage(vm.ui("No Greek voice installed yet. Tap Get voices.", "Δεν έχει εγκατασταθεί ακόμα ελληνική φωνή. Πατήστε Λήψη φωνών."))
                    },
                    onOpenSpeechSettings = {
                        runCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                            .recoverCatching { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
                            .onFailure { vm.message = UiMessage(vm.ui("Open Settings → General management → Text-to-speech", "Ανοίξτε Ρυθμίσεις → Γενική διαχείριση → Μετατροπή κειμένου σε ομιλία")) }
                    },
                ),
                onFixNotifications = {
                    ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                },
                onFixExact = {
                    if (Build.VERSION.SDK_INT >= 31) {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }
                    }
                },
                onFixBattery = {
                    runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                    }.onFailure { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                },
                onFixMic = { if (!granted(ctx, Manifest.permission.RECORD_AUDIO)) micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            )
            // On a big screen (Fold inner screen, tablet) the one-column screens keep a readable width.
            Screen.TODAY_LIST -> if (compact) CoverToday(vm, entries) else ReadableWidth(wide) { HomeFull(vm, entries, snackbar, orbState, onOrb) }
            Screen.PROMISES -> ReadableWidth(wide) { PromisesScreen(vm, entries, compact) }
            Screen.VOICE_HELP -> ReadableWidth(wide) { VoiceCommandsScreen(vm, compact) }
            Screen.LISTS -> ReadableWidth(wide) { ListsScreen(vm, compact) }
            Screen.HOME -> when {
                vm.deckHome && compact -> DeckCover(vm, entries, orbState, onOrb)
                vm.deckHome -> DeckHome(vm, entries, orbState, onOrb)
                compact -> HomeCover(vm, entries, orbState, onOrb)
                else -> ReadableWidth(wide) { HomeFull(vm, entries, snackbar, orbState, onOrb) }
            }
            // Day / Week / Month, opened from the Deck. Folded, it's the cover's Today list.
            Screen.CALENDAR -> if (compact) CoverToday(vm, entries) else ReadableWidth(wide) { HomeFull(vm, entries, snackbar, orbState, onOrb) }
        }

        // ---------- confirm / edit ----------
        val form = vm.form
        val partial = (ds as? Dictation.State.Listening)?.partial.orEmpty()
        val level = (ds as? Dictation.State.Listening)?.level ?: 0f
        val formContent: @Composable (Boolean, Modifier) -> Unit = { isCompact, mod ->
            if (form != null) {
                Column(mod) {
                    VoiceBar(orbState, partial, level, onOrb)
                    EntryForm(
                        state = form, compact = isCompact, today = today,
                        onUpdate = vm::updateDraft, onAnswer = vm::answer, onParseText = vm::parseTyped,
                        onSave = { speaker.stop(); dictation.cancel(); vm.save() },
                        onCancel = { speaker.stop(); dictation.cancel(); vm.dismissForm() },
                        onDelete = if (form.existing != null) ({ vm.delete() }) else null,
                    )
                }
            }
        }
        if (form != null && compact) {
            Surface(Modifier.fillMaxSize(), color = Tempo.Ink) { formContent(true, Modifier.safeDrawingPadding()) }
        }
        if (form != null && !compact) {
            ModalBottomSheet(
                onDismissRequest = { speaker.stop(); dictation.cancel(); vm.dismissForm() },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Tempo.Card,
            ) { formContent(false, Modifier) }
        }

        // ---------- quick add ----------
        val quick = vm.quickAdd
        if (quick != null && form == null) {
            val quickContent: @Composable () -> Unit = {
                QuickAddContent(
                    initial = quick, selectedDate = vm.selectedDate, now = vm.now,
                    defaultReminder = vm.defaultReminder, taskReminderTime = vm.taskReminderTime,
                    onSave = vm::quickSave, onMore = vm::quickMore,
                )
            }
            if (compact) {
                BackHandler { vm.closeQuickAdd() }
                Surface(Modifier.fillMaxSize(), color = Tempo.Ink) { Box(Modifier.safeDrawingPadding().padding(top = 8.dp)) { quickContent() } }
            } else {
                ModalBottomSheet(
                    onDismissRequest = vm::closeQuickAdd,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = Tempo.Card,
                ) { quickContent() }
            }
        }

        // ---------- "+" Add sheet: choose what to add ----------
        if (vm.addMenuOpen && form == null && quick == null) {
            if (compact) {
                BackHandler { vm.closeAddMenu() }
                Surface(Modifier.fillMaxSize(), color = Tempo.Ink) {
                    Box(Modifier.safeDrawingPadding().padding(top = 8.dp)) { AddMenuContent(compact = true, onPick = vm::addNew, onSentence = vm::addBySentence, onClose = vm::closeAddMenu) }
                }
            } else {
                ModalBottomSheet(
                    onDismissRequest = vm::closeAddMenu,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = Tempo.Card,
                ) { AddMenuContent(compact = false, onPick = vm::addNew, onSentence = vm::addBySentence, onClose = vm::closeAddMenu) }
            }
        }

        // ---------- assistant overlay (questions, actions, listening) ----------
        val showOverlay = form == null && (vm.convo != null || ds != Dictation.State.Idle)
        if (showOverlay) {
            val act = vm.convo?.act
            AssistantOverlay(
                dictation = ds, orbState = orbState, convo = vm.convo, language = vm.language, compact = compact,
                onOrb = onOrb,
                onClose = { dictation.cancel(); speaker.stop(); vm.dismissConvo() },
                onUndo = act?.let { a -> { vm.undo(a); speaker.stop() } },
                onType = { dictation.cancel(); vm.dismissConvo(); vm.newManual() },
                onSystemDialog = {
                    dictation.cancel()
                    runCatching { systemVoice.launch(Dictation.systemDialogIntent(vm.language)) }
                        .onFailure { vm.message = UiMessage(vm.ui("No system voice input available", "Δεν υπάρχει φωνητική εισαγωγή συστήματος")) }
                },
                onOpenEntry = { id, date -> vm.entries.value.find { it.id == id }?.let { vm.edit(it, date) } },
                onCall = { c -> vm.pickForMessage(c) },
                onSend = { m -> vm.sendMessage(m) },
                onCancelMessage = { speaker.stop(); dictation.cancel(); vm.cancelMessage() },
                onOpenLists = { dictation.cancel(); speaker.stop(); vm.openLists() },
                onScope = { ask, scope -> dictation.cancel(); speaker.stop(); vm.pickScope(ask, scope) },
            )
        }

        if (vm.wrapOpen && form == null) WrapDialog(vm, entries)
        vm.scopeQuestion?.let { q -> SeriesScopeDialog(q, vm.uiGreek, vm::answerScope) }

        // ---------- welcome cards / What's new (over everything) ----------
        vm.intro?.let { i ->
            IntroOverlay(
                state = i, compact = compact,
                onHear = { text, greek -> vm.speakExample(text, greek) },
                onClose = { speaker.stop(); vm.closeIntro() },
                onToWelcome = { vm.introToWelcome() },
            )
        }

        // HomeFull has its own snackbar above the bottom bar; everywhere else it floats here.
        val ownSnackbar = !compact && !showOverlay &&
            ((vm.screen == Screen.HOME && !vm.deckHome) || vm.screen == Screen.CALENDAR)
        if (!ownSnackbar) {
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(8.dp))
        }
    }
}
