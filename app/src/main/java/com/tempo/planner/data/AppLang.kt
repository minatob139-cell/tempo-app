package com.tempo.planner.data

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import com.tempo.planner.core.AppLanguage

/**
 * Reads and sets the app language. On Android 13+ it is stored as Android's own per-app language,
 * so it also shows (and can be changed) in the phone's Settings → Apps → Vektor → Language.
 * Older phones keep it in Vektor's own settings.
 */
object AppLang {
    /** "system", "en" or "el". */
    fun choice(ctx: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            val list = runCatching { ctx.getSystemService(LocaleManager::class.java)?.applicationLocales }.getOrNull()
            if (list != null) return if (list.isEmpty) AppLanguage.SYSTEM else AppLanguage.fromLocaleTag(list[0].toLanguageTag())
        }
        return AppLanguage.normalize(Prefs(ctx).appLanguage)
    }

    /** The phone's own language, ignoring Vektor's choice. */
    fun phoneLanguage(ctx: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching { ctx.getSystemService(LocaleManager::class.java)?.systemLocales }.getOrNull()
                ?.takeIf { !it.isEmpty }?.let { return it[0].language }
        }
        return Resources.getSystem().configuration.locales[0]?.language.orEmpty()
    }

    /** Should screens and notifications be in Greek right now? Safe to call from reminders and widgets. */
    fun isGreek(ctx: Context): Boolean = runCatching { AppLanguage.isGreek(choice(ctx), phoneLanguage(ctx)) }.getOrDefault(false)

    /** Saves the choice. On Android 13+ the open screen is redrawn by Android in the new language. */
    fun set(ctx: Context, choice: String) {
        val c = AppLanguage.normalize(choice)
        Prefs(ctx).appLanguage = c
        if (Build.VERSION.SDK_INT >= 33) runCatching {
            val tag = AppLanguage.localeTag(c)
            ctx.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        }
    }
}
