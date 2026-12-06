package com.tempo.planner.data

import com.tempo.planner.core.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Restoring a backup over a phone that already has data (external review finding 4). */
class RestoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private val day = LocalDate.of(2026, 12, 9)

    // What is on this phone now: its own notes, lists, place reminders and phone-only settings.
    private val phoneSettings: Map<String, Any> = mapOf(
        "lists" to """[{"id":"n1","list":"notes","text":"old note"}]""",
        "placeReminders" to """[{"id":"p1","text":"buy bread"}]""",
        "placeHome" to "37.9,23.7,150",
        "language" to "el",
        SecurityKeys.APP_LOCK to true,
        Prefs.KEY_CALL_TOKEN to "this-phone-token",
        "askedSendSms" to true,
    )

    // The backup: made before any notes, lists or place reminders existed.
    private val backupSettings: Map<String, Any> = mapOf("language" to "en", "briefingEnabled" to true)

    @Test fun settingsAreReplacedAsASet() {
        val plan = BackupFile.restorePlan(phoneSettings, backupSettings)
        // Everything from the backup is written...
        assertEquals(backupSettings, plan.put)
        // ...and what the backup doesn't have is removed: no old notes, lists or place reminders left behind.
        assertEquals(setOf("lists", "placeReminders", "placeHome"), plan.remove)
        // Phone-only settings are kept as they are on this phone.
        for (k in listOf(SecurityKeys.APP_LOCK, Prefs.KEY_CALL_TOKEN, "askedSendSms")) {
            assertFalse(k, k in plan.remove)
            assertFalse(k, k in plan.put)
        }
        val after = phoneSettings - plan.remove + plan.put
        assertEquals("en", after["language"])
        assertNull(after["lists"])
        assertEquals(true, after[SecurityKeys.APP_LOCK])
    }

    @Test fun alertSoundsAndAnimatedTilesComeFromTheBackup() {
        val phone = mapOf<String, Any>("sound_starting" to "vektor:glass", "animatedTiles" to false, "sound_wrap" to "silent")
        // A v0.6 backup with its own choices: they are written, the phone's other sound choice is removed (back to default).
        val v06 = mapOf<String, Any>("sound_starting" to "vektor:beacon", "animatedTiles" to true)
        val plan = BackupFile.restorePlan(phone, v06)
        assertEquals(v06, plan.put)
        assertEquals(setOf("sound_wrap"), plan.remove)
        // A v0.5 backup knows neither setting: both go back to their defaults.
        val v05 = BackupFile.restorePlan(phone, mapOf("language" to "en"))
        assertEquals(setOf("sound_starting", "animatedTiles", "sound_wrap"), v05.remove)
    }

    @Test fun backupRoundTripKeepsNewSettings() {
        val c = BackupContents(emptyList(), mapOf("sound_birthday" to "vektor:chime", "animatedTiles" to false, "placeReminders" to "[]"),
            LocalDateTime.of(2026, 12, 6, 21, 0), "0.6.1")
        val back = BackupFile.parse(BackupFile.build(c))
        assertEquals(c.settings, back.settings)
    }

    @Test fun deviceOnlyKeysInABackupAreIgnored() {
        val plan = BackupFile.restorePlan(phoneSettings, backupSettings + (SecurityKeys.APP_LOCK to false))
        assertFalse(SecurityKeys.APP_LOCK in plan.put)
    }

    @Test fun restoreOverExistingScheduleLeavesOnlyTheBackup() {
        val f = File(tmp.root, "entries.json")
        val store = EntryStore(f)
        store.save(listOf(Entry(id = "here1", title = "On the phone", date = day), Entry(id = "here2", title = "Also here", date = day)))
        val backup = listOf(Entry(id = "b1", title = "From backup", date = day, time = LocalTime.of(9, 0), reminders = listOf(15)))
        store.save(backup)
        assertEquals(listOf("b1"), EntryStore(f).load().map { it.id })
    }

    @Test fun interruptedRestoreCanBeFinished() {
        val j = RestoreJournal(tmp.root)
        assertFalse(j.isPending)
        val contents = BackupContents(
            entries = listOf(Entry(id = "b1", title = "From backup", date = day)),
            settings = backupSettings,
            createdAt = LocalDateTime.of(2026, 12, 1, 10, 0),
            appVersion = "0.6.1",
        )
        j.write(contents)
        // The app is killed here. On the next start a fresh journal object finds the same restore.
        val again = RestoreJournal(tmp.root)
        assertTrue(again.isPending)
        val read = again.read()!!
        assertEquals(listOf("b1"), read.entries.map { it.id })
        assertEquals(backupSettings, read.settings)
        again.clear()
        assertFalse(RestoreJournal(tmp.root).isPending)
        assertFalse(File(tmp.root, "restore.pending.json.tmp").exists())
    }

    @Test fun damagedJournalIsNotApplied() {
        File(tmp.root, "restore.pending.json").writeText("{ not json")
        val j = RestoreJournal(tmp.root)
        assertTrue(j.isPending)
        assertNull(j.read())
    }

    private fun contents() = BackupContents(
        entries = listOf(Entry(id = "b1", title = "From backup", date = day)),
        settings = backupSettings,
        createdAt = LocalDateTime.of(2026, 12, 1, 10, 0),
        appVersion = "0.6.2",
    )

    @Test fun failedSettingsSaveKeepsTheJournal() {
        // SharedPreferences.commit() returned false: the restore must stay pending, not be marked done.
        val j = RestoreJournal(tmp.root)
        assertFalse(j.runWith(contents()) { false })
        assertTrue(RestoreJournal(tmp.root).isPending)
        assertEquals(listOf("b1"), RestoreJournal(tmp.root).read()!!.entries.map { it.id })
    }

    @Test fun crashWhileApplyingKeepsTheJournal() {
        val j = RestoreJournal(tmp.root)
        assertFalse(j.runWith(contents()) { throw IllegalStateException("disk full") })
        assertTrue(RestoreJournal(tmp.root).isPending)
    }

    @Test fun successfulRestoreClearsTheJournal() {
        val j = RestoreJournal(tmp.root)
        var applied: BackupContents? = null
        assertTrue(j.runWith(contents()) { applied = it; true })
        assertEquals(listOf("b1"), applied!!.entries.map { it.id })
        assertFalse(RestoreJournal(tmp.root).isPending)
    }

    @Test fun nextStartRetriesUntilTheSettingsAreSaved() {
        val j = RestoreJournal(tmp.root)
        j.runWith(contents()) { false }
        // Next start: saving fails again, so it is still pending and reported as failed.
        assertEquals(false, RestoreJournal(tmp.root).resumeWith { false })
        assertTrue(RestoreJournal(tmp.root).isPending)
        // The start after that: it works, and the journal is gone.
        assertEquals(true, RestoreJournal(tmp.root).resumeWith { it.entries.size == 1 })
        assertFalse(RestoreJournal(tmp.root).isPending)
        // Nothing left to do afterwards.
        assertNull(RestoreJournal(tmp.root).resumeWith { true })
    }

    @Test fun damagedJournalIsDroppedOnResume() {
        File(tmp.root, "restore.pending.json").writeText("{ not json")
        var called = false
        assertNull(RestoreJournal(tmp.root).resumeWith { called = true; true })
        assertFalse(called)
        assertFalse(RestoreJournal(tmp.root).isPending)
    }
}
