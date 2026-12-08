package com.tempo.planner.core

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.math.roundToInt

/**
 * Weather: a line in the morning briefing ("Light rain, 9 to 15 degrees. Rain likely from about 18:00,
 * so take an umbrella.") and "what's the weather tomorrow?" / «τι καιρό θα κάνει αύριο;».
 *
 * The forecast comes from Open-Meteo (free, no account, no key). Only a rough position is sent
 * (rounded to about 10 km), over HTTPS, to that one address. Nothing else about you is sent.
 */

/** One hour of forecast: temperature in °C, WMO weather code and wind in km/h (null if not sent). */
data class HourWeather(val hour: Int, val temp: Double, val code: Int? = null, val wind: Double? = null)

/** One day of forecast. Temperatures in °C. */
data class DayForecast(
    val date: LocalDate,
    /** WMO weather code (0 clear … 99 thunderstorm). */
    val code: Int,
    val max: Double,
    val min: Double,
    /** Highest chance of rain that day, 0–100, if known. */
    val rainChance: Int? = null,
    /** Hours of the day (0–23) with a rain chance of 50 % or more. */
    val wetHours: List<Int> = emptyList(),
    /** Hour by hour, so "now" can be read on the phone without downloading again. */
    val hours: List<HourWeather> = emptyList(),
) {
    /** The forecast for [hour] (or the closest earlier hour that has one). */
    fun hourAt(hour: Int): HourWeather? = hours.lastOrNull { it.hour <= hour } ?: hours.firstOrNull()
}

/**
 * The weather right now as Open-Meteo reports it (its "current" block, refreshed every 15 minutes
 * on their side). [at] is the local time the reading is for.
 */
data class CurrentWeather(val at: LocalDateTime, val temp: Double, val code: Int? = null, val wind: Double? = null)

/** [fetchedAt] = when it was downloaded (not when it was read from the phone's cache). */
data class Forecast(val days: List<DayForecast>, val fetchedAt: LocalDateTime, val current: CurrentWeather? = null) {
    fun on(d: LocalDate): DayForecast? = days.firstOrNull { it.date == d }

    /**
     * The weather now: the downloaded current reading while it is recent (within
     * [WeatherFreshness.CURRENT_VALID_MIN]), otherwise this hour's forecast, worked out on the phone.
     */
    fun now(t: LocalDateTime): HourWeather? {
        val c = current
        if (c != null && kotlin.math.abs(java.time.Duration.between(c.at, t).toMinutes()) <= WeatherFreshness.CURRENT_VALID_MIN) {
            return HourWeather(t.hour, c.temp, c.code, c.wind)
        }
        return on(t.toLocalDate())?.hourAt(t.hour)
    }

    /** Downloaded before the hourly temperatures were asked for: worth downloading again. */
    val hasHours: Boolean get() = days.any { it.hours.isNotEmpty() }
}

/**
 * How often the weather is downloaded: every hour, and only while the app is on screen (no
 * background downloads), plus whenever you tap the tile's refresh button. In between, the
 * temperature comes from the current reading, then from the hourly forecast already on the phone.
 */
object WeatherFreshness {
    const val REFRESH_AFTER_MIN = 60L
    /** Older than this means downloading again failed (offline): say how old it is. */
    const val STALE_AFTER_MIN = 120L
    /** After a failed download, wait this long before trying again while the app stays open. */
    const val RETRY_AFTER_MIN = 15L
    /** The downloaded "current" reading is used for this long; after that, the hourly forecast. */
    const val CURRENT_VALID_MIN = 75L
    /** The refresh button downloads again at most this often (repeated taps reuse the reading). */
    const val MANUAL_GAP_SEC = 30L

    /** May the refresh button download again? False right after a download, so repeated taps don't hammer the service. */
    fun manualAllowed(fetchedAt: LocalDateTime?, now: LocalDateTime): Boolean =
        fetchedAt == null || fetchedAt.isAfter(now.plusMinutes(5)) ||
            java.time.Duration.between(fetchedAt, now).seconds >= MANUAL_GAP_SEC

    private fun ageMin(fetchedAt: LocalDateTime, now: LocalDateTime) = java.time.Duration.between(fetchedAt, now).toMinutes()

    fun due(fetchedAt: LocalDateTime, now: LocalDateTime): Boolean = ageMin(fetchedAt, now) >= REFRESH_AFTER_MIN || fetchedAt.isAfter(now.plusMinutes(5))

    /** "Updated 14:05" / "Updated Fri 21:10" once the reading is old; null while it's recent. */
    fun ageLabel(fetchedAt: LocalDateTime, now: LocalDateTime, greek: Boolean = false): String? {
        if (ageMin(fetchedAt, now) < STALE_AFTER_MIN) return null
        val time = fetchedAt.format(DateTimeFormatter.ofPattern("HH:mm"))
        val head = if (greek) "Ενημέρωση" else "Updated"
        if (fetchedAt.toLocalDate() == now.toLocalDate()) return "$head $time"
        val day = fetchedAt.format(DateTimeFormatter.ofPattern("EEE", if (greek) Locale.forLanguageTag("el-GR") else Locale.ENGLISH))
        return "$head $day $time"
    }
}

/** What was asked: which day, and whether it was about rain ("do I need an umbrella?"). */
data class WeatherAsk(val date: LocalDate, val aboutRain: Boolean, val greek: Boolean, val dateSaid: Boolean)

object WeatherSource {
    const val HOST = "api.open-meteo.com"

    /** About 10 km: enough for a forecast, too rough to say where you are. */
    fun rough(v: Double): Double = (v * 10).roundToInt() / 10.0

    fun url(lat: Double, lon: Double): String =
        "https://$HOST/v1/forecast?latitude=${rough(lat)}&longitude=${rough(lon)}" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&hourly=precipitation_probability,temperature_2m,weather_code,wind_speed_10m" +
            "&current=temperature_2m,weather_code,wind_speed_10m&timezone=auto&forecast_days=7"

    fun isAllowed(url: String): Boolean = runCatching {
        val u = URL(url)
        u.protocol == "https" && u.host == HOST && (u.port == -1 || u.port == 443) && u.userInfo == null
    }.getOrDefault(false)
}

object WeatherParser {
    const val MAX_BYTES = 256 * 1024

    /** Open-Meteo JSON → forecast. Throws on anything unexpected. */
    fun parse(json: String, fetchedAt: LocalDateTime): Forecast {
        val o = JSONObject(json)
        val daily = o.getJSONObject("daily")
        val times = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val max = daily.getJSONArray("temperature_2m_max")
        val min = daily.getJSONArray("temperature_2m_min")
        val rain = daily.optJSONArray("precipitation_probability_max")
        val wet = HashMap<LocalDate, MutableList<Int>>()
        val hourly = HashMap<LocalDate, MutableList<HourWeather>>()
        o.optJSONObject("hourly")?.let { h ->
            val ht = h.getJSONArray("time")
            val temps = h.optJSONArray("temperature_2m")
            val hcodes = h.optJSONArray("weather_code")
            val winds = h.optJSONArray("wind_speed_10m")
            if (temps != null) for (i in 0 until minOf(ht.length(), temps.length())) {
                if (temps.isNull(i)) continue
                val t = runCatching { LocalDateTime.parse(ht.getString(i)) }.getOrNull() ?: continue
                val c = hcodes?.takeIf { i < it.length() && !it.isNull(i) }?.optInt(i)
                val w = winds?.takeIf { i < it.length() && !it.isNull(i) }?.optDouble(i)
                hourly.getOrPut(t.toLocalDate()) { mutableListOf() } += HourWeather(t.hour, temps.getDouble(i), c, w)
            }
            val hp = h.optJSONArray("precipitation_probability")
            if (hp != null) for (i in 0 until minOf(ht.length(), hp.length())) {
                if (hp.isNull(i)) continue
                if (hp.optInt(i, 0) >= 50) {
                    val t = runCatching { LocalDateTime.parse(ht.getString(i)) }.getOrNull() ?: continue
                    wet.getOrPut(t.toLocalDate()) { mutableListOf() } += t.hour
                }
            }
        }
        val days = (0 until times.length()).mapNotNull { i ->
            val d = runCatching { LocalDate.parse(times.getString(i)) }.getOrNull() ?: return@mapNotNull null
            if (codes.isNull(i) || max.isNull(i) || min.isNull(i)) return@mapNotNull null
            DayForecast(
                date = d,
                code = codes.getInt(i),
                max = max.getDouble(i),
                min = min.getDouble(i),
                rainChance = rain?.takeIf { !it.isNull(i) }?.optInt(i),
                wetHours = wet[d].orEmpty().sorted(),
                hours = hourly[d].orEmpty().sortedBy { it.hour },
            )
        }
        return Forecast(days, fetchedAt, parseCurrent(o.optJSONObject("current")))
    }

    /** The "current" block; null when missing or incomplete (older cached downloads have none). */
    private fun parseCurrent(c: JSONObject?): CurrentWeather? {
        if (c == null || c.isNull("temperature_2m")) return null
        val at = runCatching { LocalDateTime.parse(c.getString("time")) }.getOrNull() ?: return null
        val temp = c.optDouble("temperature_2m").takeIf { !it.isNaN() } ?: return null
        val code = if (c.has("weather_code") && !c.isNull("weather_code")) c.optInt("weather_code") else null
        val wind = if (c.has("wind_speed_10m") && !c.isNull("wind_speed_10m")) c.optDouble("wind_speed_10m").takeIf { !it.isNaN() } else null
        return CurrentWeather(at, temp, code, wind)
    }
}

/** Downloads the forecast: HTTPS only, to Open-Meteo only, no redirects, short timeouts, size cap. */
object WeatherFetcher {
    fun download(url: String): String? {
        if (!WeatherSource.isAllowed(url)) return null
        val conn = (URL(url).openConnection() as? HttpsURLConnection) ?: return null
        return try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 5_000
            conn.readTimeout = 6_000
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", "Vektor (personal weather)")
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > WeatherParser.MAX_BYTES) return null
                }
                String(out.toByteArray(), Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    fun fetch(lat: Double, lon: Double, now: LocalDateTime = LocalDateTime.now()): Forecast? =
        download(WeatherSource.url(lat, lon))?.let { runCatching { WeatherParser.parse(it, now) }.getOrNull() }
}

object WeatherSpeech {
    private val EL: Locale = Locale.forLanguageTag("el-GR")
    private const val B0 = "(?<![\\p{L}\\p{N}])"

    // Whole-request patterns, so "Remind me to check the weather at 8" stays a reminder.
    private val LEAD = "^(?:(?:hey|ok|okay|so|and|vektor|tempo)[, ]+)*"
    private val Q_EN = "(?:what'?s|whats|what is|how'?s|how is|what will be|tell me|give me|check|show me|read me|get me)"
    private val EN = Regex(
        // "What's the weather (like) tomorrow?", "the forecast for Saturday", "what's the temperature?"
        "$LEAD$Q_EN (?:the |my |today'?s |tomorrow'?s )?(?:weather|forecast|weather forecast|temperature)" +
            // "Weather tomorrow", "weather for Saturday" (short, so "Weather station call at 3" stays an appointment)
            "|${LEAD}(?:the )?weather(?: forecast)?(?: (?:for|on|this|next|in|like|today|tomorrow|tonight|now|outside|the|weekend|monday|tuesday|wednesday|thursday|friday|saturday|sunday|day|after))*$" +
            "|${LEAD}(?:will|is|does) it (?:going to |gonna )?(?:rain|snow|be (?:hot|cold|warm|sunny|windy|rainy|nice|cloudy|freezing))" +
            "|${LEAD}(?:do|will|should) i (?:need|take|bring) (?:an |my |the |a )?(?:umbrella|jacket|coat)" +
            "|${LEAD}how (?:hot|cold|warm) (?:is it|will it be|is it going to be)" +
            "|${LEAD}what(?:'s| is) it like outside",
    )
    private val EL_RE = Regex(
        // «Τι καιρό θα κάνει αύριο;», «Πες μου τον καιρό», «Καιρός αύριο», «Πρόγνωση καιρού»
        "$LEAD(?:(?:τι|πωσ|πεσ μου|πεστε μου|δειξε μου|διαβασε μου|ποιοσ ειναι|ποια ειναι)\\s+)?(?:(?:ο|τον|το|τη|την)\\s+)?(?:καιρο|καιροσ|προγνωση καιρου)" +
            "|$LEAD(?:τι|ποια) (?:θερμοκρασια|προγνωση)" +
            "|$LEAD(?:πωσ|τι) (?:θα )?(?:ειναι|εχει|λεει) (?:ο |τον |η )?(?:καιρ|προγνωση)" +
            "|$LEAD(?:θα )?(?:βρεξει|βρεχει|χιονισει|χιονιζει)" +
            "|$LEAD(?:χρειαζομαι|να παρω|θελω|θα χρειαστω) ομπρελα" +
            "|${LEAD}ποσουσ βαθμουσ" +
            "|$LEAD(?:ενημερωσε με|πεσ μου|πειτε μου) για (?:τον )?καιρο" +
            // «Θα κάνει κρύο αύριο;», «Κάνει ζέστη έξω;», «Θα έχει ήλιο;», «Θα φυσάει;»
            "|$LEAD(?:θα )?(?:κανει (?:κρυο|ζεστη|ψυχρα|ζεστα)|εχει (?:ηλιο|συννεφια|αερα)|φυσαει|φυσηξει)",
    )
    private val RAIN = Regex("${B0}(rain|raining|umbrella|wet|snow|βρεξ|βρεχ|βροχ|ομπρελ|χιον)")

    /** "What's the weather tomorrow?" → which day. Null if this isn't about the weather. */
    fun parse(text: String, now: LocalDateTime): WeatherAsk? {
        val n = VoiceParser.normalize(text.trim()).replace(Regex("\\s+"), " ").trimEnd('?', '.', '!', ';')
        if (!EN.containsMatchIn(n) && !EL_RE.containsMatchIn(n)) return null
        val greek = Assistant.isGreek(text)
        val today = now.toLocalDate()
        val day = when {
            Regex("${B0}(day after tomorrow|μεθαυριο)").containsMatchIn(n) -> today.plusDays(2)
            Regex("${B0}(tomorrow|αυριο|αυριανο)").containsMatchIn(n) -> today.plusDays(1)
            Regex("${B0}(today|tonight|this (morning|afternoon|evening)|now|right now|outside|σημερα|αποψε|τωρα|εξω)").containsMatchIn(n) -> today
            Regex("${B0}(weekend|σαββατοκυριακο)").containsMatchIn(n) ->
                if (today.dayOfWeek == DayOfWeek.SATURDAY || today.dayOfWeek == DayOfWeek.SUNDAY) today
                else today.plusDays((DayOfWeek.SATURDAY.value - today.dayOfWeek.value).toLong())
            else -> {
                val p = VoiceParser.parse(text, now)
                if (!p.dateImplicit) p.draft.date else null
            }
        }
        return WeatherAsk(day ?: today, RAIN.containsMatchIn(n), greek, dateSaid = day != null)
    }

    fun describe(code: Int, greek: Boolean): String = when (code) {
        0 -> if (greek) "λιακάδα" else "clear and sunny"
        1 -> if (greek) "κυρίως αίθριος" else "mostly sunny"
        2 -> if (greek) "λίγα σύννεφα" else "partly cloudy"
        3 -> if (greek) "συννεφιά" else "cloudy"
        45, 48 -> if (greek) "ομίχλη" else "foggy"
        51, 53, 55, 56, 57 -> if (greek) "ψιχάλες" else "drizzle"
        61, 66 -> if (greek) "ελαφριά βροχή" else "light rain"
        63 -> if (greek) "βροχή" else "rain"
        65, 67 -> if (greek) "δυνατή βροχή" else "heavy rain"
        71, 77 -> if (greek) "ελαφριά χιονόπτωση" else "light snow"
        73, 75 -> if (greek) "χιόνι" else "snow"
        80, 81 -> if (greek) "μπόρες" else "showers"
        82 -> if (greek) "δυνατές μπόρες" else "heavy showers"
        85, 86 -> if (greek) "χιονοπτώσεις" else "snow showers"
        95 -> if (greek) "καταιγίδες" else "thunderstorms"
        96, 99 -> if (greek) "καταιγίδες με χαλάζι" else "thunderstorms with hail"
        else -> if (greek) "μεταβλητός καιρός" else "mixed weather"
    }

    fun isWet(d: DayForecast): Boolean = d.code in 51..67 || d.code in 80..82 || d.code in 95..99 || (d.rainChance ?: 0) >= 50 || d.wetHours.isNotEmpty()

    /** First likely-rain hour while you're up and about (7:00–22:00), from [fromHour] on. */
    fun rainFrom(d: DayForecast, fromHour: Int = 7): Int? = d.wetHours.firstOrNull { it in maxOf(7, fromHour)..22 }

    private fun deg(v: Double) = v.roundToInt()

    private fun dayName(d: LocalDate, today: LocalDate, greek: Boolean): String = when (d) {
        today -> if (greek) "Σήμερα" else "Today"
        today.plusDays(1) -> if (greek) "Αύριο" else "Tomorrow"
        else -> d.format(DateTimeFormatter.ofPattern("EEEE", if (greek) EL else Locale.ENGLISH)).replaceFirstChar { it.titlecase() }
    }

    /** "Light rain, 9 to 15 degrees. Rain likely from about 18:00, so take an umbrella." */
    fun dayLine(d: DayForecast, greek: Boolean, fromHour: Int = 7): String {
        val sb = StringBuilder()
        sb.append(describe(d.code, greek).replaceFirstChar { it.titlecase() })
        sb.append(if (greek) ", από ${deg(d.min)} έως ${deg(d.max)} βαθμούς." else ", ${deg(d.min)} to ${deg(d.max)} degrees.")
        val snow = d.code in 71..77 || d.code in 85..86
        val from = rainFrom(d, fromHour)
        if (isWet(d) && !snow) {
            sb.append(' ')
            sb.append(
                when {
                    from != null && from > maxOf(9, fromHour) ->
                        if (greek) "Πιθανή βροχή από τις ${"%02d".format(from)}:00 περίπου, πάρτε ομπρέλα."
                        else "Rain likely from about ${"%02d".format(from)}:00, so take an umbrella."
                    else -> if (greek) "Πάρτε ομπρέλα." else "Take an umbrella."
                },
            )
        } else if (snow) {
            sb.append(if (greek) " Ντυθείτε ζεστά." else " Dress warmly.")
        } else if (d.max <= 8) {
            sb.append(if (greek) " Κάνει κρύο, πάρτε ζεστό μπουφάν." else " It's cold, take a warm jacket.")
        }
        return sb.toString()
    }

    /** The answer to "what's the weather …?". Null forecast = couldn't get it. */
    fun answer(ask: WeatherAsk, f: Forecast?, now: LocalDateTime): String {
        val greek = ask.greek
        val today = now.toLocalDate()
        if (f == null) return if (greek) "Δεν μπόρεσα να φέρω την πρόγνωση τώρα. Ελέγξτε τη σύνδεση και δοκιμάστε ξανά."
        else "I couldn't get the forecast right now. Please check your connection and try again."
        val d = f.on(ask.date)
            ?: return if (greek) "Έχω πρόγνωση μόνο για τις επόμενες 7 μέρες." else "I only have the forecast for the next 7 days."
        val name = dayName(d.date, today, greek)
        val fromHour = if (d.date == today) now.hour + 1 else 7
        if (ask.aboutRain) {
            val wet = isWet(d)
            val from = rainFrom(d, fromHour)
            val head = when {
                wet && from != null -> if (greek) "Ναι, πιθανή βροχή από τις ${"%02d".format(from)}:00 περίπου. Πάρτε ομπρέλα." else "Yes, rain is likely from about ${"%02d".format(from)}:00. Take an umbrella."
                wet -> if (greek) "Ναι, μάλλον θα βρέξει. Πάρτε ομπρέλα." else "Yes, it'll probably rain. Take an umbrella."
                else -> if (greek) "Δεν φαίνεται βροχή." else "No rain expected."
            }
            return "$head ${name}: ${describe(d.code, greek)}, " +
                (if (greek) "από ${deg(d.min)} έως ${deg(d.max)} βαθμούς." else "${deg(d.min)} to ${deg(d.max)} degrees.")
        }
        val nowLine = if (d.date == today) f.now(now)?.let { h ->
            val what = h.code?.let { describe(it, greek) }
            if (greek) " Τώρα ${deg(h.temp)} βαθμοί" + (what?.let { ", $it." } ?: ".")
            else " Right now ${deg(h.temp)} degrees" + (what?.let { ", $it." } ?: ".")
        }.orEmpty() else ""
        return "$name: " + dayLine(d, greek, fromHour).replaceFirstChar { it.lowercase() } + nowLine
    }

    /** The briefing line for today, or null when there's no forecast for today. */
    fun briefingLine(f: Forecast?, now: LocalDateTime, greek: Boolean): String? {
        val d = f?.on(now.toLocalDate()) ?: return null
        return (if (greek) "Καιρός: " else "Weather: ") + dayLine(d, greek, now.hour).replaceFirstChar { it.lowercase() }
    }

    /** Short form for the notification: "Light rain · 9–15° · umbrella from 18:00". */
    fun short(d: DayForecast, greek: Boolean): String {
        val parts = mutableListOf(describe(d.code, greek).replaceFirstChar { it.titlecase() }, "${deg(d.min)}–${deg(d.max)}°")
        if (isWet(d) && d.code !in 71..77 && d.code !in 85..86) {
            val from = rainFrom(d)
            parts += if (from != null && from > 9) (if (greek) "ομπρέλα από ${"%02d".format(from)}:00" else "umbrella from ${"%02d".format(from)}:00")
            else (if (greek) "ομπρέλα" else "umbrella")
        }
        return parts.joinToString(" · ")
    }

    fun noPlaceSpeech(greek: Boolean) =
        if (greek) "Για τον καιρό χρειάζομαι την κατά προσέγγιση τοποθεσία σας. Επιτρέψτε την και ρωτήστε ξανά."
        else "For the weather I need your rough location. Please allow it and ask again."

    fun offSpeech(greek: Boolean) =
        if (greek) "Ο καιρός είναι απενεργοποιημένος. Ενεργοποιήστε τον στις Ρυθμίσεις." else "Weather is turned off. You can turn it on in Settings."
}
