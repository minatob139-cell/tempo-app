package com.tempo.planner.data

import com.tempo.planner.core.BackupException
import com.tempo.planner.core.Category
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class BackupFileTest {
    private val rounds = 10_000
    private val pw = "my backup pass"

    private val entries = listOf(
        Entry(id = "visa", title = "Call with Visa", date = LocalDate.of(2026, 12, 8), time = LocalTime.of(15, 0),
            location = "Office", notes = "Bring the Q4 numbers", reminders = listOf(30, 0), createdAt = 1L),
        Entry(id = "gym", title = "Gym", date = LocalDate.of(2026, 12, 7), time = LocalTime.of(7, 0),
            recurrence = Recurrence.WEEKLY, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
            skippedDates = setOf(LocalDate.of(2026, 12, 10)), completedDates = setOf(LocalDate.of(2026, 12, 7)),
            category = Category.PERSONAL, createdAt = 2L, until = LocalDate.of(2027, 3, 1)),
        Entry(id = "acc", title = "Ραντεβού με τον λογιστή", date = LocalDate.of(2026, 12, 1), time = LocalTime.of(16, 0),
            recurrence = Recurrence.MONTHLY, monthlyWeek = -1, createdAt = 3L),
        Entry(id = "task", title = "Follow up with the partner", date = LocalDate.of(2026, 12, 5),
            taskReminderTime = LocalTime.of(9, 0), createdAt = 4L),
    )
    private val settings: Map<String, Any> = mapOf(
        "lang" to "el", "defaultReminder" to 30, "autoSave" to false, "voiceRate" to 1.25f,
        "someLong" to 1234567890123L, "someSet" to setOf("a", "b"),
        SecurityKeys.HIDE_ON_LOCK to true,
        // These belong to the phone, not the schedule:
        SecurityKeys.APP_LOCK to true, SecurityKeys.LAST_BACKUP to 99L, "askedNotif" to true,
    )
    private val contents = BackupContents(entries, settings, LocalDateTime.of(2026, 12, 4, 21, 30), "0.2.1")

    @Test fun fullRoundTrip() {
        val file = BackupFile.encrypt(contents, pw.toCharArray(), rounds)
        val back = BackupFile.decrypt(file, pw.toCharArray())
        assertEquals(entries, back.entries)
        assertEquals(contents.createdAt, back.createdAt)
        assertEquals("0.2.1", back.appVersion)
        assertEquals("el", back.settings["lang"])
        assertEquals(30, back.settings["defaultReminder"])
        assertEquals(false, back.settings["autoSave"])
        assertEquals(1.25f, back.settings["voiceRate"])
        assertEquals(1234567890123L, back.settings["someLong"])
        assertEquals(setOf("a", "b"), back.settings["someSet"])
        assertEquals(true, back.settings[SecurityKeys.HIDE_ON_LOCK])
    }

    @Test fun phoneOnlySettingsAreLeftOut() {
        val back = BackupFile.decrypt(BackupFile.encrypt(contents, pw.toCharArray(), rounds), pw.toCharArray())
        assertFalse(SecurityKeys.APP_LOCK in back.settings)
        assertFalse(SecurityKeys.LAST_BACKUP in back.settings)
        assertFalse("askedNotif" in back.settings)
    }

    @Test fun wrongPasswordGivesAClearMessage() {
        val file = BackupFile.encrypt(contents, pw.toCharArray(), rounds)
        try {
            BackupFile.decrypt(file, "my backup pas".toCharArray()); fail()
        } catch (e: BackupException.WrongPassword) {
            assertTrue(e.message!!.startsWith("Wrong password"))
        }
    }

    @Test fun emptyScheduleRoundTrip() {
        val empty = BackupContents(emptyList(), emptyMap(), LocalDateTime.of(2026, 12, 4, 8, 0), "0.2.1")
        assertEquals(empty, BackupFile.decrypt(BackupFile.encrypt(empty, pw.toCharArray(), rounds), pw.toCharArray()))
    }

    @Test fun newerContentFormatIsRefused() {
        try {
            BackupFile.parse("""{"format":99,"entries":[]}"""); fail()
        } catch (_: BackupException.TooNew) {
        }
    }

    @Test fun garbageInsideIsNotABackup() {
        try {
            BackupFile.parse("not json"); fail()
        } catch (_: BackupException.NotABackup) {
        }
        try {
            BackupFile.parse("""{"format":1}"""); fail()
        } catch (_: BackupException.NotABackup) {
        }
    }

    @Test fun olderSavedEntriesStillLoad() {
        // v1 entries.json stored a single "reminder" number.
        val v1 = org.json.JSONObject("""{"id":"x","title":"Dentist","date":"2026-12-10","time":"17:30","reminder":15,"recurrence":"NONE","category":"PERSONAL"}""")
        val e = EntryJson.fromJson(v1)
        assertEquals(listOf(15), e.reminders)
        assertEquals(LocalTime.of(17, 30), e.time)
    }

    @Test fun entriesSavedBeforeSeriesEndsHaveNoEnd() {
        // Saved by v0.5 (no "until"): the repeat keeps going, as before.
        val v2 = org.json.JSONObject("""{"v":2,"id":"g","title":"Gym","date":"2026-12-07","time":"07:00","reminders":[15],"recurrence":"WEEKLY","weekDays":["MONDAY"],"skipped":["2026-12-14"],"category":"PERSONAL","completed":[],"createdAt":5}""")
        val e = EntryJson.fromJson(v2)
        assertEquals(null, e.until)
        assertTrue(e.occursOn(LocalDate.of(2030, 1, 7)))
        assertFalse(e.occursOn(LocalDate.of(2026, 12, 14)))
        assertFalse(EntryJson.toJson(e).has("until"))
        // A saved end date comes back, and a broken one is ignored rather than losing the entry.
        assertEquals(LocalDate.of(2027, 1, 31), EntryJson.fromJson(EntryJson.toJson(e.copy(until = LocalDate.of(2027, 1, 31)))).until)
        assertEquals(null, EntryJson.fromJson(org.json.JSONObject(v2.toString()).put("until", "soon")).until)
    }
}
