package com.tempo.planner.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.tempo.planner.core.BackupCrypto
import com.tempo.planner.core.BackupException
import com.tempo.planner.core.BackupNudge
import com.tempo.planner.data.BackupContents
import com.tempo.planner.data.BackupFile
import com.tempo.planner.data.Repo
import com.tempo.planner.data.SecurityPrefs
import com.tempo.planner.widget.TempoWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object BackupUi {
    fun nudgeDue(ctx: Context): Boolean {
        val sec = SecurityPrefs(ctx)
        val now = LocalDateTime.now()
        val due = BackupNudge.isDue(sec.backupReminder, Repo.entries.value.isNotEmpty(), sec.lastBackup, sec.firstUse, sec.lastNudge, now)
        if (due) sec.lastNudge = now
        return due
    }

    fun appVersion(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
}

private fun Context.findActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private val dayTime = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

private fun lastBackupText(t: LocalDateTime?): String {
    if (t == null) return "No backup yet."
    val days = ChronoUnit.DAYS.between(t.toLocalDate(), LocalDate.now())
    val ago = when (days) {
        0L -> "today"
        1L -> "yesterday"
        else -> "$days days ago"
    }
    return "Last backup: $ago (${t.format(dayTime)})."
}

private enum class PwMode { CREATE, OPEN }

/** Settings card: backup and restore, fingerprint lock, lock-screen privacy. */
@Composable
fun PrivacyBackupSettings(vm: MainViewModel) {
    val ctx = LocalContext.current
    val sec = remember { SecurityPrefs(ctx) }
    val scope = rememberCoroutineScope()

    var appLock by remember { mutableStateOf(sec.appLock) }
    var hide by remember { mutableStateOf(sec.hideOnLockScreen) }
    var remind by remember { mutableStateOf(sec.backupReminder) }
    var lastBackup by remember { mutableStateOf(sec.lastBackup) }
    var busy by remember { mutableStateOf(false) }

    var pwMode by remember { mutableStateOf<PwMode?>(null) }
    var pwError by remember { mutableStateOf<String?>(null) }
    var pendingPassword by remember { mutableStateOf<CharArray?>(null) }
    var fileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var toRestore by remember { mutableStateOf<BackupContents?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val pw = pendingPassword
        pendingPassword = null
        if (uri == null || pw == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = runCatching {
                val contents = BackupContents(Repo.entries.value, sec.allSettings(), LocalDateTime.now(), BackupUi.appVersion(ctx))
                val bytes = withContext(Dispatchers.Default) { BackupFile.encrypt(contents, pw) }
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: error("no stream")
                }
                contents.entries.size
            }
            pw.fill(' ')
            busy = false
            result.onSuccess { n ->
                val now = LocalDateTime.now()
                sec.lastBackup = now; lastBackup = now
                vm.message = UiMessage("Backup saved · $n item" + (if (n == 1) "" else "s"))
            }.onFailure { vm.message = UiMessage("Couldn't save the backup there. Try another place.") }
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            when {
                bytes == null -> vm.message = UiMessage("Couldn't open that file.")
                !BackupCrypto.isLikelyBackup(bytes) -> vm.message = UiMessage("That file is not a Vektor backup.")
                else -> { fileBytes = bytes; pwError = null; pwMode = PwMode.OPEN }
            }
        }
    }

    SecCard("Backup & privacy") {
        Text(
            "Save your whole schedule and settings as a password-protected file, to Google Drive, your PC or anywhere else. " +
                "You can restore it on this or a new phone.",
            style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { pwError = null; pwMode = PwMode.CREATE }, enabled = !busy, modifier = Modifier.weight(1f).height(50.dp)) { Text("Back up now") }
            OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.weight(1f).height(50.dp)) { Text("Restore") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (busy) CircularProgressIndicator(Modifier.size(16.dp).padding(end = 6.dp), strokeWidth = 2.dp)
            Text(if (busy) "Encrypting…" else lastBackupText(lastBackup), style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        SecSwitch("Monthly backup reminder", "A gentle reminder in Vektor when your last backup is over a month old.", remind) {
            remind = it; sec.backupReminder = it
        }
        SecSwitch("Lock with fingerprint or face", "Vektor asks for your fingerprint, face or PIN when you open it. Reminders and the widget still work.", appLock) { want ->
            val act = ctx.findActivity() ?: return@SecSwitch
            val why = if (want) AppLock.unavailableReason(ctx) else null
            if (why != null) { vm.message = UiMessage(why); return@SecSwitch }
            // Confirm it works before turning it on, and that it's you before turning it off.
            AppLock.authenticate(act, if (want) "Turn on Vektor lock" else "Turn off Vektor lock") { ok ->
                if (ok) {
                    appLock = want; sec.appLock = want
                    if (android.os.Build.VERSION.SDK_INT >= 33) act.setRecentsScreenshotEnabled(!want)
                }
            }
        }
        SecSwitch(
            "Hide details on lock screen",
            "Notifications, the cover screen and the widget show only “Appointment at 15:00”, never the title, place or notes. Open Vektor to see the details.",
            hide,
        ) {
            hide = it; sec.hideOnLockScreen = it
            TempoWidget.refresh(ctx)
        }
    }

    when (pwMode) {
        PwMode.CREATE -> PasswordDialog(
            create = true, error = pwError, busy = false,
            onCancel = { pwMode = null },
            onOk = { pw ->
                pwMode = null
                pendingPassword = pw
                save.launch("Vektor-backup-${LocalDate.now()}.tempo")
            },
        )
        PwMode.OPEN -> PasswordDialog(
            create = false, error = pwError, busy = busy,
            onCancel = { pwMode = null; fileBytes = null },
            onOk = { pw ->
                val bytes = fileBytes ?: return@PasswordDialog
                busy = true; pwError = null
                scope.launch {
                    val r = withContext(Dispatchers.Default) { runCatching { BackupFile.decrypt(bytes, pw) } }
                    pw.fill(' ')
                    busy = false
                    r.onSuccess { toRestore = it; pwMode = null; fileBytes = null }
                        .onFailure { e -> pwError = (e as? BackupException)?.message ?: "This file is not a Vektor backup, or it is damaged." }
                }
            },
        )
        null -> {}
    }

    toRestore?.let { b ->
        val now = Repo.entries.value.size
        AlertDialog(
            onDismissRequest = { toRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "Backup from ${if (b.createdAt == LocalDateTime.MIN) "an unknown date" else b.createdAt.format(dayTime)} with ${b.entries.size} item" +
                        (if (b.entries.size == 1) "" else "s") + ".\n\n" +
                        "It replaces the $now item" + (if (now == 1) "" else "s") + " on this phone, and your settings. This can't be undone, " +
                        "so back up first if you want to keep what's here.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    toRestore = null
                    // Schedule and settings are replaced as one set; finishes on next start if interrupted.
                    if (!com.tempo.planner.data.Restore.run(ctx, b)) {
                        // Settings could not be saved: the restore is kept and tried again at the next start.
                        vm.message = UiMessage("Couldn't save your settings. Vektor will finish the restore next time it opens.")
                        return@TextButton
                    }
                    // Reopen Tempo so every screen picks up the restored settings.
                    ctx.findActivity()?.let { act ->
                        act.startActivity(
                            Intent(act, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                        )
                    }
                }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { toRestore = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PasswordDialog(create: Boolean, error: String?, busy: Boolean, onCancel: () -> Unit, onOk: (CharArray) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val tooShort = create && pw.length < BackupCrypto.MIN_PASSWORD_LENGTH
    val mismatch = create && again.isNotEmpty() && again != pw
    val canOk = !busy && pw.isNotEmpty() && !tooShort && (!create || again == pw)
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text(if (create) "Choose a backup password" else "Backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (create) {
                    Text(
                        "At least ${BackupCrypto.MIN_PASSWORD_LENGTH} characters. Write it down somewhere safe: without it the backup can't be opened, by anyone.",
                        style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted,
                    )
                }
                val vt = if (show) VisualTransformation.None else PasswordVisualTransformation()
                val kb = KeyboardOptions(keyboardType = KeyboardType.Password)
                OutlinedTextField(pw, { pw = it }, label = { Text("Password") }, singleLine = true, visualTransformation = vt, keyboardOptions = kb, enabled = !busy)
                if (create) {
                    OutlinedTextField(
                        again, { again = it }, label = { Text("Type it again") }, singleLine = true, visualTransformation = vt, keyboardOptions = kb,
                        isError = mismatch, supportingText = if (mismatch) ({ Text("The two passwords are different.") }) else null,
                    )
                }
                Text(if (show) "Hide password" else "Show password", color = Tempo.Cyan, modifier = Modifier.clickable { show = !show }.padding(vertical = 4.dp))
                if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("  Opening…", style = MaterialTheme.typography.bodyMedium)
                }
                if (error != null) Text(error, color = Tempo.Red, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = { onOk(pw.toCharArray()) }, enabled = canOk) { Text(if (create) "Choose where to save" else "Open") } },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel") } },
    )
}

@Composable
private fun SecCard(title: String, content: @Composable () -> Unit) {
    PremiumCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan)
            content()
        }
    }
}

@Composable
private fun SecSwitch(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Tempo.Orange, checkedThumbColor = Tempo.OnAccent),
        )
    }
}
