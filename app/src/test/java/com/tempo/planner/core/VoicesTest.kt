package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoicesTest {
    private val gbFemale = VoiceOption("en-gb-x-gba-local", "en-GB", quality = 400)
    private val gbMale = VoiceOption("en-gb-x-gbb-local", "en-GB", quality = 400)
    private val gbOnline = VoiceOption("en-gb-x-gbb-network", "en-GB", quality = 400, needsNetwork = true)
    private val us = VoiceOption("en-us-x-iol-local", "en-US", quality = 400)
    private val au = VoiceOption("en-au-x-aua-local", "en-AU", quality = 300)
    private val greek = VoiceOption("el-gr-x-vfz-local", "el-GR", quality = 400)
    private val greekMissing = VoiceOption("el-gr-x-abc-local", "el-GR", installed = false)
    private val german = VoiceOption("de-de-x-deb-local", "de-DE")
    private val all = listOf(au, us, gbOnline, german, greekMissing, gbMale, greek, gbFemale)

    @Test fun englishListIsUkFirstOfflineFirstAndExcludesOtherLanguages() {
        val list = Voices.forLanguage(all, greek = false).map { it.name }
        assertEquals(
            listOf("en-gb-x-gba-local", "en-gb-x-gbb-local", "en-gb-x-gbb-network", "en-us-x-iol-local", "en-au-x-aua-local"),
            list,
        )
    }

    @Test fun greekListHasOnlyGreek() {
        assertEquals(setOf(greek.name, greekMissing.name), Voices.forLanguage(all, greek = true).map { it.name }.toSet())
    }

    @Test fun duplicateNamesAreListedOnce() {
        assertEquals(1, Voices.forLanguage(listOf(us, us.copy()), greek = false).size)
    }

    @Test fun genderFromKnownGoogleCodesSamsungNamesAndFeatures() {
        assertEquals(VoiceGender.FEMALE, Voices.gender(gbFemale))
        assertEquals(VoiceGender.MALE, Voices.gender(gbOnline))
        assertEquals(VoiceGender.MALE, Voices.gender(VoiceOption("en-US-SMTm00", "en-US")))
        assertEquals(VoiceGender.FEMALE, Voices.gender(VoiceOption("el-GR-SMTf00", "el-GR")))
        assertEquals(VoiceGender.FEMALE, Voices.gender(VoiceOption("x", "en-US", features = setOf("female"))))
        assertEquals(VoiceGender.UNKNOWN, Voices.gender(greek))
    }

    @Test fun labelsNumberVoicesPerRegionWithGenderWhenKnown() {
        val labels = Voices.labels(Voices.forLanguage(all, greek = false))
        assertEquals("UK · Voice 1 · Female", labels[gbFemale.name])
        assertEquals("UK · Voice 2 · Male", labels[gbMale.name])
        assertEquals("UK · Voice 3 · Male", labels[gbOnline.name])
        assertEquals("US · Voice 1 · Male", labels[us.name])
        assertEquals("Australia · Voice 1", labels[au.name])
        assertEquals("Greece · Voice 2", Voices.labels(Voices.forLanguage(all, true))[greek.name])
    }

    @Test fun detailsSayOfflineOnlineOrDownload() {
        assertEquals("Works offline · High quality", Voices.details(gbMale))
        assertEquals("Needs internet · High quality", Voices.details(gbOnline))
        assertEquals("Download needed · Normal quality", Voices.details(greekMissing))
        assertEquals("Works offline · Very high quality", Voices.details(us.copy(quality = 500)))
    }

    @Test fun resolveKeepsAnAvailableVoice() {
        assertEquals(gbMale, Voices.resolve(gbMale.name, all, greek = false))
        assertEquals(greek, Voices.resolve(greek.name, all, greek = true))
    }

    @Test fun resolveFallsBackToDefaultWhenVoiceIsGoneMissingOrWrongLanguage() {
        assertNull(Voices.resolve(null, all, greek = false))
        assertNull(Voices.resolve("en-gb-x-removed-local", all, greek = false))
        assertNull(Voices.resolve(greekMissing.name, all, greek = true))
        assertNull(Voices.resolve(greek.name, all, greek = false))
        assertNull(Voices.resolve(gbMale.name, emptyList(), greek = false))
    }

    @Test fun rateAndPitchAreKeptInRange() {
        assertEquals(VoiceSettings.MIN_RATE, Voices.clampRate(0.1f))
        assertEquals(VoiceSettings.MAX_RATE, Voices.clampRate(5f))
        assertEquals(1.2f, Voices.clampRate(1.2f))
        assertEquals(VoiceSettings.MIN_PITCH, Voices.clampPitch(0f))
        assertEquals(VoiceSettings.MAX_PITCH, Voices.clampPitch(3f))
    }

    @Test fun describeSpeed() {
        assertEquals("Normal", Voices.describe(1.05f, 1.05f, "Slower", "Faster"))
        assertEquals("Slower", Voices.describe(0.8f, 1.05f, "Slower", "Faster"))
        assertEquals("Faster", Voices.describe(1.3f, 1.05f, "Slower", "Faster"))
    }

    @Test fun voiceForPicksTheRightLanguage() {
        val s = VoiceSettings(englishVoice = "en1", greekVoice = "el1")
        assertEquals("en1", s.voiceFor(false))
        assertEquals("el1", s.voiceFor(true))
    }
}
