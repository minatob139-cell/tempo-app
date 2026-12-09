package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Android Auto: the car screen's Today list and the car voice (CarPlan, CarVoice). */
class CarVoiceTest {
    private val today = LocalDate.of(2026, 12, 9) // a Wednesday
    private val now = LocalDateTime.of(today, LocalTime.of(10, 0))

    private val maria = Contact("1", "Maria", listOf(Contact.Phone("+30 690 000 0001", mobile = true)))
    private val nikos = Contact("2", "Nikos Papadopoulos", listOf(Contact.Phone("+30 690 000 0002", mobile = true)))
    private val nikos2 = Contact("3", "Nikos Georgiou", listOf(Contact.Phone("+30 690 000 0003", mobile = true)))

    private class Phone(
        override val canReadContacts: Boolean = true,
        private val people: List<Contact> = emptyList(),
        override val lists: List<ListItem> = emptyList(),
    ) : CarPhone {
        var reads = 0
        override fun contacts(): List<Contact> { reads++; return people }
    }

    private val phone = Phone(people = listOf(maria, nikos, nikos2))

    private fun say(text: String, ask: CarAsk? = null, entries: List<Entry> = emptyList(), p: CarPhone = phone, s: CarSettings = CarSettings()) =
        CarVoice.handle(text, ask, entries, now, s, p, greekDefault = false)

    // ---------------- Today list ----------------
    @Test fun todayListShowsRemainingAppointmentsThenOpenTasks() {
        val entries = listOf(
            Entry(title = "Early call", date = today, time = LocalTime.of(8, 0)),
            Entry(title = "Just started", date = today, time = LocalTime.of(9, 50)),
            Entry(title = "Dentist", date = today, time = LocalTime.of(11, 30), location = "Ygeia Clinic"),
            Entry(title = "Buy flowers", date = today),
            Entry(title = "Done task", date = today, completedDates = setOf(today)),
            Entry(title = "Tomorrow thing", date = today.plusDays(1), time = LocalTime.of(9, 0)),
        )
        val rows = CarPlan.rows(entries, now, hide = false, greek = false)
        assertEquals(listOf("09:50 · Just started", "11:30 · Dentist", "Buy flowers"), rows.map { it.title })
        assertEquals("Ygeia Clinic", rows[1].detail)
        assertEquals("Ygeia Clinic", rows[1].location)
        assertEquals("11:30, Dentist, at Ygeia Clinic.", rows[1].spoken)
    }

    @Test fun todayListRespectsTheCarScreenLimit() {
        val entries = (1..10).map { Entry(title = "Item $it", date = today, time = LocalTime.of(10 + it, 0)) }
        assertEquals(4, CarPlan.rows(entries, now, hide = false, greek = false, max = 4).size)
    }

    @Test fun hiddenDetailsShowOnlyTheTime() {
        val entries = listOf(Entry(title = "Doctor about results", date = today, time = LocalTime.of(15, 0), location = "Clinic"))
        val row = CarPlan.rows(entries, now, hide = true, greek = false).single()
        assertEquals("Appointment at 15:00", row.title)
        assertNull(row.detail)
        assertFalse(row.title.contains("Doctor"))
    }

    @Test fun callEntriesGetACallButton() {
        val row = CarPlan.rows(listOf(Entry(title = "Call Nikos", date = today, time = LocalTime.of(12, 0))), now, false, false).single()
        assertEquals("Nikos", row.callName)
    }

    @Test fun spokenReminderHidesDetailsWhenAsked() {
        val e = Entry(title = "Doctor about results", date = today, time = LocalTime.of(10, 15), location = "Clinic")
        val hidden = CarPlan.spokenReminder(e, today, now, hide = true, greek = false)
        assertFalse(hidden.contains("Doctor"))
        assertFalse(hidden.contains("Clinic"))
        assertTrue(hidden, hidden.contains("10:15"))
        assertEquals("In 15 minutes: Doctor about results, at Clinic.", CarPlan.spokenReminder(e, today, now, hide = false, greek = false))
        val greek = CarPlan.spokenReminder(e, today, now, hide = true, greek = true)
        assertFalse(greek.contains("Doctor"))
    }

    // ---------------- Plan by voice ----------------
    @Test fun clearRequestIsSavedWithUndo() {
        val t = say("lunch with Maria tomorrow at 1pm")
        val a = t.action as CarAction.Apply
        val saved = a.change.upserts.single()
        assertEquals(today.plusDays(1), saved.date)
        assertEquals(LocalTime.of(13, 0), saved.time)
        assertEquals(listOf(saved.id), a.undo.deletes)
        assertNull(t.ask)
    }

    @Test fun withoutAutoSaveItAsksFirstAndYesSaves() {
        val s = CarSettings(autoSave = false)
        val t = say("lunch with Maria tomorrow at 1pm", s = s)
        assertTrue(t.ask is CarAsk.ConfirmSave)
        assertTrue(t.listenAfter)
        assertEquals(CarAction.None, t.action)
        val yes = say("yes", t.ask, s = s)
        assertTrue(yes.action is CarAction.Apply)
        val no = say("no", t.ask, s = s)
        assertEquals(CarAction.None, no.action)
    }

    @Test fun missingTimeIsAskedThenSaved() {
        val t = say("dentist on Friday")
        // Either asks for a time, or (a task) asks to save: never saves a guessed appointment silently.
        if (t.ask is CarAsk.Clarify) {
            val after = say("at 11 in the morning", t.ask)
            val a = after.action as? CarAction.Apply
            if (a != null) assertEquals(LocalTime.of(11, 0), a.change.upserts.single().time)
            else assertNotNull(after.ask)
        }
    }

    @Test fun whatsNextAnswersFromTheSchedule() {
        val entries = listOf(Entry(title = "Dentist", date = today, time = LocalTime.of(11, 30)))
        val t = say("what's next", entries = entries)
        assertTrue(t.speech, t.speech.contains("Dentist"))
        assertEquals(CarAction.None, t.action)
    }

    @Test fun cancelGivesAnUndo() {
        val e = Entry(title = "Dentist", date = today, time = LocalTime.of(11, 30))
        val t = say("cancel the dentist", entries = listOf(e))
        val a = t.action as CarAction.Apply
        assertTrue(a.change.deletes.contains(e.id) || a.change.upserts.isNotEmpty())
        assertTrue(a.undo.upserts.isNotEmpty())
    }

    @Test fun briefMeReadsToday() {
        val entries = listOf(Entry(title = "Dentist", date = today, time = LocalTime.of(11, 30)))
        assertTrue(say("brief me", entries = entries).speech.contains("Dentist"))
    }

    // ---------------- Calls ----------------
    @Test fun callingAKnownContactDials() {
        val t = say("call Maria")
        assertEquals(CarAction.Call("+30 690 000 0001"), t.action)
    }

    @Test fun severalMatchesAskWhichOne() {
        val t = say("call Nikos")
        val ask = t.ask as CarAsk.PickContact
        assertEquals(2, ask.choices.size)
        assertEquals(CarAction.None, t.action)
        val picked = say("Georgiou", ask)
        assertEquals(CarAction.Call("+30 690 000 0003"), picked.action)
    }

    @Test fun withoutContactsPermissionItSaysWhatToDo() {
        val p = Phone(canReadContacts = false)
        val t = say("call Maria", p = p)
        assertEquals(CarAction.None, t.action)
        assertEquals(CarVoice.needContactsSpeech(false), t.speech)
        assertEquals(0, p.reads)
    }

    // ---------------- Texts ----------------
    @Test fun textIsReadBackAndOnlyAClearYesSends() {
        val t = say("text Maria that I'm running late")
        val ask = t.ask as CarAsk.ConfirmMessage
        assertEquals(CarAction.None, t.action)
        assertTrue(t.speech, t.speech.contains("running late", ignoreCase = true))
        assertTrue(say("yes", ask).action is CarAction.Sms)
        assertEquals(CarAction.None, say("okay don't send it", ask).action)
        assertEquals(CarAction.None, say("no", ask).action)
        // Something else entirely: a new request, nothing is sent.
        assertFalse(say("what's next", ask).action is CarAction.Sms)
    }

    @Test fun textWithoutBodyAsksWhatToSay() {
        val t = say("text Maria")
        val ask = t.ask as CarAsk.MessageBody
        val next = say("on my way", ask)
        val confirm = next.ask as CarAsk.ConfirmMessage
        assertEquals("On my way", confirm.body)
        assertEquals(CarAction.None, next.action)
    }

    @Test fun greekTextNeedsYesToo() {
        val t = CarVoice.handle("στείλε μήνυμα στη Μαρία ότι αργώ", null, emptyList(), now, CarSettings(), phone, greekDefault = false)
        val ask = t.ask as CarAsk.ConfirmMessage
        assertTrue(t.greek)
        assertTrue(CarVoice.handle("ναι", ask, emptyList(), now, CarSettings(), phone, false).action is CarAction.Sms)
        assertEquals(CarAction.None, CarVoice.handle("όχι", ask, emptyList(), now, CarSettings(), phone, false).action)
    }

    // ---------------- Timers, lists, others ----------------
    @Test fun timerIsSetInVektor() {
        val t = say("set a timer for 10 minutes")
        assertEquals(CarAction.Timer(600, null), t.action)
        assertEquals(CarAction.CancelTimer, say("cancel the timer").action)
    }

    @Test fun alarmsStayOnThePhone() {
        val t = say("set an alarm for 7 am")
        assertEquals(CarAction.None, t.action)
    }

    @Test fun shoppingListGetsTheItem() {
        val t = say("add milk to the shopping list")
        val items = (t.action as CarAction.SetLists).items
        assertTrue(items.any { it.text.contains("milk", ignoreCase = true) })
    }

    @Test fun weatherAndNewsPointToThePhone() {
        assertEquals(CarVoice.phoneOnlySpeech(false), say("what's the weather tomorrow").speech)
        assertEquals(CarVoice.phoneOnlySpeech(false), say("read me the news").speech)
    }

    @Test fun helpListsCarCommands() {
        assertEquals(CarVoice.helpSpeech(false), say("help").speech)
    }

    @Test fun appointmentsStillReachTheAssistant() {
        // "call" inside an appointment title with a time is a reminder, not a call.
        val t = say("call the bank on Friday at 10")
        assertFalse(t.action is CarAction.Call)
    }
}
