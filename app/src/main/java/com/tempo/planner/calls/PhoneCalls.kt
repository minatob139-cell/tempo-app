package com.tempo.planner.calls

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.tempo.planner.core.Contact
import com.tempo.planner.core.MessageApp
import com.tempo.planner.core.Messaging
import com.tempo.planner.core.SmsFailure
import com.tempo.planner.core.SmsOutcome
import com.tempo.planner.core.SmsStatus

/**
 * The phone's own contacts and dialler. Contacts are read on the phone only when you ask to call
 * someone, are never saved by Vektor, and never leave the phone.
 */
object PhoneCalls {
    fun canReadContacts(ctx: Context) = granted(ctx, Manifest.permission.READ_CONTACTS)

    /** May Vektor start the call itself? Without it, the dialler opens with the number filled in. */
    fun canCall(ctx: Context) = granted(ctx, Manifest.permission.CALL_PHONE)

    private fun granted(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    /** All contacts that have a phone number. Empty without permission. */
    fun contacts(ctx: Context): List<Contact> {
        if (!canReadContacts(ctx)) return emptyList()
        val byId = LinkedHashMap<String, Pair<String, MutableList<Contact.Phone>>>()
        runCatching {
            ctx.contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.TYPE, Phone.IS_SUPER_PRIMARY),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    val number = c.getString(2)?.takeIf { it.any(Char::isDigit) } ?: continue
                    val phone = Contact.Phone(number, mobile = c.getInt(3) == Phone.TYPE_MOBILE, primary = c.getInt(4) != 0)
                    val entry = byId.getOrPut(id) { name to mutableListOf() }
                    if (entry.second.none { it.number.filter(Char::isDigit) == number.filter(Char::isDigit) }) entry.second += phone
                }
            }
        }
        return byId.map { (id, v) -> Contact(id, v.first, v.second) }
    }

    /** Calls straight away when allowed, otherwise opens the dialler with the number ready. */
    fun callIntent(ctx: Context, number: String): Intent =
        Intent(if (canCall(ctx)) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Returns false if no app could place the call. */
    fun call(ctx: Context, number: String): Boolean =
        runCatching { ctx.startActivity(callIntent(ctx, number)) }
            .recoverCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .isSuccess

    // ---------------- messages ----------------
    fun canSendSms(ctx: Context) = granted(ctx, Manifest.permission.SEND_SMS)

    private const val ACTION_SMS_SENT = "com.tempo.planner.action.SMS_SENT"
    private const val SMS_TIMEOUT_MS = 60_000L
    private var smsSeq = 0

    /**
     * Sends the SMS from the phone (it also shows up in the Messages app) and reports what Android says:
     * [onResult] runs on the main thread once every part's "sent" callback has come back (or failed),
     * or after a minute with no answer. Nothing is reported as sent before Android confirms it.
     */
    fun sendSms(ctx: Context, number: String, body: String, onResult: (SmsOutcome) -> Unit) {
        val app = ctx.applicationContext
        val main = Handler(Looper.getMainLooper())
        val sms = smsManager(app)
        if (sms == null) { main.post { onResult(SmsOutcome.Failed(SmsFailure.NO_DEFAULT_SIM)) }; return }
        val parts = runCatching { sms.divideMessage(body) }.getOrNull() ?: arrayListOf(body)
        val token = "${System.currentTimeMillis()}-${smsSeq++}"
        val tracker = SmsStatus.Tracker(parts.size)
        var receiver: BroadcastReceiver? = null
        fun finish(o: SmsOutcome?) {
            if (o == null) return
            receiver?.let { r -> runCatching { app.unregisterReceiver(r) } }
            receiver = null
            onResult(o)
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.getStringExtra("token") != token) return
                finish(tracker.onPart(resultCode))
            }
        }
        receiver = r
        ContextCompat.registerReceiver(app, r, IntentFilter(ACTION_SMS_SENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        val sent = ArrayList((0 until parts.size).map { n ->
            PendingIntent.getBroadcast(
                app, (token.hashCode() * 31) + n,
                Intent(ACTION_SMS_SENT).setPackage(app.packageName).putExtra("token", token).putExtra("part", n),
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE,
            )
        })
        main.postDelayed({ finish(tracker.timeout()) }, SMS_TIMEOUT_MS)
        val started = runCatching {
            if (parts.size > 1) sms.sendMultipartTextMessage(number, null, parts, sent, null)
            else sms.sendTextMessage(number, null, body, sent[0], null)
        }
        if (started.isFailure) main.post { finish(tracker.onPart(SmsStatus.ERROR_GENERIC_FAILURE)) }
    }

    /**
     * The SmsManager for the SIM set for texts. Null on a dual-SIM phone where no SIM is chosen for
     * SMS ("ask every time"): Vektor can't pick one for you, so the Messages app opens instead.
     */
    private fun smsManager(ctx: Context): SmsManager? {
        val sub = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (sub == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            val sm = ctx.getSystemService(SubscriptionManager::class.java)
            // Without phone-state permission the SIM count isn't readable; one SIM still works with the default.
            val count = runCatching { sm?.activeSubscriptionInfoCountMax }.getOrNull() ?: 1
            if (count > 1) return null
        }
        return if (Build.VERSION.SDK_INT >= 31) {
            val base = ctx.getSystemService(SmsManager::class.java)
            if (sub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) base.createForSubscriptionId(sub) else base
        } else {
            @Suppress("DEPRECATION")
            if (sub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) SmsManager.getSmsManagerForSubscriptionId(sub) else SmsManager.getDefault()
        }
    }

    /** The Messages app, with the number and the text filled in: you press send. */
    fun smsAppIntent(number: String, body: String): Intent =
        Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", body).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * WhatsApp opens straight in that person's chat with the text typed in. Viber can't be pointed at a
     * person from outside, so it opens with the text ready and you pick who to send it to.
     * Both intents are tied to the app's package: if the app isn't installed nothing opens (Vektor then
     * offers Messages), so the number and text can never end up in a browser or on a website.
     */
    fun chatAppIntent(app: MessageApp, number: String, body: String): Intent = when (app) {
        MessageApp.WHATSAPP -> Intent(Intent.ACTION_VIEW, Uri.parse(Messaging.whatsappUri(number, body))).setPackage(Messaging.WHATSAPP_PACKAGE)
        MessageApp.VIBER -> Intent(Intent.ACTION_VIEW, Uri.parse(Messaging.viberUri(body))).setPackage(Messaging.VIBER_PACKAGE)
        MessageApp.SMS -> smsAppIntent(number, body)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Opens the app; false if it isn't installed. */
    fun openChat(ctx: Context, app: MessageApp, number: String, body: String): Boolean =
        runCatching { ctx.startActivity(chatAppIntent(app, number, body)) }.isSuccess
}
