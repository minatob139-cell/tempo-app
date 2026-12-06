package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** The weather tile follows the day: hourly temperatures, a 2-hour refresh, and an age label when offline. */
class WeatherRefreshTest {
    private val morning = LocalDateTime.of(2026, 12, 6, 8, 5)
    private val today: LocalDate = morning.toLocalDate()

    private val json = """
        {"daily":{"time":["2026-12-06","2026-12-07"],"weather_code":[3,61],
                  "temperature_2m_max":[15.4,13.0],"temperature_2m_min":[8.6,7.2],
                  "precipitation_probability_max":[10,80]},
         "hourly":{"time":["2026-12-06T08:00","2026-12-06T14:00","2026-12-06T19:00","2026-12-06T20:00","2026-12-07T08:00"],
                   "precipitation_probability":[5,5,10,10,60],
                   "temperature_2m":[9.1,15.2,11.6,null,7.4],
                   "weather_code":[3,2,0,0,61]}}
    """.trimIndent()

    @Test fun urlAsksForHourlyTemperatures() {
        val u = WeatherSource.url(37.98, 23.73)
        assertTrue(u, u.contains("hourly=precipitation_probability,temperature_2m,weather_code,wind_speed_10m"))
        assertTrue(WeatherSource.isAllowed(u))
    }

    @Test fun parsesHourlyTemperatures() {
        val f = WeatherParser.parse(json, morning)
        assertTrue(f.hasHours)
        val d = f.on(today)!!
        assertEquals(listOf(8, 14, 19), d.hours.map { it.hour }) // the null at 20:00 is skipped
        assertEquals(15.2, f.now(today.atTime(14, 30))!!.temp, 0.01)
        // 20:00 has no temperature: the closest earlier hour is used.
        assertEquals(11.6, f.now(today.atTime(20, 10))!!.temp, 0.01)
        assertEquals(0, f.now(today.atTime(20, 10))!!.code)
    }

    @Test fun olderDownloadsHaveNoHours() {
        val old = """{"daily":{"time":["2026-12-06"],"weather_code":[3],"temperature_2m_max":[15.0],"temperature_2m_min":[9.0]},
                      "hourly":{"time":["2026-12-06T08:00"],"precipitation_probability":[5]}}"""
        val f = WeatherParser.parse(old, morning)
        assertFalse(f.hasHours)
        assertNull(f.now(morning))
    }

    @Test fun tileShowsTheTemperatureNowNotTheMorningReading() {
        val d = WeatherParser.parse(json, morning).on(today)!!
        assertEquals("9°" to "Cloudy · 9–15°", Deck.weatherTile(d, 8))
        assertEquals("15°" to "Partly cloudy · 9–15°", Deck.weatherTile(d, 14))
        assertEquals("12°" to "Clear · 9–15°", Deck.weatherTile(d, 19))
        assertEquals("Αίθριος · 9–15°", Deck.weatherTile(d, 19, greek = true).second)
    }

    @Test fun tileStillWarnsAboutRain() {
        val d = WeatherParser.parse(json, morning).on(today.plusDays(1))!!
        assertEquals("7°" to "Rain now", Deck.weatherTile(d, 8))
    }

    @Test fun refreshEveryTwoHours() {
        val at = today.atTime(8, 0)
        assertFalse(WeatherFreshness.due(at, today.atTime(9, 59)))
        assertTrue(WeatherFreshness.due(at, today.atTime(10, 0)))
        assertTrue(WeatherFreshness.due(at, today.atTime(19, 56)))
        // Clock moved back (or a bad time): download again.
        assertTrue(WeatherFreshness.due(today.atTime(12, 0), at))
    }

    @Test fun ageLabelOnlyWhenOld() {
        val at = today.atTime(14, 5)
        assertNull(WeatherFreshness.ageLabel(at, today.atTime(16, 0)))
        assertEquals("Updated 14:05", WeatherFreshness.ageLabel(at, today.atTime(19, 56)))
        assertEquals("Ενημέρωση 14:05", WeatherFreshness.ageLabel(at, today.atTime(19, 56), greek = true))
        assertEquals("Updated Sun 14:05", WeatherFreshness.ageLabel(at, today.plusDays(1).atTime(9, 0)))
    }

    @Test fun spokenAnswerForTodayIncludesNow() {
        val f = WeatherParser.parse(json, morning)
        val a = WeatherSpeech.answer(WeatherAsk(today, false, false, false), f, today.atTime(19, 30))
        assertTrue(a, a.startsWith("Today: "))
        assertTrue(a, a.endsWith("Right now 12 degrees, clear and sunny."))
        val tomorrow = WeatherSpeech.answer(WeatherAsk(today.plusDays(1), false, false, true), f, today.atTime(19, 30))
        assertFalse(tomorrow, tomorrow.contains("Right now"))
    }
}
