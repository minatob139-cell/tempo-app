package com.tempo.planner.core

import com.tempo.planner.core.VoiceCommands.Check
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Every example on the "Voice commands" screen, in English and Greek, must do what the screen says.
 * The routing mirrors MainViewModel.onUtterance: help first, then the morning brief, then news, then messages and calls, then the assistant.
 */
class VoiceCommandsTest {
    /** Friday 4 December 2026, 15:00 (afternoon, so "today" still has open items). */
    private val now = LocalDateTime.of(2026, 12, 4, 15, 0)
    private val today = now.toLocalDate()
    private val tomorrow = today.plusDays(1)

    private val entries = listOf(
        Entry(id = "dentist", title = "Dentist", date = tomorrow, time = LocalTime.of(10, 0)),
        Entry(id = "dentist-el", title = "Οδοντίατρος", date = tomorrow, time = LocalTime.of(10, 0)),
        Entry(id = "gym", title = "Gym", date = LocalDate.of(2026, 12, 7), time = LocalTime.of(7, 0)),
        Entry(id = "gym-el", title = "Γυμναστήριο", date = LocalDate.of(2026, 12, 7), time = LocalTime.of(7, 0)),
        Entry(id = "bank", title = "Bank call", date = today),
        Entry(id = "bank-el", title = "Τηλεφώνημα στην τράπεζα", date = today),
        Entry(id = "vitamins", title = "Vitamins", date = today.minusDays(7), time = LocalTime.of(21, 0), recurrence = Recurrence.DAILY),
        Entry(id = "vitamins-el", title = "Βιταμίνες", date = today.minusDays(7), time = LocalTime.of(21, 0), recurrence = Recurrence.DAILY),
    )

    private fun route(text: String, greek: Boolean): Any = when {
        VoiceCommands.isHelpRequest(text) -> Check.HELP
        Briefing.isBriefRequest(text) -> Check.BRIEF
        NewsSpeech.isNewsRequest(text) -> Check.NEWS
        NewsSpeech.isMoreNews(text, afterNews = false) -> Check.MORE_NEWS
        WeatherSpeech.parse(text, now) != null -> WeatherSpeech.parse(text, now)!!
        Clock.parse(text, now) != null -> Clock.parse(text, now)!!
        Places.parse(text) != null -> Places.parse(text)!!
        Messaging.parse(text) != null -> Check.MESSAGE
        Lists.parse(text) != null -> Lists.parse(text)!!
        Calling.parse(text, now) != null -> Check.CALL
        else -> Assistant.interpret(text, entries, now)
    }

    private fun verify(ex: VoiceCommands.Example, greek: Boolean) {
        val text = ex.text(greek)
        val label = "${ex.check} ${if (greek) "EL" else "EN"}: \"$text\""
        val r = route(text, greek)
        fun create(): Draft {
            assertTrue("$label should create an entry, got $r", r is Reply.Create)
            val d = (r as Reply.Create).parse.draft
            assertTrue("$label: empty title", d.title.isNotBlank())
            return d
        }
        fun answer(vararg titles: String) {
            assertTrue("$label should answer, got $r", r is Reply.Answer)
            if (titles.isNotEmpty()) assertTrue("$label: title was ${(r as Reply.Answer).title}", r.title in titles)
        }
        fun act(en: String, el: String) {
            assertTrue("$label should change an entry, got ${(r as? Reply)?.speech ?: r}", r is Reply.Act)
            assertEquals(label, if (greek) el else en, (r as Reply.Act).label)
        }
        when (ex.check) {
            Check.CREATE_TIMED -> create().let { assertNotNull("$label: no time", it.time); assertFalse(label, it.promise); assertEquals(label, Recurrence.NONE, it.recurrence) }
            Check.CREATE_TASK -> {
                create().let { assertNull("$label: should have no time", it.time); assertEquals(label, Recurrence.NONE, it.recurrence) }
                assertFalse("$label: date not understood", (r as Reply.Create).parse.dateImplicit)
            }
            Check.REPEAT -> create().let { assertNotEquals("$label: no repeat", Recurrence.NONE, it.recurrence); assertFalse(label, (r as Reply.Create).parse.unsupportedRepeat) }
            Check.REMINDER -> create().let { assertTrue("$label: reminders ${it.reminders}", it.reminders.any { m -> m != 15 } || it.reminders.size > 1); assertNotNull(label, it.time) }
            Check.BIRTHDAY -> create().let { assertEquals(label, Recurrence.YEARLY, it.recurrence) }
            Check.PROMISE -> create().let { assertTrue("$label: not a promise", it.promise); assertNotNull("$label: no person", it.promisedTo) }
            Check.PROMISE_QUERY -> answer("Promises", "Υποσχέσεις")
            Check.GAME_PLAN -> answer("Today's game plan", "Το πλάνο της ημέρας")
            Check.NEXT -> answer("Next up", "Επόμενο")
            Check.DAY -> answer()
            Check.WEEK -> answer("This week", "Αυτή την εβδομάδα")
            Check.FREE -> answer("Free", "Busy", "Διαθέσιμος", "Κατειλημμένος")
            Check.STILL_OPEN -> answer(Wrap.title(greek))
            Check.RECAP -> answer(DayRecap.title(greek))
            Check.BIRTHDAY_QUERY -> answer("Next 30 days", "Επόμενες 30 μέρες")
            Check.BRIEF -> assertEquals(label, Check.BRIEF, r)
            Check.NEWS -> assertEquals(label, Check.NEWS, r)
            Check.MORE_NEWS -> assertEquals(label, Check.MORE_NEWS, r)
            Check.MORE_AFTER_NEWS -> {
                assertTrue(label, NewsSpeech.isMoreNews(text, afterNews = true))
                assertFalse("$label must not mean news out of the blue", NewsSpeech.isMoreNews(text, afterNews = false))
            }
            Check.MOVE_ALL -> act("Moved to tomorrow", "Για αύριο")
            Check.CANCEL -> act("Cancelled", "Ακυρώθηκε")
            Check.MOVE -> act("Moved", "Μεταφέρθηκε")
            Check.DONE -> act("Done", "Ολοκληρώθηκε")
            Check.REPEAT_SCOPE -> {
                assertTrue("$label should ask which ones, got $r", r is Reply.AskScope)
                assertTrue(label, (r as Reply.AskScope).ask.offerFollowing)
            }
            Check.HELP -> assertEquals(label, Check.HELP, r)
            Check.CALL -> {
                assertEquals(label, Check.CALL, r)
                assertNotNull("$label: no name", Calling.parse(text, now)?.name)
            }
            Check.MESSAGE -> {
                assertEquals(label, Check.MESSAGE, r)
                val m = Messaging.parse(text)!!
                assertNotNull("$label: no name", m.name)
                assertTrue("$label: no text", !m.body.isNullOrBlank())
            }
            Check.WEATHER -> assertTrue("$label: $r", r is WeatherAsk && r.date == tomorrow && !r.aboutRain)
            Check.RAIN -> assertTrue("$label: $r", r is WeatherAsk && r.date == today && r.aboutRain)
            Check.LIST_ADD -> assertEquals(label, ListCommand.Add(Lists.SHOPPING, if (greek) listOf("Γάλα", "Αυγά") else listOf("Milk", "Eggs"), greek), r)
            Check.LIST_READ -> assertEquals(label, ListCommand.Read(Lists.SHOPPING, greek), r)
            Check.LIST_REMOVE -> assertTrue("$label: $r", r is ListCommand.Remove && r.list == Lists.SHOPPING && r.items.size == 1)
            Check.NOTE -> assertTrue("$label: $r", r is ListCommand.Note && r.text.isNotBlank() && Regex("\\d{4}").containsMatchIn(r.text))
            Check.NOTES_READ -> assertEquals(label, ListCommand.Read(Lists.NOTES, greek), r)
            Check.TIMER -> assertEquals(label, ClockRequest.Timer(600, null, greek), r)
            Check.TIMER_CANCEL -> assertEquals(label, ClockRequest.CancelTimer(greek), r)
            Check.ALARM -> assertTrue("$label: $r", r is ClockRequest.Alarm && r.time == LocalTime.of(7, 0))
            Check.PLACE -> assertTrue("$label: $r", r is PlaceReminder && r.text.isNotBlank())
            Check.CALL_REMINDER -> create().let {
                assertNotNull("$label: no time", it.time)
                assertNotNull("$label: no Call button for \"${it.title}\"", Calling.targetOfTitle(it.title))
            }
        }
        // Only the help examples open help.
        if (ex.check != Check.HELP) assertFalse("$label is caught by help", VoiceCommands.isHelpRequest(text))
        if (ex.check != Check.BRIEF) assertFalse("$label is caught by the morning brief", Briefing.isBriefRequest(text))
    }

    @Test fun everyEnglishExampleWorks() = VoiceCommands.all.forEach { verify(it, greek = false) }

    @Test fun everyGreekExampleWorks() = VoiceCommands.all.forEach { verify(it, greek = true) }

    @Test fun everyCommandTypeIsListed() {
        val listed = VoiceCommands.all.map { it.check }.toSet()
        val missing = Check.values().toSet() - listed
        if (missing.isNotEmpty()) fail("No example on the Voice commands screen for: $missing")
    }

    @Test fun greekExamplesAreGreek() = VoiceCommands.all.forEach {
        assertTrue("\"${it.el}\" is not Greek", Assistant.isGreek(it.el))
        assertFalse("\"${it.en}\" is not English", Assistant.isGreek(it.en))
    }

    @Test fun helpPhrases() {
        listOf("help", "Help me", "What can I say?", "what can you do", "voice commands", "Show me the commands",
            "Βοήθεια", "βοήθεια!", "Τι μπορώ να πω;", "Τι μπορείς να κάνεις;", "εντολές", "Δείξε μου τις εντολές")
            .forEach { assertTrue(it, VoiceCommands.isHelpRequest(it)) }
    }

    @Test fun helpInsideACommandStillCreates() {
        listOf("Help Maria move on Saturday at 10am", "Help desk call tomorrow at 9am", "Βοήθεια στη Μαρία το Σάββατο στις 10 το πρωί")
            .forEach { assertFalse(it, VoiceCommands.isHelpRequest(it)) }
    }
}
