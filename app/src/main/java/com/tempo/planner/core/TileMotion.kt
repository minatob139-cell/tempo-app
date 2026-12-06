package com.tempo.planner.core

/**
 * Which quiet motion each Deck tile shows. Pure logic, so it can be tested; the drawing is in
 * ui/TileMotionUi.kt. Everything here is decided from data already on the phone.
 */
enum class WeatherScene { SUN, NIGHT, CLOUD, WIND, RAIN, SNOW, STORM, FOG }

object TileMotion {
    /** Wind from this speed (km/h) shows the wind scene when the sky is otherwise dry. */
    const val WINDY_KMH = 30.0

    /** From the forecast for this hour: the sky right now. Rain expected this hour wins over a dry code. */
    fun weatherScene(d: DayForecast, hour: Int): WeatherScene {
        val h = d.hourAt(hour)
        val code = h?.code ?: d.code
        val night = hour >= 18 || hour < 7
        val wetNow = hour in d.wetHours
        return when {
            code in 95..99 -> WeatherScene.STORM
            code in 71..77 || code in 85..86 -> WeatherScene.SNOW
            code in 51..67 || code in 80..82 || wetNow -> WeatherScene.RAIN
            code == 45 || code == 48 -> WeatherScene.FOG
            (h?.wind ?: 0.0) >= WINDY_KMH -> WeatherScene.WIND
            code <= 1 -> if (night) WeatherScene.NIGHT else WeatherScene.SUN
            else -> WeatherScene.CLOUD
        }
    }

    /**
     * Next up: how much of the last hour is left (1 = an hour to go, 0 = starting), or null when it's
     * further off or already started. Drives the countdown line along the bottom of the tile.
     */
    fun nextLeft(minutesToGo: Long): Float? = if (minutesToGo in 0..60) minutesToGo / 60f else null

    /** The label dot pulses in the last 15 minutes. */
    fun nextPulse(minutesToGo: Long): Boolean = minutesToGo in 0..15

    /** Timer ring: the share of the timer still to run, 0–1. */
    fun timerLeft(t: RunningTimer, nowMillis: Long): Float {
        val total = t.seconds * 1000L
        if (total <= 0) return 0f
        return ((t.endsAt - nowMillis).toFloat() / total).coerceIn(0f, 1f)
    }

    enum class BirthdayMotion { CAKE, PARTY }

    /** A small cake in the week before; on the day the cake with confetti (PARTY); nothing further off. */
    fun birthday(daysToGo: Long): BirthdayMotion? = when (daysToGo) {
        0L -> BirthdayMotion.PARTY
        in 1L..7L -> BirthdayMotion.CAKE
        else -> null
    }

    /** Frames per second for the tile scenes: slow motion needs few, and fewer frames save battery. */
    const val FPS = 30
}
