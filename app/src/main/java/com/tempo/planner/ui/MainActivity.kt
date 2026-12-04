@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.tempo.planner.ui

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
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tempo.planner.data.Prefs
import com.tempo.planner.reminders.Notifications
import com.tempo.planner.reminders.Reminders
import com.tempo.planner.speech.Dictation
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TempoTheme { App() } }
    }

    override fun onResume() {
        super.onResume()
        // Self-heal: re-arm all reminders (e.g. after a permission was granted).
        Reminders.rescheduleAll(this)
    }
}

/** Folded Flip6 cover screen ≈ 360×370 dp; unfolded ≈ 412×1000 dp. */
@Composable
private fun isCompact(mode: String): Boolean {
    val c = LocalConfiguration.current
    return when (mode) {
        "compact" -> true
        "full" -> false
        else -> c.screenHeightDp < 560 && c.screenWidthDp < 600
    }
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
    val snackbar = remember { SnackbarHostState() }
    val compact = isCompact(vm.layoutMode)
    var statusTick by remember { mutableIntStateOf(0) }
    val status = remember(statusTick) { readStatus(ctx) }

    DisposableEffect(Unit) { onDispose { dictation.release() } }
    LaunchedEffect(Unit) { while (true) { vm.tick(); delay(20_000) } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { statusTick++; vm.tick() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snackbar.showSnackbar(it); vm.message = null }
    }

    // ---------- permissions ----------
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { statusTick++ }
    LaunchedEffect(Unit) {
        val prefs = Prefs(ctx)
        if (Build.VERSION.SDK_INT >= 33 && !granted(ctx, Manifest.permission.POST_NOTIFICATIONS) && !prefs.askedNotifications) {
            prefs.askedNotifications = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        statusTick++
        if (ok) dictation.start(vm.language, vm::onTranscript)
        else vm.message = "Microphone permission is needed for voice input. You can still type."
    }
    val systemVoice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(vm::onTranscript)
    }
    val startVoice: () -> Unit = {
        if (granted(ctx, Manifest.permission.RECORD_AUDIO)) dictation.start(vm.language, vm::onTranscript)
        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // ---------- back navigation ----------
    // Last registered wins: listening > form > sub-screen.
    BackHandler(enabled = vm.screen != Screen.HOME && vm.form == null) { vm.screen = Screen.HOME }
    BackHandler(enabled = vm.form != null && compact) { vm.dismissForm() }
    BackHandler(enabled = dictation.state != Dictation.State.Idle) { dictation.cancel() }

    val today = vm.now.toLocalDate()
    val onParseText: (String) -> Unit = { text -> vm.onTranscript(text) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (vm.screen) {
            Screen.SETTINGS -> SettingsScreen(
                vm, compact, status,
                onFixNotifications = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
                    )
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
                onFixMic = {
                    if (!granted(ctx, Manifest.permission.RECORD_AUDIO)) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
            )
            Screen.TODAY_LIST -> if (compact) CoverToday(vm, entries) else HomeFull(vm, entries, snackbar, startVoice)
            Screen.HOME -> if (compact) HomeCover(vm, entries, startVoice) else HomeFull(vm, entries, snackbar, startVoice)
        }

        // ---------- confirm / edit ----------
        val form = vm.form
        if (form != null && compact) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                EntryForm(
                    state = form, compact = true, today = today,
                    onUpdate = vm::updateDraft, onAnswer = vm::answer, onParseText = onParseText,
                    onSave = vm::save, onCancel = vm::dismissForm,
                    onDelete = if (form.existing != null) vm::delete else null,
                    modifier = Modifier.safeDrawingPadding(),
                )
            }
        }
        if (form != null && !compact) {
            ModalBottomSheet(
                onDismissRequest = vm::dismissForm,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                EntryForm(
                    state = form, compact = false, today = today,
                    onUpdate = vm::updateDraft, onAnswer = vm::answer, onParseText = onParseText,
                    onSave = vm::save, onCancel = vm::dismissForm,
                    onDelete = if (form.existing != null) vm::delete else null,
                )
            }
        }

        // ---------- listening ----------
        if (dictation.state != Dictation.State.Idle) {
            ListeningOverlay(
                state = dictation.state, language = vm.language, compact = compact,
                onFinish = dictation::finish,
                onCancel = dictation::cancel,
                onRetry = startVoice,
                onType = { dictation.cancel(); vm.newManual() },
                onSystemDialog = {
                    dictation.cancel()
                    runCatching { systemVoice.launch(Dictation.systemDialogIntent(vm.language)) }
                        .onFailure { vm.message = "No system voice input available" }
                },
            )
        }

        // Snackbar for the compact layout (the full layout has its own in the Scaffold).
        if (compact || vm.screen != Screen.HOME) {
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(8.dp))
        }
    }
}
