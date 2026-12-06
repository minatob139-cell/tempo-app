package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TileMotionTest {
    private val day = LocalDate.of(2026, 12, 6)

    private fun d(code: Int, hourCode: Int? = null, wind: Double? = null, wet: List<Int> = emptyList()) =
        DayForecast(day, code, 15.0, 9.0, wetHours = wet, hours = listOf(HourWeather(0, 10.0, hourCode, wind)))

    @Test fun skyFollowsTheCurrentHour() {
        assertEquals(WeatherScene.SUN, TileMotion.weatherScene(d(3, hourCode = 0), 12))
        assertEquals(WeatherScene.NIGHT, TileMotion.weatherScene(d(3, hourCode = 1), 20))
        assertEquals(WeatherScene.CLOUD, TileMotion.weatherScene(d(0, hourCode = 3), 12))
        assertEquals(WeatherScene.RAIN, TileMotion.weatherScene(d(3, hourCode = 61), 12))
        assertEquals(WeatherScene.RAIN, TileMotion.weatherScene(d(3, hourCode = 81), 12))
        assertEquals(WeatherScene.SNOW, TileMotion.weatherScene(d(3, hourCode = 73), 12))
        assertEquals(WeatherScene.STORM, TileMotion.weatherScene(d(3, hourCode = 95), 12))
        assertEquals(WeatherScene.FOG, TileMotion.weatherScene(d(3, hourCode = 45), 12))
    }

    @Test fun windOnlyWhenDry() {
        assertEquals(WeatherScene.WIND, TileMotion.weatherScene(d(3, hourCode = 2, wind = 42.0), 12))
        assertEquals(WeatherScene.CLOUD, TileMotion.weatherScene(d(3, hourCode = 2, wind = 12.0), 12))
        assertEquals(WeatherScene.RAIN, TileMotion.weatherScene(d(3, hourCode = 61, wind = 50.0), 12))
    }

    @Test fun rainExpectedThisHourShowsRain() {
        assertEquals(WeatherScene.RAIN, TileMotion.weatherScene(d(3, hourCode = 3, wet = listOf(12)), 12))
    }

    @Test fun withoutHoursUsesTheDay() {
        val old = DayForecast(day, 61, 15.0, 9.0)
        assertEquals(WeatherScene.RAIN, TileMotion.weatherScene(old, 12))
        assertEquals(WeatherScene.NIGHT, TileMotion.weatherScene(DayForecast(day, 0, 15.0, 9.0), 23))
    }

    @Test fun nextCountdownOnlyInTheLastHour() {
        assertNull(TileMotion.nextLeft(90))
        assertEquals(1f, TileMotion.nextLeft(60)!!, 0.001f)
        assertEquals(0.5f, TileMotion.nextLeft(30)!!, 0.001f)
        assertNull(TileMotion.nextLeft(-5))
        assertTrue(TileMotion.nextPulse(12))
        assertFalse(TileMotion.nextPulse(16))
    }

    @Test fun timerRingDrains() {
        val t = RunningTimer(endsAt = 600_000L, seconds = 600)
        assertEquals(1f, TileMotion.timerLeft(t, 0L), 0.001f)
        assertEquals(0.5f, TileMotion.timerLeft(t, 300_000L), 0.001f)
        assertEquals(0f, TileMotion.timerLeft(t, 700_000L), 0.001f)
        assertEquals(0f, TileMotion.timerLeft(RunningTimer(endsAt = 5L), 0L), 0.001f)
    }

    @Test fun birthdayMotion() {
        assertEquals(TileMotion.BirthdayMotion.CONFETTI, TileMotion.birthday(0))
        assertEquals(TileMotion.BirthdayMotion.CANDLE, TileMotion.birthday(3))
        assertEquals(TileMotion.BirthdayMotion.CANDLE, TileMotion.birthday(7))
        assertNull(TileMotion.birthday(8))
    }

    @Test fun windIsParsed() {
        val json = """{"daily":{"time":["2026-12-06"],"weather_code":[2],"temperature_2m_max":[15.0],"temperature_2m_min":[9.0]},
            "hourly":{"time":["2026-12-06T12:00"],"temperature_2m":[13.0],"weather_code":[2],"wind_speed_10m":[38.5]}}"""
        val f = WeatherParser.parse(json, day.atTime(12, 0))
        assertEquals(38.5, f.now(day.atTime(12, 30))!!.wind!!, 0.01)
        assertEquals(WeatherScene.WIND, TileMotion.weatherScene(f.on(day)!!, 12))
    }
}
