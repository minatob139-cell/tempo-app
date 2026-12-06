package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertSoundsTest {

    // ---------------- which alert is which ----------------
    @Test fun startingNowWinsOverEverything() {
        assertEquals(AlertKind.STARTING, AlertKind.forReminder(startingNow = true, promise = true, personalDate = true))
    }

    @Test fun promisesBirthdaysAndPlainReminders() {
        assertEquals(AlertKind.PROMISE, AlertKind.forReminder(startingNow = false, promise = true, personalDate = false))
        assertEquals(AlertKind.BIRTHDAY, AlertKind.forReminder(startingNow = false, promise = false, personalDate = true))
        assertEquals(AlertKind.REMINDER, AlertKind.forReminder(startingNow = false, promise = false, personalDate = false))
    }

    @Test fun everyKindHasEnglishAndGreekLabels() {
        AlertKind.entries.forEach {
            assertTrue(it.en.isNotBlank() && it.el.isNotBlank() && it.enHint.isNotBlank() && it.elHint.isNotBlank())
            assertTrue("${it.el} should be Greek", it.el.any { c -> c in 'Α'..'ω' })
        }
        assertEquals(AlertKind.entries.size, AlertKind.entries.map { it.key }.toSet().size)
    }

    @Test fun parentsExistAndHaveAChannelBeforeTheirChildren() {
        AlertKind.entries.filter { it.parentKey != null }.forEach {
            val p = it.parent!!
            assertTrue(p.legacyChannel != null)
            assertTrue(p.ordinal < it.ordinal)
        }
    }

    // ---------------- saving a choice ----------------
    @Test fun choicesSurviveSaving() {
        val all = listOf(
            SoundChoice.PhoneDefault,
            SoundChoice.Silent,
            SoundChoice.Vektor(VektorTones.byId("chime")!!),
            SoundChoice.Phone("content://media/internal/audio/media/42?title=Spacebar", "Spacebar"),
            SoundChoice.Phone("content://media/internal/audio/media/7", "Ήχος: Ουράνιο τόξο"),
        )
        all.forEach { assertEquals(it, SoundChoice.decode(it.encode())) }
    }

    @Test fun unreadableChoiceFallsBack() {
        val fallback = SoundChoice.Vektor(VektorTones.byId("beacon")!!)
        listOf(null, "", "nonsense", "vektor:gone", "phone:Title only").forEach {
            assertEquals(it, fallback, SoundChoice.decode(it, fallback))
        }
    }

    @Test fun eachKindSoundsDifferentOutOfTheBox() {
        val sounds = AlertKind.entries.filter { it != AlertKind.BRIEFING }.map { AlertSounds.defaultFor(it) }
        assertEquals("only reminders and the briefing share the phone sound", sounds.size, sounds.toSet().size)
        assertEquals(SoundChoice.PhoneDefault, AlertSounds.defaultFor(AlertKind.REMINDER))
        assertEquals(SoundChoice.PhoneDefault, AlertSounds.defaultFor(AlertKind.BRIEFING))
    }

    @Test fun defaultIsNotStoredSoANewDefaultStillApplies() {
        val k = AlertKind.STARTING
        assertEquals(null, AlertSounds.toSave(k, AlertSounds.defaultFor(k)))
        assertEquals(AlertSounds.defaultFor(k), AlertSounds.choice(k, null))
        val glass = SoundChoice.Vektor(VektorTones.byId("glass")!!)
        assertEquals(glass, AlertSounds.choice(k, AlertSounds.toSave(k, glass)))
    }

    @Test fun bundledTonesAreUniqueAndNamedForAndroidResources() {
        assertEquals(VektorTones.all.size, VektorTones.all.map { it.id }.toSet().size)
        VektorTones.all.forEach {
            assertTrue(it.res.matches(Regex("[a-z][a-z0-9_]*")))
            assertTrue(it.el.isNotBlank())
        }
        AlertKind.entries.forEach { k ->
            (AlertSounds.defaultFor(k) as? SoundChoice.Vektor)?.let { assertTrue(it.tone in VektorTones.all) }
        }
    }

    @Test fun labels() {
        assertEquals("Phone default", SoundChoice.PhoneDefault.label(false))
        assertEquals("Χωρίς ήχο", SoundChoice.Silent.label(true))
        assertEquals("Vektor · Chime", SoundChoice.Vektor(VektorTones.byId("chime")!!).label(false))
        assertEquals("Phone sound", SoundChoice.Phone("content://x", "").label(false))
    }

    // ---------------- notification channels ----------------
    private val quiet = "reminders_quiet_v1"

    @Test fun firstRunAfterUpdateKeepsTheOldReminderChannel() {
        val p = AlertChannels.plan(AlertKind.REMINDER, stored = null, existing = listOf("reminders_v1", "briefing_v1", quiet), stamp = 1000)
        assertEquals("reminders_v1", p.id)
        assertFalse(p.create)
        assertTrue(p.delete.isEmpty())
    }

    @Test fun newKindGetsItsOwnChannel() {
        val p = AlertChannels.plan(AlertKind.STARTING, stored = null, existing = listOf("reminders_v1", quiet), stamp = 1000)
        assertTrue(p.create)
        assertEquals(AlertChannels.idFor(AlertKind.STARTING, 1000), p.id)
        assertTrue(p.delete.isEmpty())
    }

    @Test fun freshInstallCreatesChannels() {
        val p = AlertChannels.plan(AlertKind.REMINDER, stored = null, existing = emptyList(), stamp = 5)
        assertTrue(p.create)
        assertTrue(p.id.startsWith("alert_reminder_"))
    }

    @Test fun existingChannelIsReused() {
        val id = AlertChannels.idFor(AlertKind.PROMISE, 77)
        val p = AlertChannels.plan(AlertKind.PROMISE, stored = id, existing = listOf(id, quiet), stamp = 999)
        assertEquals(id, p.id)
        assertFalse(p.create)
        assertTrue(p.delete.isEmpty())
    }

    @Test fun newSoundMovesToANewChannelAndDeletesTheOldOne() {
        val p = AlertChannels.plan(AlertKind.REMINDER, stored = null, existing = listOf("reminders_v1", "briefing_v1", quiet), stamp = 2000, soundChanged = true)
        assertTrue(p.create)
        assertNotEquals("reminders_v1", p.id)
        assertEquals(listOf("reminders_v1"), p.delete)

        val again = AlertChannels.plan(AlertKind.REMINDER, stored = p.id, existing = listOf(p.id, "briefing_v1", quiet), stamp = 3000, soundChanged = true)
        assertNotEquals(p.id, again.id)
        assertEquals(listOf(p.id), again.delete)
    }

    @Test fun neverTouchesOtherKindsOrTheQuietChannel() {
        val starting = AlertChannels.idFor(AlertKind.STARTING, 1)
        val p = AlertChannels.plan(AlertKind.REMINDER, stored = "reminders_v1", existing = listOf("reminders_v1", starting, "briefing_v1", quiet), stamp = 9, soundChanged = true)
        assertEquals(listOf("reminders_v1"), p.delete)
        assertFalse(AlertChannels.belongsTo(AlertKind.REMINDER, quiet))
        assertFalse(AlertChannels.belongsTo(AlertKind.REMINDER, starting))
    }

    @Test fun leftoverDuplicatesAreCleanedUp() {
        val a = AlertChannels.idFor(AlertKind.WRAP, 1)
        val b = AlertChannels.idFor(AlertKind.WRAP, 2)
        val p = AlertChannels.plan(AlertKind.WRAP, stored = b, existing = listOf(a, b), stamp = 3)
        assertEquals(b, p.id)
        assertEquals(listOf(a), p.delete)
    }

    @Test fun missingSavedChannelGetsAFreshIdNotTheOldOne() {
        // e.g. the saved id came back from a backup: re-creating a deleted id would bring back its old sound.
        val old = AlertChannels.idFor(AlertKind.PLACE, 50)
        val p = AlertChannels.plan(AlertKind.PLACE, stored = old, existing = emptyList(), stamp = 50)
        assertTrue(p.create)
        assertNotEquals(old, p.id)
    }

    @Test fun clockGoingBackStillGivesANewId() {
        val now = AlertChannels.idFor(AlertKind.BIRTHDAY, 100)
        val p = AlertChannels.plan(AlertKind.BIRTHDAY, stored = now, existing = listOf(now), stamp = 100, soundChanged = true)
        assertNotEquals(now, p.id)
    }
}
