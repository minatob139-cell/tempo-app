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

private val dayTime get() = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", uiLocale())

private fun lastBackupText(t: LocalDateTime?): String {
    if (t == null) return tr("No backup yet.", "Δεν υπάρχει ακόμα αντίγραφο.")
    val days = ChronoUnit.DAYS.between(t.toLocalDate(), LocalDate.now())
    val ago = when (days) {
        0L -> tr("today", "σήμερα")
        1L -> tr("yesterday", "χθες")
        else -> tr("$days days ago", "πριν από $days μέρες")
    }
    return tr("Last backup: ", "Τελευταίο αντίγραφο: ") + "$ago (${t.format(dayTime)})."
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
                vm.message = UiMessage(tr("Backup saved · $n item" + (if (n == 1) "" else "s"), "Το αντίγραφο αποθηκεύτηκε · $n " + (if (n == 1) "στοιχείο" else "στοιχεία")))
            }.onFailure { vm.message = UiMessage(tr("Couldn't save the backup there. Try another place.", "Δεν ήταν δυνατή η αποθήκευση εκεί. Δοκιμάστε άλλο σημείο.")) }
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            when {
                bytes == null -> vm.message = UiMessage(tr("Couldn't open that file.", "Δεν ήταν δυνατό να ανοίξει το αρχείο."))
                !BackupCrypto.isLikelyBackup(bytes) -> vm.message = UiMessage(tr("That file is not a Vektor backup.", "Αυτό το αρχείο δεν είναι αντίγραφο του Vektor."))
                else -> { fileBytes = bytes; pwError = null; pwMode = PwMode.OPEN }
            }
        }
    }

    SecCard(tr("Backup & privacy", "Αντίγραφα & απόρρητο")) {
        Text(
            tr(
                "Save your whole schedule and settings as a password-protected file, to Google Drive, your PC or anywhere else. " +
                    "You can restore it on this or a new phone.",
                "Αποθηκεύστε όλο το πρόγραμμα και τις ρυθμίσεις σας σε αρχείο με κωδικό, στο Google Drive, στον υπολογιστή ή οπουδήποτε αλλού. " +
                    "Μπορείτε να το επαναφέρετε σε αυτό ή σε νέο τηλέφωνο.",
            ),
            style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { pwError = null; pwMode = PwMode.CREATE }, enabled = !busy, modifier = Modifier.weight(1f).height(50.dp)) { Text(tr("Back up now", "Αντίγραφο τώρα")) }
            OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.weight(1f).height(50.dp)) { Text(tr("Restore", "Επαναφορά")) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (busy) CircularProgressIndicator(Modifier.size(16.dp).padding(end = 6.dp), strokeWidth = 2.dp)
            Text(if (busy) tr("Encrypting…", "Κρυπτογράφηση…") else lastBackupText(lastBackup), style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        SecSwitch(tr("Monthly backup reminder", "Μηνιαία υπενθύμιση αντιγράφου"), tr("A gentle reminder in Vektor when your last backup is over a month old.", "Μια διακριτική υπενθύμιση στο Vektor όταν το τελευταίο αντίγραφο είναι παλαιότερο από έναν μήνα."), remind) {
            remind = it; sec.backupReminder = it
        }
        SecSwitch(tr("Lock with fingerprint or face", "Κλείδωμα με δακτυλικό αποτύπωμα ή πρόσωπο"), tr("Vektor asks for your fingerprint, face or PIN when you open it. Reminders and the widget still work.", "Το Vektor ζητά δακτυλικό αποτύπωμα, πρόσωπο ή PIN όταν το ανοίγετε. Οι υπενθυμίσεις και το widget λειτουργούν κανονικά."), appLock) { want ->
            val act = ctx.findActivity() ?: return@SecSwitch
            val why = if (want) AppLock.unavailableReason(ctx) else null
            if (why != null) { vm.message = UiMessage(why); return@SecSwitch }
            // Confirm it works before turning it on, and that it's you before turning it off.
            AppLock.authenticate(act, if (want) tr("Turn on Vektor lock", "Ενεργοποίηση κλειδώματος Vektor") else tr("Turn off Vektor lock", "Απενεργοποίηση κλειδώματος Vektor")) { ok ->
                if (ok) {
                    appLock = want; sec.appLock = want
                    if (android.os.Build.VERSION.SDK_INT >= 33) act.setRecentsScreenshotEnabled(!want)
                }
            }
        }
        SecSwitch(
            tr("Hide details on lock screen", "Απόκρυψη λεπτομερειών στην οθόνη κλειδώματος"),
            tr("Notifications, the cover screen and the widget show only “Appointment at 15:00”, never the title, place or notes. Open Vektor to see the details.", "Οι ειδοποιήσεις, η εξωτερική οθόνη και το widget δείχνουν μόνο «Ραντεβού στις 15:00», ποτέ τον τίτλο, τον τόπο ή τις σημειώσεις. Ανοίξτε το Vektor για τις λεπτομέρειες."),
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
                        .onFailure { e -> pwError = (e as? BackupException)?.text(UiLang.greek) ?: BackupException.NotABackup().text(UiLang.greek) }
                }
            },
        )
        null -> {}
    }

    toRestore?.let { b ->
        val now = Repo.entries.value.size
        AlertDialog(
            onDismissRequest = { toRestore = null },
            title = { Text(tr("Restore this backup?", "Επαναφορά αυτού του αντιγράφου;")) },
            text = {
                Text(
                    if (UiLang.greek) "Αντίγραφο από ${if (b.createdAt == LocalDateTime.MIN) "άγνωστη ημερομηνία" else b.createdAt.format(dayTime)} με ${b.entries.size} " +
                        (if (b.entries.size == 1) "στοιχείο" else "στοιχεία") + ".\n\n" +
                        "Αντικαθιστά " + (if (now == 1) "το 1 στοιχείο" else "τα $now στοιχεία") + " αυτού του τηλεφώνου και τις ρυθμίσεις σας. Δεν αναιρείται, " +
                        "οπότε κάντε πρώτα αντίγραφο αν θέλετε να κρατήσετε ό,τι υπάρχει εδώ."
                    else "Backup from ${if (b.createdAt == LocalDateTime.MIN) "an unknown date" else b.createdAt.format(dayTime)} with ${b.entries.size} item" +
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
                        vm.message = UiMessage(tr("Couldn't save your settings. Vektor will finish the restore next time it opens.", "Δεν ήταν δυνατή η αποθήκευση των ρυθμίσεων. Το Vektor θα ολοκληρώσει την επαναφορά την επόμενη φορά που θα ανοίξει."))
                        return@TextButton
                    }
                    // Reopen Tempo so every screen picks up the restored settings.
                    ctx.findActivity()?.let { act ->
                        act.startActivity(
                            Intent(act, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                        )
                    }
                }) { Text(tr("Replace", "Αντικατάσταση")) }
            },
            dismissButton = { TextButton(onClick = { toRestore = null }) { Text(tr("Cancel", "Άκυρο")) } },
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
        title = { Text(if (create) tr("Choose a backup password", "Επιλέξτε κωδικό αντιγράφου") else tr("Backup password", "Κωδικός αντιγράφου")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (create) {
                    Text(
                        tr("At least ${BackupCrypto.MIN_PASSWORD_LENGTH} characters. Write it down somewhere safe: without it the backup can't be opened, by anyone.", "Τουλάχιστον ${BackupCrypto.MIN_PASSWORD_LENGTH} χαρακτήρες. Σημειώστε τον κάπου ασφαλές: χωρίς αυτόν κανείς δεν μπορεί να ανοίξει το αντίγραφο."),
                        style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted,
                    )
                }
                val vt = if (show) VisualTransformation.None else PasswordVisualTransformation()
                val kb = KeyboardOptions(keyboardType = KeyboardType.Password)
                OutlinedTextField(pw, { pw = it }, label = { Text(tr("Password", "Κωδικός")) }, singleLine = true, visualTransformation = vt, keyboardOptions = kb, enabled = !busy)
                if (create) {
                    OutlinedTextField(
                        again, { again = it }, label = { Text(tr("Type it again", "Πληκτρολογήστε τον ξανά")) }, singleLine = true, visualTransformation = vt, keyboardOptions = kb,
                        isError = mismatch, supportingText = if (mismatch) ({ Text(tr("The two passwords are different.", "Οι δύο κωδικοί διαφέρουν.")) }) else null,
                    )
                }
                Text(if (show) tr("Hide password", "Απόκρυψη κωδικού") else tr("Show password", "Εμφάνιση κωδικού"), color = Tempo.Cyan, modifier = Modifier.clickable { show = !show }.padding(vertical = 4.dp))
                if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(tr("  Opening…", "  Άνοιγμα…"), style = MaterialTheme.typography.bodyMedium)
                }
                if (error != null) Text(error, color = Tempo.Red, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = { onOk(pw.toCharArray()) }, enabled = canOk) { Text(if (create) tr("Choose where to save", "Επιλογή θέσης αποθήκευσης") else tr("Open", "Άνοιγμα")) } },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text(tr("Cancel", "Άκυρο")) } },
    )
}

@Composable
private fun SecCard(title: String, content: @Composable () -> Unit) {
    PremiumCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title.caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan)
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
