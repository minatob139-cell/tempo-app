package com.tempo.planner.calls

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat
import com.tempo.planner.core.Contact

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
}
