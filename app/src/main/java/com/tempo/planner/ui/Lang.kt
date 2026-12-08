package com.tempo.planner.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tempo.planner.core.AppLanguage
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The app language for everything on screen (Settings → App language). Kept as Compose state, so every
 * screen that shows a [tr] text redraws itself when the language changes. Set by [MainViewModel].
 */
object UiLang {
    var greek by mutableStateOf(false)
}

/** The text in the app language. */
fun tr(en: String, el: String): String = if (UiLang.greek) el else en

/** Locale for dates and day names in the app language. */
fun uiLocale(): Locale = AppLanguage.locale(UiLang.greek)

/** A date pattern in the app language. */
fun DateTimeFormatter.inUi(): DateTimeFormatter = withLocale(uiLocale())

/** Capitals for labels, without Greek accents. Use instead of uppercase() for anything shown in Greek. */
fun String.caps(): String = AppLanguage.upper(this)
