package com.tempo.planner.core

import java.util.Locale

/**
 * A text-to-speech voice as the phone's engine reports it, without Android types so it can be tested.
 * [quality] uses Android's scale (100 very low … 500 very high).
 */
data class VoiceOption(
    val name: String,
    val localeTag: String,
    val quality: Int = 300,
    val needsNetwork: Boolean = false,
    val installed: Boolean = true,
    val features: Set<String> = emptySet(),
) {
    val language: String get() = Locale.forLanguageTag(localeTag).language.lowercase()
    val region: String get() = Locale.forLanguageTag(localeTag).country.uppercase()
}

enum class VoiceGender { FEMALE, MALE, UNKNOWN }

/** The user's voice choice. A null voice name means "the phone's default voice for that language". */
data class VoiceSettings(
    val englishVoice: String? = null,
    val greekVoice: String? = null,
    val rate: Float = DEFAULT_RATE,
    val pitch: Float = DEFAULT_PITCH,
) {
    fun voiceFor(greek: Boolean): String? = if (greek) greekVoice else englishVoice

    companion object {
        const val DEFAULT_RATE = 1.05f
        const val DEFAULT_PITCH = 1.0f
        const val MIN_RATE = 0.6f
        const val MAX_RATE = 1.6f
        const val MIN_PITCH = 0.7f
        const val MAX_PITCH = 1.4f
    }
}

object Voices {
    /** English voices are listed UK first (Tempo's own accent), then US, then the rest. */
    private val EN_REGIONS = listOf("GB", "US", "AU", "IE", "IN")
    private val EL_REGIONS = listOf("GR", "CY")

    private val REGION_NAMES = mapOf(
        "GB" to "UK", "US" to "US", "AU" to "Australia", "IE" to "Ireland", "IN" to "India",
        "NG" to "Nigeria", "ZA" to "South Africa", "CA" to "Canada", "NZ" to "New Zealand",
        "GR" to "Greece", "CY" to "Cyprus",
    )

    /**
     * Genders of Google's widely used voices, by the code inside their name (e.g. "en-gb-x-gbb-local" → gbb).
     * Engines don't report gender, so anything not listed here is shown without it.
     */
    private val KNOWN_GENDER = mapOf(
        "iob" to VoiceGender.FEMALE, "iog" to VoiceGender.FEMALE, "iol" to VoiceGender.MALE, "iom" to VoiceGender.MALE,
        "sfg" to VoiceGender.FEMALE, "tpc" to VoiceGender.FEMALE, "tpd" to VoiceGender.MALE, "tpf" to VoiceGender.FEMALE,
        "gba" to VoiceGender.FEMALE, "gbb" to VoiceGender.MALE, "gbc" to VoiceGender.FEMALE, "gbd" to VoiceGender.MALE,
        "gbg" to VoiceGender.FEMALE, "rjs" to VoiceGender.MALE,
    )
    private val GOOGLE_CODE = Regex("-x-([a-z]{3})(?:-|$)")
    /** Samsung's engine names voices like "en-US-SMTf00" (female) / "en-US-SMTm00" (male). */
    private val SAMSUNG = Regex("SMT([fm])\\d", RegexOption.IGNORE_CASE)

    fun gender(v: VoiceOption): VoiceGender {
        val f = v.features.map { it.lowercase() }
        if ("female" in f) return VoiceGender.FEMALE
        if ("male" in f) return VoiceGender.MALE
        SAMSUNG.find(v.name)?.let { return if (it.groupValues[1].lowercase() == "f") VoiceGender.FEMALE else VoiceGender.MALE }
        GOOGLE_CODE.find(v.name.lowercase())?.let { m -> KNOWN_GENDER[m.groupValues[1]]?.let { return it } }
        return VoiceGender.UNKNOWN
    }

    private fun regionOrder(greek: Boolean, region: String): Int {
        val list = if (greek) EL_REGIONS else EN_REGIONS
        return list.indexOf(region).let { if (it < 0) list.size else it }
    }

    /** Voices for one of Tempo's two languages, sorted: preferred region, offline before online, best quality, name. */
    fun forLanguage(all: List<VoiceOption>, greek: Boolean): List<VoiceOption> {
        val lang = if (greek) "el" else "en"
        return all.filter { it.language == lang }
            .distinctBy { it.name }
            .sortedWith(
                compareBy<VoiceOption> { regionOrder(greek, it.region) }
                    .thenBy { it.region }
                    .thenBy { it.needsNetwork }
                    .thenByDescending { it.quality }
                    .thenBy { it.name },
            )
    }

    /**
     * Friendly names such as "UK · Voice 2 · Male". Voices are numbered per region in name order, so a voice
     * keeps its number when others are installed or removed only if they sort after it; that is fine for a picker.
     */
    fun labels(voices: List<VoiceOption>, greek: Boolean = false): Map<String, String> {
        val out = mutableMapOf<String, String>()
        voices.groupBy { it.region }.forEach { (region, list) ->
            list.sortedBy { it.name }.forEachIndexed { i, v ->
                val parts = mutableListOf(
                    REGION_NAMES[region] ?: region.ifEmpty { if (greek) "Βασική" else "Standard" },
                    (if (greek) "Φωνή " else "Voice ") + (i + 1),
                )
                when (gender(v)) {
                    VoiceGender.FEMALE -> parts += if (greek) "Γυναικεία" else "Female"
                    VoiceGender.MALE -> parts += if (greek) "Ανδρική" else "Male"
                    VoiceGender.UNKNOWN -> {}
                }
                out[v.name] = parts.joinToString(" · ")
            }
        }
        return out
    }

    /** Second line under a voice: whether it works offline and how good it sounds. */
    fun details(v: VoiceOption, greek: Boolean = false): String {
        val where = when {
            !v.installed -> if (greek) "Χρειάζεται λήψη" else "Download needed"
            v.needsNetwork -> if (greek) "Χρειάζεται internet" else "Needs internet"
            else -> if (greek) "Λειτουργεί εκτός σύνδεσης" else "Works offline"
        }
        val q = when {
            v.quality >= 500 -> if (greek) "Πολύ υψηλή ποιότητα" else "Very high quality"
            v.quality >= 400 -> if (greek) "Υψηλή ποιότητα" else "High quality"
            v.quality >= 300 -> if (greek) "Κανονική ποιότητα" else "Normal quality"
            else -> if (greek) "Βασική ποιότητα" else "Basic quality"
        }
        return "$where · $q"
    }

    /**
     * The voice to actually use: the saved one if the phone still has it, installed and in the right language;
     * otherwise null, which means "use the phone's default voice for this language".
     */
    fun resolve(saved: String?, all: List<VoiceOption>, greek: Boolean): VoiceOption? {
        if (saved == null) return null
        val lang = if (greek) "el" else "en"
        return all.firstOrNull { it.name == saved && it.installed && it.language == lang }
    }

    fun clampRate(r: Float): Float = r.coerceIn(VoiceSettings.MIN_RATE, VoiceSettings.MAX_RATE)
    fun clampPitch(p: Float): Float = p.coerceIn(VoiceSettings.MIN_PITCH, VoiceSettings.MAX_PITCH)

    /** Short description of a speed or pitch value for the slider label. */
    fun describe(value: Float, default: Float, low: String, high: String, normal: String = "Normal"): String {
        val d = value - default
        return when {
            d < -0.025f -> low
            d > 0.025f -> high
            else -> normal
        }
    }

    fun sampleLine(greek: Boolean): String =
        if (greek) "Γεια σας. Είμαι ο Vektor. Αύριο στις δέκα έχετε κλήση με τη Visa."
        else "Hello, I'm Vektor. Tomorrow at ten you have a call with Visa."
}
