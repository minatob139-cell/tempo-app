package com.tempo.planner.core

import java.util.Locale

/**
 * The language of the app's screens and notifications (Settings → App language).
 * Separate from the listening language: you can, for example, read Vektor in Greek and talk to it in English.
 * "system" follows the phone: Greek when the phone is set to Greek, English otherwise.
 */
object AppLanguage {
    const val SYSTEM = "system"
    const val ENGLISH = "en"
    const val GREEK = "el"

    val GREEK_LOCALE: Locale = Locale.forLanguageTag("el-GR")

    /** Any stored or unknown value becomes one of the three choices. */
    fun normalize(choice: String?): String = when (choice?.trim()?.lowercase()) {
        ENGLISH -> ENGLISH
        GREEK -> GREEK
        else -> SYSTEM
    }

    /** Should the app show Greek, given the choice and the phone's language (e.g. "el", "en", "de")? */
    fun isGreek(choice: String?, phoneLanguage: String?): Boolean = when (normalize(choice)) {
        GREEK -> true
        ENGLISH -> false
        else -> phoneLanguage?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_') == GREEK
    }

    /** The Android per-app locale for a choice; null means "follow the phone". */
    fun localeTag(choice: String?): String? = when (normalize(choice)) {
        GREEK -> GREEK
        ENGLISH -> ENGLISH
        else -> null
    }

    /** The choice for a per-app locale read back from Android (e.g. "el-GR"); empty or null = follow the phone. */
    fun fromLocaleTag(tag: String?): String {
        val lang = tag?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_').orEmpty()
        return when (lang) {
            GREEK -> GREEK
            "" -> SYSTEM
            else -> ENGLISH // any other language Android may hand us: Vektor only has English for it
        }
    }

    /** Locale for dates and day names on screen. */
    fun locale(greek: Boolean): Locale = if (greek) GREEK_LOCALE else Locale.ENGLISH

    private val TONOS = mapOf(
        'Ά' to 'Α', 'Έ' to 'Ε', 'Ή' to 'Η', 'Ί' to 'Ι', 'Ό' to 'Ο', 'Ύ' to 'Υ', 'Ώ' to 'Ω', 'ΐ' to 'Ϊ', 'ΰ' to 'Ϋ',
    )

    /** Capitals for labels. Greek capitals are written without accents ("ΣΗΜΕΡΑ", not "ΣΉΜΕΡΑ"). */
    fun upper(s: String): String {
        val u = s.uppercase()
        return if (u.none { it in TONOS }) u else u.map { TONOS[it] ?: it }.joinToString("")
    }

    /** One text in the chosen language. */
    fun pick(greek: Boolean, en: String, el: String): String = if (greek) el else en
}
