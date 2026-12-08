package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Everyday ways of saying the voice commands, beyond the examples on the Voice commands screen:
 * other word orders, no accents, short forms, "tell"/«πες» for messages, relative moves.
 * The routing mirrors MainViewModel.onUtterance, like VoiceCommandsTest.
 */
class VoiceVariationsTest {
    /** Friday 4 December 2026, 15:00. */
    private val now = LocalDateTime.of(2026, 12, 4, 15, 0)
    private val today = now.toLocalDate()
    private val tomorrow = today.plusDays(1)
    private val monday = LocalDate.of(2026, 12, 7)

    private val entries = listOf(
        Entry(id = "dentist", title = "Dentist", date = tomorrow, time = LocalTime.of(10, 0)),
        Entry(id = "dentist-el", title = "Οδοντίατρος", date = tomorrow, time = LocalTime.of(10, 0)),
        Entry(id = "gym", title = "Gym", date = monday, time = LocalTime.of(7, 0)),
        Entry(id = "gym-el", title = "Γυμναστήριο", date = monday, time = LocalTime.of(7, 0)),
        Entry(id = "bank", title = "Bank call", date = today),
        Entry(id = "bank-el", title = "Τηλεφώνημα στην τράπεζα", date = today),
        Entry(id = "vitamins", title = "Vitamins", date = today.minusDays(7), time = LocalTime.of(21, 0), recurrence = Recurrence.DAILY),
        Entry(id = "vitamins-el", title = "Βιταμίνες", date = today.minusDays(7), time = LocalTime.of(21, 0), recurrence = Recurrence.DAILY),
    )

    private object Help
    private object Brief
    private object News

    private fun route(text: String): Any = when {
        VoiceCommands.isHelpRequest(text) -> Help
        Briefing.isBriefRequest(text) -> Brief
        NewsSpeech.isNewsRequest(text) || NewsSpeech.isMoreNews(text, afterNews = false) -> News
        WeatherSpeech.parse(text, now) != null -> WeatherSpeech.parse(text, now)!!
        Clock.parse(text, now) != null -> Clock.parse(text, now)!!
        Places.parse(text) != null -> Places.parse(text)!!
        Messaging.parse(text) != null -> Messaging.parse(text)!!
        Lists.parse(text) != null -> Lists.parse(text)!!
        Calling.parse(text, now) != null -> Calling.parse(text, now)!!
        else -> Assistant.interpret(text, entries, now)
    }

    private fun create(text: String): Draft {
        val r = route(text)
        assertTrue("\"$text\" should create an entry, got $r", r is Reply.Create)
        return (r as Reply.Create).parse.draft
    }

    private fun act(text: String): Reply.Act {
        val r = route(text)
        assertTrue("\"$text\" should change an entry, got ${(r as? Reply)?.speech ?: r}", r is Reply.Act)
        return r as Reply.Act
    }

    private fun moved(text: String, id: String, date: LocalDate, time: LocalTime) {
        val e = act(text).change.upserts.single()
        assertEquals(text, id, e.id)
        assertEquals(text, date, e.date)
        assertEquals(text, time, e.time)
    }

    @Test fun messagesWithTellAndOtherWordOrders() {
        fun msg(text: String, name: String, body: String) {
            val r = route(text)
            assertTrue("\"$text\" should be a message, got $r", r is MessageRequest)
            assertEquals(text, name, (r as MessageRequest).name)
            assertEquals(text, body, r.body)
        }
        msg("Tell Maria I'm running late", "Maria", "I'm running late")
        msg("Tell Maria that I'm running late", "Maria", "I'm running late")
        msg("Send Maria a message: I'm running late", "Maria", "I'm running late")
        msg("Πες στη Μαρία ότι αργώ", "Μαρία", "Αργώ")
        msg("Πες στον Νίκο πως έρχομαι", "Νίκο", "Έρχομαι")
        msg("Στείλε στον Νίκο ότι έρχομαι", "Νίκο", "Έρχομαι")
        msg("Στείλε στον Νίκο: έρχομαι", "Νίκο", "Έρχομαι")
        msg("Ενημέρωσε τη Μαρία ότι αργώ", "Μαρία", "Αργώ")
        // Not messages: questions and things to do.
        assertTrue(route("Tell me what's next") is Reply.Answer)
        assertTrue(route("Πες μου τι έχω αύριο") is Reply.Answer)
        assertTrue(route("Tell me the news") === News)
        assertNull(Messaging.parse("Στείλε στον Νίκο το αρχείο"))
        assertNull(Messaging.parse("Tell me a joke"))
    }

    @Test fun listsWithoutAListName() {
        assertEquals(ListCommand.Remove(Lists.SHOPPING, listOf("Γάλα"), true), route("Σβήσε το γάλα από τη λίστα"))
        assertEquals(ListCommand.Remove(Lists.SHOPPING, listOf("Γάλα"), true), route("Βγάλε το γάλα από τα ψώνια"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Γάλα", "Αυγά", "Ψωμί"), true), route("Βάλε γάλα, αυγά και ψωμί στη λίστα"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Γάλα", "Αυγά"), true), route("Πρόσθεσε στη λίστα για ψώνια γάλα και αυγά"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Γάλα"), true), route("Βάλε στη λίστα το γάλα"))
        // «για τη δουλειά» names the list «δουλειά», without the article.
        assertEquals(ListCommand.Add("δουλεια", listOf("Τσιμέντο"), true), route("Βάλε τσιμέντο στη λίστα για τη δουλειά"))
        assertEquals(ListCommand.Read("δουλεια", true), route("Τι έχει η λίστα για τη δουλειά;"))
    }

    @Test fun newsHelpAndRecapQuestions() {
        listOf("Τι ειδήσεις έχουμε;", "Ποιες είναι οι ειδήσεις;", "Τι νέα έχουμε;").forEach { assertTrue(it, route(it) === News) }
        listOf("Ποιες εντολές υπάρχουν;", "Τι εντολές ξέρεις;", "Πώς σε χρησιμοποιώ;", "What commands are there?")
            .forEach { assertTrue(it, route(it) === Help) }
        listOf("What did I do today?", "Τι έκανα σήμερα;", "Πως πηγε η μερα μου").forEach {
            val r = route(it)
            assertTrue("$it: $r", r is Reply.Answer && r.title == DayRecap.title(Assistant.isGreek(it)))
        }
    }

    @Test fun moveToABareHourOrByAnAmount() {
        moved("Move the dentist to 12", "dentist", tomorrow, LocalTime.NOON)
        moved("Push the dentist to 12", "dentist", tomorrow, LocalTime.NOON)
        moved("Move the dentist an hour later", "dentist", tomorrow, LocalTime.of(11, 0))
        moved("Push the dentist back an hour", "dentist", tomorrow, LocalTime.of(11, 0))
        moved("Move the dentist half an hour earlier", "dentist", tomorrow, LocalTime.of(9, 30))
        moved("Μετέφερε τον οδοντίατρο μία ώρα αργότερα", "dentist-el", tomorrow, LocalTime.of(11, 0))
        moved("Μετέφερε τον οδοντίατρο μισή ώρα νωρίτερα", "dentist-el", tomorrow, LocalTime.of(9, 30))
    }

    @Test fun greekMoveWithoutGia() {
        // «τη Δευτέρα» here is where it goes, not which one: the dentist is the only one named.
        moved("Μετέφερε τον οδοντίατρο τη Δευτέρα στις 11", "dentist-el", monday, LocalTime.of(11, 0))
        moved("Μετέθεσε τον οδοντίατρο για την Τρίτη", "dentist-el", monday.plusDays(1), LocalTime.of(10, 0))
        moved("Πάνε τον οδοντίατρο στις 12", "dentist-el", tomorrow, LocalTime.NOON)
        moved("Μετέφερε το γυμναστήριο της Δευτέρας στην Τρίτη", "gym-el", monday.plusDays(1), LocalTime.of(7, 0))
        // Not an entry: «Πάνε για καφέ…» still creates.
        assertNotNull(create("Πάνε για καφέ αύριο στις 10").time)
    }

    @Test fun doneSaidInThePast() {
        listOf("I did the bank call", "Done with the bank call", "I finished the bank call", "I've done the bank call")
            .forEach { assertEquals(it, "bank", act(it).change.upserts.single().id) }
        assertEquals("bank-el", act("Έγινε το τηλεφώνημα στην τράπεζα").change.upserts.single().id)
        assertTrue(route("What didn't I do?") is Reply.Answer)
    }

    @Test fun justOneDayOfARepeat() {
        listOf(
            "Ακύρωσε τις βιταμίνες μόνο για αύριο" to "vitamins-el", "Ακύρωσε τις βιταμίνες αύριο μόνο" to "vitamins-el",
            "Cancel the vitamins just tomorrow" to "vitamins", "Cancel the vitamins tomorrow only" to "vitamins",
            "Cancel the vitamins only for tomorrow" to "vitamins", "Skip the vitamins tomorrow" to "vitamins",
        ).forEach { (text, id) ->
            val e = act(text).change.upserts.single()
            assertEquals(text, id, e.id)
            assertEquals(text, setOf(tomorrow), e.skippedDates)
        }
        // Without saying which, it still asks.
        assertTrue(route("Cancel the vitamins tomorrow") is Reply.AskScope)
        assertTrue(route("Ακύρωσε όλες τις βιταμίνες") is Reply.AskScope)
        // «μόνο» about the entry, not a day, is not a scope.
        assertNull(Series.inCommand("Ακύρωσε μόνο το γυμναστήριο"))
    }

    @Test fun timesAndDates() {
        create("Meeting tomorrow at quarter to 7 pm").let { assertEquals("Meeting", it.title); assertEquals(LocalTime.of(18, 45), it.time) }
        create("Lunch on the 15th at 1pm").let { assertEquals("Lunch", it.title); assertEquals(LocalDate.of(2026, 12, 15), it.date) }
        create("Lunch on the 2nd at 1pm").let { assertEquals(LocalDate.of(2027, 1, 2), it.date) }
        create("Meeting on the 2nd floor tomorrow at 10").let { assertEquals(tomorrow, it.date) }
        create("Συνάντηση στις 15 του μήνα στις 10").let {
            assertEquals(LocalDate.of(2026, 12, 15), it.date); assertEquals(Recurrence.NONE, it.recurrence)
        }
        create("Ενοίκιο κάθε 5 του μήνα").let { assertEquals(Recurrence.MONTHLY, it.recurrence) }
        create("Συνάντηση σε ένα τέταρτο").let { assertEquals("Συνάντηση", it.title); assertEquals(LocalTime.of(15, 15), it.time) }
        create("Call in an hour and a half").let { assertEquals(LocalTime.of(16, 30), it.time) }
    }

    @Test fun weekendRepeats() {
        listOf("Gym every weekend at 10am", "Γυμναστήριο κάθε Σαββατοκύριακο στις 10 το πρωί").forEach {
            val d = create(it)
            assertTrue("$it: ${d.title}", d.title == "Gym" || d.title == "Γυμναστήριο")
            assertEquals(it, Recurrence.WEEKLY, d.recurrence)
            assertEquals(it, setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), d.weekDays)
        }
    }

    @Test fun titlesDropIHave() {
        assertEquals("Dentist appointment", create("I have a dentist appointment tomorrow at 10").title)
        assertEquals("Meeting with Anna", create("I've got a meeting with Anna on Monday at 3pm").title)
        assertEquals("Ραντεβού με τον γιατρό", create("Έχω ραντεβού με τον γιατρό αύριο στις 10").title)
        assertEquals("Call the bank", create("I have to call the bank tomorrow").title)
    }

    @Test fun alarmsTimersWeatherCalls() {
        assertEquals(ClockRequest.Alarm(LocalTime.of(6, 45), null, true), route("Ξυπνητήρι για τις 6:45"))
        assertEquals(ClockRequest.Timer(90, null, true), route("Βάλε χρονόμετρο για ενάμιση λεπτό"))
        listOf("Θα κάνει κρύο αύριο;", "Ενημέρωσέ με για τον καιρό", "Does it rain tomorrow?").forEach { assertTrue(it, route(it) is WeatherAsk) }
        assertEquals("Μαρία", (route("Πάρε τηλ τη Μαρία") as CallRequest).name)
    }
}
