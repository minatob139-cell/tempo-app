package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Settings → App language: screens and notifications in English or Greek, separate from the listening language. */
class AppLanguageTest {
    @Test fun storedValuesAreNormalized() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.normalize(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.normalize(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.normalize("de"))
        assertEquals(AppLanguage.GREEK, AppLanguage.normalize(" EL "))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.normalize("en"))
    }

    @Test fun phoneLanguageDecidesOnlyWhenFollowingThePhone() {
        assertTrue(AppLanguage.isGreek("system", "el"))
        assertTrue(AppLanguage.isGreek("system", "el-GR"))
        assertTrue(AppLanguage.isGreek(null, "el_CY"))
        assertFalse(AppLanguage.isGreek("system", "en"))
        assertFalse(AppLanguage.isGreek("system", "de"))
        assertFalse(AppLanguage.isGreek("system", null))
        assertFalse("an explicit English choice wins over a Greek phone", AppLanguage.isGreek("en", "el"))
        assertTrue("an explicit Greek choice wins over an English phone", AppLanguage.isGreek("el", "en"))
    }

    @Test fun perAppLocaleRoundTrips() {
        assertNull(AppLanguage.localeTag("system"))
        assertEquals("el", AppLanguage.localeTag("el"))
        assertEquals("en", AppLanguage.localeTag("en"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLocaleTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLocaleTag(""))
        assertEquals(AppLanguage.GREEK, AppLanguage.fromLocaleTag("el-GR"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLocaleTag("en-US"))
        // A language Vektor doesn't have, set from the phone's settings: show English rather than fail.
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLocaleTag("fr"))
    }

    @Test fun greekCapitalsHaveNoAccents() {
        assertEquals("ΣΗΜΕΡΑ", AppLanguage.upper("Σήμερα"))
        assertEquals("ΔΕΥΤΕΡΑ 7 ΔΕΚΕΜΒΡΙΟΥ", AppLanguage.upper("Δευτέρα 7 Δεκεμβρίου"))
        assertEquals("NEXT UP", AppLanguage.upper("Next up"))
    }

    @Test fun datesUseTheChosenLanguage() {
        val d = LocalDate.of(2026, 12, 7)
        assertEquals("Mon 7 Dec", d.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", AppLanguage.locale(false))))
        assertTrue(d.format(java.time.format.DateTimeFormatter.ofPattern("EEEE", AppLanguage.locale(true))).startsWith("Δευτέρα"))
    }

    @Test fun lockScreenTextsInGreekStillHideTheTitle() {
        val today = LocalDate.of(2026, 12, 7)
        assertEquals("Ραντεβού στις 15:00", Privacy.reminderText(LocalTime.of(15, 0), today, today, startingNow = false, greek = true))
        assertEquals("Ραντεβού αύριο στις 09:30", Privacy.reminderText(LocalTime.of(9, 30), today.plusDays(1), today, startingNow = false, greek = true))
        assertEquals("Υπενθύμιση εργασίας", Privacy.reminderText(null, today, today, startingNow = false, greek = true))
        assertEquals("2 ραντεβού · 1 εργασία σήμερα", Privacy.briefingText(2, 1, greek = true))
        assertEquals("Επόμενο ραντεβού", Privacy.widgetTitle(true))
        // English stays exactly as before.
        assertEquals("Appointment at 15:00", Privacy.reminderText(LocalTime.of(15, 0), today, today, startingNow = false))
        assertEquals(Privacy.WIDGET_TITLE, Privacy.widgetTitle(false))
    }

    @Test fun deckAndCountdownTextsInGreek() {
        assertEquals("2 ραντεβού · 3 εργασίες · τελευταίο στις 19:00", Deck.todayLine(2, 3, LocalTime.of(19, 0), greek = true))
        assertEquals("1 εργασία", Deck.todayLine(0, 1, null, greek = true))
        assertEquals("3 ανοιχτά", Deck.leftText(3, 5, greek = true))
        assertEquals("Όλα έγιναν", Deck.leftText(0, 5, greek = true))
        assertEquals("σε 15 λεπτά", ReminderCountdown.relative(15, LocalDate.of(2026, 12, 7), greek = true))
        assertEquals("in 15 min", ReminderCountdown.relative(15, LocalDate.of(2026, 12, 7)))
        assertEquals("Λίστα αγορών", DeckTile.SHOPPING.title(true))
        assertEquals("Shopping list", DeckTile.SHOPPING.title(false))
    }

    @Test fun backupErrorsInGreek() {
        assertTrue(BackupException.WrongPassword().text(true).startsWith("Λάθος κωδικός"))
        assertEquals(BackupException.WrongPassword().message, BackupException.WrongPassword().text(false))
    }

    @Test fun voiceLabelsInGreek() {
        assertEquals("Κανονική", Voices.describe(1.0f, 1.0f, "Πιο αργά", "Πιο γρήγορα", "Κανονική"))
        assertEquals("Normal", Voices.describe(1.0f, 1.0f, "Slower", "Faster"))
    }
}
