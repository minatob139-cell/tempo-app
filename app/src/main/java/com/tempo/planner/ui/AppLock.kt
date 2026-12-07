package com.tempo.planner.ui

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.tempo.planner.core.AppLockPolicy
import com.tempo.planner.data.SecurityPrefs

/**
 * Optional fingerprint / face / screen-lock check when Tempo opens.
 * It asks on a fresh start and after Tempo has been away for a minute or more.
 * Reminders, Done / Snooze buttons and the widget keep working while Tempo is locked.
 */
object AppLock {
    /** Fingerprint or face (Samsung face unlock counts as "weak"), with the phone's PIN / pattern as fallback. */
    const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    var locked by mutableStateOf(false)
    private var visible = 0
    private var leftAt: Long? = null
    private var autoPrompted = false

    /** Can this phone use the lock? null = yes, otherwise why not, in plain words. */
    fun unavailableReason(ctx: Context): String? = when (BiometricManager.from(ctx).canAuthenticate(AUTHENTICATORS)) {
        BiometricManager.BIOMETRIC_SUCCESS -> null
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> tr("Set up a screen lock (PIN, pattern or fingerprint) in the phone's Settings first.", "Ορίστε πρώτα κλείδωμα οθόνης (PIN, μοτίβο ή δακτυλικό αποτύπωμα) στις Ρυθμίσεις του τηλεφώνου.")
        else -> tr("This phone can't use a fingerprint or screen lock for apps right now.", "Αυτό το τηλέφωνο δεν μπορεί αυτή τη στιγμή να χρησιμοποιήσει δακτυλικό αποτύπωμα ή κλείδωμα οθόνης για εφαρμογές.")
    }

    fun onStart(activity: FragmentActivity) {
        val enabled = SecurityPrefs(activity).appLock
        // A second Tempo window opening while one is on screen (e.g. after a restore) doesn't lock.
        if (visible == 0 && AppLockPolicy.shouldLock(enabled, leftAt, System.currentTimeMillis())) {
            if (!locked) autoPrompted = false
            locked = true
        }
        if (!enabled) locked = false
        visible++
        // Hide Tempo's contents in the recent-apps view while the lock is on.
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!enabled)
    }

    fun onStop() {
        visible = (visible - 1).coerceAtLeast(0)
        if (visible == 0) leftAt = System.currentTimeMillis()
    }

    /** Show the prompt by itself once per lock; after a cancel, the Unlock button asks again. */
    fun onResume(activity: FragmentActivity) {
        if (locked && !autoPrompted) {
            autoPrompted = true
            authenticate(activity, tr("Unlock Vektor", "Ξεκλείδωμα Vektor")) { ok -> if (ok) locked = false }
        }
    }

    fun unlock(activity: FragmentActivity) =
        authenticate(activity, tr("Unlock Vektor", "Ξεκλείδωμα Vektor")) { ok -> if (ok) locked = false }

    /** Fingerprint/face/PIN prompt. [onResult] is false when cancelled or failed. */
    fun authenticate(activity: FragmentActivity, title: String, onResult: (Boolean) -> Unit) {
        val prompt = BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(tr("Fingerprint, face or your phone's PIN", "Δακτυλικό αποτύπωμα, πρόσωπο ή το PIN του τηλεφώνου"))
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        runCatching { prompt.authenticate(info) }.onFailure { onResult(false) }
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Tempo.Ink).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Lock, null, tint = Tempo.Muted, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(tr("Vektor is locked", "Το Vektor είναι κλειδωμένο"), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            tr("Use your fingerprint, face or PIN to open your schedule.", "Χρησιμοποιήστε δακτυλικό αποτύπωμα, πρόσωπο ή PIN για να ανοίξετε το πρόγραμμά σας."),
            style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock, modifier = Modifier.height(52.dp)) { Text(tr("Unlock", "Ξεκλείδωμα")) }
    }
}
