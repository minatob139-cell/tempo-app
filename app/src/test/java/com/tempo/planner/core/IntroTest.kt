package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroTest {

    private val newest = Intro.releases.maxOf { it.versionCode }

    @Test
    fun newInstallGetsTheWelcomeOnly() {
        assertEquals(IntroKind.WELCOME, Intro.decide(current = newest, lastSeen = 0, freshInstall = true))
    }

    @Test
    fun updateFromBeforeThisFeatureGetsWhatsNew() {
        // Updating from 0.9.0, which never recorded anything: not a fresh install.
        assertEquals(IntroKind.WHATS_NEW, Intro.decide(current = newest, lastSeen = 0, freshInstall = false))
        assertEquals(listOf(newest), Intro.whatsNew(lastSeen = 0, current = newest).map { it.versionCode })
    }

    @Test
    fun shownOnceThenNeverAgain() {
        assertNull(Intro.decide(current = newest, lastSeen = newest, freshInstall = false))
        assertNull(Intro.decide(current = newest, lastSeen = newest, freshInstall = true))
        // A downgrade (or a restored older value) shows nothing either.
        assertNull(Intro.decide(current = newest, lastSeen = newest + 3, freshInstall = false))
    }

    @Test
    fun updateWithNoNotesShowsNothing() {
        // A later version without its own entry: nothing new since the last card.
        assertNull(Intro.decide(current = newest + 1, lastSeen = newest, freshInstall = false))
    }

    @Test
    fun skippedVersionsAreCombinedNewestFirst() {
        val oldest = Intro.releases.minOf { it.versionCode }
        val shown = Intro.whatsNew(lastSeen = oldest - 1, current = newest)
        assertEquals(Intro.releases.map { it.versionCode }.sortedDescending(), shown.map { it.versionCode })
        assertTrue(shown.sumOf { it.itemsEn.size } <= Intro.MAX_NEW_ITEMS)
        assertEquals(IntroKind.WHATS_NEW, Intro.decide(current = newest, lastSeen = oldest - 1, freshInstall = false))
    }

    @Test
    fun laterVersionWithoutNotesReusesTheLastOnes() {
        assertEquals(newest, Intro.notesFor(newest + 2)?.versionCode)
        assertNull(Intro.notesFor(Intro.releases.minOf { it.versionCode } - 1))
    }

    @Test
    fun releaseNotesAreWellFormed() {
        val codes = Intro.releases.map { it.versionCode }
        assertEquals("newest first, no repeats", codes.sortedDescending().distinct(), codes)
        Intro.releases.forEach { r ->
            assertEquals("${r.versionName}: same number of lines in English and Greek", r.itemsEn.size, r.itemsEl.size)
            assertTrue("${r.versionName}: at least one line", r.itemsEn.isNotEmpty())
            assertTrue(r.versionName.matches(Regex("""\d+\.\d+\.\d+""")))
            (r.itemsEn + r.itemsEl).forEach { assertTrue("too long for the cover screen: $it", it.length <= 130) }
        }
    }

    @Test
    fun welcomeCardsAreShortAndUseRealCommands() {
        val all = VoiceCommands.groups.flatMap { it.examples }
        assertTrue(Intro.welcome.size in 3..4)
        Intro.welcome.forEach { card ->
            assertTrue(card.titleEn, card.examples.isNotEmpty() && card.examples.size <= 2)
            // Every example is on the Voice commands list, so VoiceCommandsTest checks it in both languages.
            card.examples.forEach { assertTrue(it.en, it in all) }
            assertTrue("${card.titleEn}: body too long for the cover screen", card.bodyEn.length <= 200 && card.bodyEl.length <= 240)
            assertTrue(card.titleEl.isNotBlank() && card.bodyEl.isNotBlank())
        }
    }

    @Test
    fun noPersonalDataOnTheCards() {
        // Examples use the sample names of the Voice commands list, never numbers or addresses.
        val text = Intro.welcome.flatMap { listOf(it.bodyEn, it.bodyEl) + it.examples.flatMap { e -> listOf(e.en, e.el) } } +
            Intro.releases.flatMap { it.itemsEn + it.itemsEl }
        text.forEach { assertTrue("digits that look like a phone number: $it", !Regex("""\d{6,}""").containsMatchIn(it.replace(" ", ""))) }
        text.forEach { assertTrue("e-mail or link: $it", !it.contains('@') && !it.contains("http")) }
    }

    @Test
    fun heading() {
        assertEquals("What's new in 0.10", Intro.heading("0.10.0", greek = false))
        assertEquals("Τι νέο στην έκδοση 0.10.1", Intro.heading("0.10.1", greek = true))
    }
}
