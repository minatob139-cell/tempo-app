package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class PrivacyTest {
    private val today = LocalDate.of(2026, 12, 4)
    private val three = LocalTime.of(15, 0)

    @Test fun lockScreenTextShowsOnlyTheTime() {
        assertEquals("Appointment at 15:00", Privacy.reminderText(three, today, today, false))
        assertEquals("Appointment starting now · 15:00", Privacy.reminderText(three, today, today, true))
        assertEquals("Appointment tomorrow at 15:00", Privacy.reminderText(three, today.plusDays(1), today, false))
        assertEquals("Appointment on Tue 8 Dec at 15:00", Privacy.reminderText(three, LocalDate.of(2026, 12, 8), today, false))
        assertEquals("Task reminder", Privacy.reminderText(null, today, today, false))
    }

    @Test fun briefingShowsCountsOnly() {
        assertEquals("2 appointments · 1 task today", Privacy.briefingText(2, 1))
        assertEquals("1 appointment today", Privacy.briefingText(1, 0))
        assertEquals("Nothing scheduled today", Privacy.briefingText(0, 0))
    }

    @Test fun lockAsksOnFreshStartAndAfterAMinuteAway() {
        val t = 1_000_000L
        assertFalse(AppLockPolicy.shouldLock(false, null, t))
        assertTrue(AppLockPolicy.shouldLock(true, null, t))
        assertFalse(AppLockPolicy.shouldLock(true, t - 20_000, t)) // quick trip to the save picker
        assertTrue(AppLockPolicy.shouldLock(true, t - 61_000, t))
        assertTrue(AppLockPolicy.shouldLock(true, t + 5_000, t)) // clock went backwards: be safe
    }

    @Test fun backupNudgeMonthlyAtMostWeekly() {
        val now = LocalDateTime.of(2026, 12, 4, 9, 0)
        val first = now.minusDays(40)
        assertTrue(BackupNudge.isDue(true, true, null, first, null, now))
        assertFalse(BackupNudge.isDue(false, true, null, first, null, now))
        assertFalse(BackupNudge.isDue(true, false, null, first, null, now)) // nothing to protect yet
        assertFalse(BackupNudge.isDue(true, true, now.minusDays(10), first, null, now))
        assertTrue(BackupNudge.isDue(true, true, now.minusDays(31), first, null, now))
        assertFalse(BackupNudge.isDue(true, true, null, first, now.minusDays(2), now))
        assertTrue(BackupNudge.isDue(true, true, null, first, now.minusDays(8), now))
        assertFalse(BackupNudge.isDue(true, true, null, now.minusDays(3), null, now)) // just installed
    }
}
