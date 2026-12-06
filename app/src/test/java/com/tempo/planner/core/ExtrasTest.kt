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

/** Weather, lists and notes, timers and alarms, place reminders and contact birthdays. */
class ExtrasTest {
    /** Saturday 5 December 2026, 08:00. */
    private val now = LocalDateTime.of(2026, 12, 5, 8, 0)
    private val today = now.toLocalDate()

    // ------------------------------------------------------------ weather
    @Test fun weatherQuestions() {
        mapOf(
            "What's the weather tomorrow?" to today.plusDays(1),
            "what's the weather like" to today,
            "Weather" to today,
            "weather on Monday" to LocalDate.of(2026, 12, 7),
            "What's the forecast for the weekend?" to today,
            "Will it rain tomorrow?" to today.plusDays(1),
            "Do I need an umbrella?" to today,
            "how cold will it be tomorrow" to today.plusDays(1),
            "Τι καιρό θα κάνει αύριο;" to today.plusDays(1),
            "Καιρός" to today,
            "Πες μου τον καιρό για τη Δευτέρα" to LocalDate.of(2026, 12, 7),
            "Θα βρέξει μεθαύριο;" to today.plusDays(2),
            "Πώς θα είναι ο καιρός σήμερα;" to today,
        ).forEach { (q, d) ->
            val a = WeatherSpeech.parse(q, now)
            assertNotNull(q, a)
            assertEquals(q, d, a!!.date)
        }
        assertTrue(WeatherSpeech.parse("Will it rain tomorrow?", now)!!.aboutRain)
        assertTrue(WeatherSpeech.parse("Θα βρέξει;", now)!!.greek)
    }

    @Test fun notWeather() {
        listOf(
            "Remind me to check the weather tomorrow at 8", "Weather station call with Nikos tomorrow at 3pm",
            "Forecast review on Friday at 10", "Τι κάνει η Μαρία;", "Πρόγνωση πωλήσεων την Παρασκευή στις 10",
            "Call Maria", "Dentist tomorrow at 10am",
        ).forEach { assertNull(it, WeatherSpeech.parse(it, now)) }
    }

    private val json = """
        {"latitude":38.0,"longitude":23.7,"timezone":"Europe/Athens",
         "daily":{"time":["2026-12-05","2026-12-06"],"weather_code":[61,1],
                  "temperature_2m_max":[15.4,17.0],"temperature_2m_min":[8.6,9.2],
                  "precipitation_probability_max":[80,5]},
         "hourly":{"time":["2026-12-05T08:00","2026-12-05T17:00","2026-12-05T18:00","2026-12-05T19:00","2026-12-06T12:00"],
                   "precipitation_probability":[10,40,70,90,null]}}
    """.trimIndent()

    @Test fun parsesOpenMeteo() {
        val f = WeatherParser.parse(json, now)
        assertEquals(2, f.days.size)
        val d = f.on(today)!!
        assertEquals(61, d.code)
        assertEquals(listOf(18, 19), d.wetHours)
        assertEquals(80, d.rainChance)
        assertEquals("Weather: light rain, 9 to 15 degrees. Rain likely from about 18:00, so take an umbrella.", WeatherSpeech.briefingLine(f, now, false))
        assertTrue(WeatherSpeech.briefingLine(f, now, true)!!.contains("ομπρέλα"))
        assertEquals("Light rain · 9–15° · umbrella from 18:00", WeatherSpeech.short(d, false))
        val tomorrow = WeatherSpeech.answer(WeatherAsk(today.plusDays(1), false, false, true), f, now)
        assertEquals("Tomorrow: mostly sunny, 9 to 17 degrees.", tomorrow)
        val rain = WeatherSpeech.answer(WeatherAsk(today, true, false, false), f, now)
        assertTrue(rain, rain.startsWith("Yes, rain is likely from about 18:00"))
        val dry = WeatherSpeech.answer(WeatherAsk(today.plusDays(1), true, false, true), f, now)
        assertTrue(dry, dry.startsWith("No rain expected"))
        assertTrue(WeatherSpeech.answer(WeatherAsk(today.plusDays(9), false, false, true), f, now).contains("7 days"))
        assertTrue(WeatherSpeech.answer(WeatherAsk(today, false, false, false), null, now).contains("couldn't"))
    }

    @Test fun weatherOnlyGoesToOpenMeteoWithRoughPosition() {
        val url = WeatherSource.url(37.98381, 23.72754)
        assertTrue(url, url.startsWith("https://api.open-meteo.com/v1/forecast?latitude=38.0&longitude=23.7&"))
        assertTrue(WeatherSource.isAllowed(url))
        assertFalse(WeatherSource.isAllowed("http://api.open-meteo.com/v1/forecast"))
        assertFalse(WeatherSource.isAllowed("https://api.open-meteo.com.evil.example/v1"))
        assertFalse(WeatherSource.isAllowed("https://user@api.open-meteo.com/v1"))
    }

    // ------------------------------------------------------------ lists and notes
    @Test fun listCommands() {
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Milk"), false), Lists.parse("add milk to the shopping list"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Milk", "Eggs", "Bread"), false), Lists.parse("Put milk, eggs and bread on my grocery list"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Milk"), false), Lists.parse("add milk to shopping"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Milk"), false), Lists.parse("add milk to the list"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Coffee"), false), Lists.parse("We need coffee"))
        assertEquals(ListCommand.Add("packing", listOf("Passport"), false), Lists.parse("add passport to my packing list"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Γάλα"), true), Lists.parse("Βάλε γάλα στη λίστα για ψώνια"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Ψωμί", "Τυρί"), true), Lists.parse("Πρόσθεσε ψωμί και τυρί στη λίστα με τα ψώνια"))
        assertEquals(ListCommand.Add(Lists.SHOPPING, listOf("Ντομάτες"), true), Lists.parse("Βάλε ντομάτες στα ψώνια"))
        assertEquals(ListCommand.Read(Lists.SHOPPING, false), Lists.parse("What's on my shopping list?"))
        assertEquals(ListCommand.Read(Lists.SHOPPING, false), Lists.parse("what do I need to buy"))
        assertEquals(ListCommand.Read("packing", false), Lists.parse("read me the packing list"))
        assertEquals(ListCommand.Read(Lists.SHOPPING, true), Lists.parse("Τι έχει η λίστα για ψώνια;"))
        assertEquals(ListCommand.Remove(Lists.SHOPPING, listOf("Milk"), false), Lists.parse("cross milk off the shopping list"))
        assertEquals(ListCommand.Remove(Lists.SHOPPING, listOf("Milk"), false, soft = true), Lists.parse("I bought milk"))
        assertEquals(ListCommand.Clear(Lists.SHOPPING, false), Lists.parse("clear the shopping list"))
        assertEquals(ListCommand.Clear(Lists.SHOPPING, true), Lists.parse("Άδειασε τη λίστα για ψώνια"))
        assertEquals(ListCommand.Note("Nikos' new number is 6944 123456", false), Lists.parse("Note: Nikos' new number is 6944 123456"))
        assertEquals(ListCommand.Note("Parking on level 3", false), Lists.parse("take a note parking on level 3"))
        assertEquals(ListCommand.Note("Ο κωδικός είναι 4321", true), Lists.parse("Σημείωση: ο κωδικός είναι 4321"))
        assertEquals(ListCommand.Read(Lists.NOTES, false), Lists.parse("read my notes"))
        assertEquals(ListCommand.Read(Lists.NOTES, true), Lists.parse("Διάβασέ μου τις σημειώσεις"))
    }

    @Test fun notListCommands() {
        listOf(
            "Add a meeting with Maria tomorrow at 3pm", "Put the bins out on Tuesday", "Add Nikos to the call on Friday at 10",
            "We need to talk to the bank tomorrow", "Buy flowers for Maria on Friday", "Remove the dentist tomorrow",
            "Dentist tomorrow at 10am", "Call Maria", "Cancel the gym",
        ).forEach { assertNull(it, Lists.parse(it)) }
    }

    @Test fun listActions() {
        var items = emptyList<ListItem>()
        val add = Lists.apply(ListCommand.Add(Lists.SHOPPING, listOf("Milk", "Eggs"), false), items, 1)
        items = add.items
        assertEquals("Added milk and eggs to the shopping list.", add.speech)
        assertEquals(emptyList<ListItem>(), add.undo)
        val again = Lists.apply(ListCommand.Add(Lists.SHOPPING, listOf("milk"), false), items, 2)
        assertEquals(2, again.items.size)
        assertNull(again.undo)
        val read = Lists.apply(ListCommand.Read(Lists.SHOPPING, false), items)
        assertEquals("Shopping: 2 items. milk and eggs.", read.speech)
        val gr = Lists.apply(ListCommand.Add(Lists.SHOPPING, listOf("Γάλα"), true), emptyList(), 1)
        assertEquals("Πρόσθεσα γάλα στη λίστα για ψώνια.", gr.speech)
        val rm = Lists.apply(ListCommand.Remove(Lists.SHOPPING, listOf("Egg"), false), items)
        assertEquals(1, rm.items.size)
        assertEquals("Removed eggs.", rm.speech)
        val soft = Lists.apply(ListCommand.Remove(Lists.SHOPPING, listOf("A present"), false, soft = true), items)
        assertNull(soft.undo)
        val note = Lists.apply(ListCommand.Note("Parking level 3", false), items, 5)
        assertEquals(3, note.items.size)
        val notes = Lists.apply(ListCommand.Read(Lists.NOTES, false), note.items)
        assertEquals("You have 1 note. Parking level 3.", notes.speech)
        val clear = Lists.apply(ListCommand.Clear(Lists.SHOPPING, false), note.items)
        assertEquals(1, clear.items.size)
        assertEquals("Your shopping list is empty.", Lists.apply(ListCommand.Read(Lists.SHOPPING, false), clear.items).speech)
        assertEquals(note.items, Lists.fromJson(Lists.toJson(note.items)))
        assertEquals(emptyList<ListItem>(), Lists.fromJson("not json"))
    }

    // ------------------------------------------------------------ timers and alarms
    @Test fun timers() {
        mapOf(
            "timer 10 minutes" to 600, "Set a timer for 5 minutes" to 300, "set a 10 minute timer" to 600,
            "timer for an hour and a half" to 5400, "timer half an hour" to 1800, "start a timer for 1 hour 30 minutes" to 5400,
            "timer 90 seconds" to 90, "Set a timer for ten minutes" to 600, "timer for 2 hours" to 7200,
            "Χρονόμετρο 10 λεπτά" to 600, "Βάλε χρονόμετρο για μισή ώρα" to 1800, "χρονόμετρο μιάμιση ώρα" to 5400,
            "βάλε χρονόμετρο 1 ώρα και 15 λεπτά" to 4500,
        ).forEach { (q, s) ->
            val r = Clock.parse(q, now)
            assertTrue("$q → $r", r is ClockRequest.Timer && r.seconds == s)
        }
        assertEquals("Pasta", (Clock.parse("timer 10 minutes for the pasta", now) as ClockRequest.Timer).label)
        assertEquals("Timer set for 1 hour and 30 minutes.", Clock.timerSpeech(ClockRequest.Timer(5400, null, false)))
        assertEquals("Χρονόμετρο για 10 λεπτά.", Clock.timerSpeech(ClockRequest.Timer(600, null, true)))
    }

    @Test fun alarms() {
        mapOf(
            "wake me at 7" to LocalTime.of(7, 0), "Wake me up at 6:30" to LocalTime.of(6, 30), "set an alarm for 6.45" to LocalTime.of(6, 45),
            "set an alarm for 7 tomorrow" to LocalTime.of(7, 0), "alarm at 5 pm" to LocalTime.of(17, 0), "wake me up at half past 6" to LocalTime.of(6, 30),
            "set alarm for 19:00" to LocalTime.of(19, 0), "wake me at seven" to LocalTime.of(7, 0), "wake me at quarter to 7" to LocalTime.of(6, 45),
            "Ξύπνα με στις 7" to LocalTime.of(7, 0), "Βάλε ξυπνητήρι για αύριο στις 6:30" to LocalTime.of(6, 30),
            "ξύπνησέ με στις 7 και μισή" to LocalTime.of(7, 30), "ξυπνητήρι στις 5 το απόγευμα" to LocalTime.of(17, 0),
        ).forEach { (q, t) ->
            val r = Clock.parse(q, now)
            assertTrue("$q → $r", r is ClockRequest.Alarm && r.time == t)
        }
        assertTrue(Clock.parse("set an alarm", now) is ClockRequest.AlarmNoTime)
    }

    @Test fun notClock() {
        listOf("Alarm company visit tomorrow at 9", "Alarm system check on Friday at 10am", "Remind me in 10 minutes to call Maria", "Coffee with Eleni in half an hour", "Dentist tomorrow at 10am", "Call Maria")
            .forEach { assertNull(it, Clock.parse(it, now)) }
    }

    // ------------------------------------------------------------ place reminders
    @Test fun placeReminders() {
        fun check(q: String, text: String, p: Place, t: PlaceTrigger) {
            val r = Places.parse(q)
            assertNotNull(q, r)
            assertEquals(q, text, r!!.text)
            assertEquals(q, p, r.place)
            assertEquals(q, t, r.trigger)
        }
        check("Remind me to call mum when I get home", "Call mum", Place.HOME, PlaceTrigger.ARRIVE)
        check("remind me to buy bread when I leave work", "Buy bread", Place.WORK, PlaceTrigger.LEAVE)
        check("When I get to the office remind me to print the contract", "Print the contract", Place.WORK, PlaceTrigger.ARRIVE)
        check("When I leave home, remind me to take the keys", "Take the keys", Place.HOME, PlaceTrigger.LEAVE)
        check("Θύμισέ μου να πάρω τη μαμά όταν φτάσω σπίτι", "Πάρω τη μαμά", Place.HOME, PlaceTrigger.ARRIVE)
        check("Όταν φύγω από τη δουλειά θύμισέ μου να πάρω ψωμί", "Πάρω ψωμί", Place.WORK, PlaceTrigger.LEAVE)
        check("θύμισέ μου να στείλω το email όταν φτάσω στο γραφείο", "Στείλω το email", Place.WORK, PlaceTrigger.ARRIVE)
        listOf("Remind me to call mum tomorrow at 5", "Call mum when you can", "Dinner at home on Saturday at 9")
            .forEach { assertNull(it, Places.parse(it)) }
        val list = listOf(PlaceReminder(text = "A", place = Place.HOME, trigger = PlaceTrigger.ARRIVE), PlaceReminder(text = "B", place = Place.WORK, trigger = PlaceTrigger.LEAVE))
        assertEquals(list, Places.fromJson(Places.toJson(list)))
        assertEquals(setOf(Place.HOME to PlaceTrigger.ARRIVE, Place.WORK to PlaceTrigger.LEAVE), Places.needed(list))
        assertEquals(Place.WORK to PlaceTrigger.LEAVE, Places.fromFenceId(Places.fenceId(Place.WORK, PlaceTrigger.LEAVE)))
        val (fire, keep) = Places.fire(list, Place.HOME, PlaceTrigger.ARRIVE)
        assertEquals(listOf("A"), fire.map { it.text })
        assertEquals(listOf("B"), keep.map { it.text })
        assertEquals(PlacePoint(38.0, 23.7, 150f), PlacePoint.decode(PlacePoint(38.0, 23.7).encode()))
        assertTrue(Places.savedSpeech(list[0], false, placeSet = false).contains("Settings"))
    }

    // ------------------------------------------------------------ contact birthdays
    @Test fun birthdayDates() {
        assertEquals(java.time.MonthDay.of(3, 12) to 1985, ContactBirthdays.parseDate("1985-03-12"))
        assertEquals(java.time.MonthDay.of(3, 12) to null, ContactBirthdays.parseDate("--03-12"))
        assertEquals(java.time.MonthDay.of(3, 12) to 1985, ContactBirthdays.parseDate("19850312"))
        assertEquals(java.time.MonthDay.of(3, 12) to 1985, ContactBirthdays.parseDate("12/03/1985"))
        assertEquals(java.time.MonthDay.of(2, 29) to null, ContactBirthdays.parseDate("--02-29"))
        assertNull(ContactBirthdays.parseDate("soon"))
    }

    @Test fun birthdaySync() {
        val own = Entry(id = "mine", title = "Nikos birthday", date = LocalDate.of(2020, 6, 1), recurrence = Recurrence.YEARLY)
        val found = listOf(
            ContactBirthday("1", "Maria Papadopoulou", "1985-03-12"),
            ContactBirthday("2", "Νίκος", "--06-01"), // already there as your own entry
        )
        val c = ContactBirthdays.sync(found, listOf(own), today, greek = false)
        assertEquals(1, c.upserts.size)
        val e = c.upserts.single()
        assertEquals("contact-bday-1", e.id)
        assertEquals("Maria Papadopoulou's birthday", e.title)
        assertEquals(Recurrence.YEARLY, e.recurrence)
        assertEquals(LocalDate.of(2027, 3, 12), e.nextOccurrence(today))
        assertEquals(3, e.advanceDays)
        assertTrue(PersonalDates.isPersonalDate(e))
        // Second run: nothing to do. Changed date: updated, keeping done days. Gone from contacts: removed.
        val entries = listOf(own, e.copy(completedDates = setOf(LocalDate.of(2026, 3, 12))))
        assertTrue(ContactBirthdays.sync(found, entries, today, false).let { it.upserts.isEmpty() && it.deletes.isEmpty() })
        val moved = ContactBirthdays.sync(listOf(ContactBirthday("1", "Maria Papadopoulou", "1985-03-13")), entries, today, false)
        assertEquals(13, moved.upserts.single().date.dayOfMonth)
        assertEquals(1, moved.upserts.single().completedDates.size)
        assertEquals(listOf("contact-bday-1"), ContactBirthdays.sync(emptyList(), entries, today, false).deletes)
        assertEquals(listOf("contact-bday-1"), ContactBirthdays.sync(found, entries, today, false, enabled = false).deletes)
        assertEquals("Γενέθλια: Μαρία", ContactBirthdays.sync(listOf(ContactBirthday("3", "Μαρία", "--04-01")), emptyList(), today, true).upserts.single().title)
        // 29 February: on a leap year, so it shows on the 28th in other years.
        val leap = ContactBirthdays.sync(listOf(ContactBirthday("4", "Leo", "--02-29")), emptyList(), today, false).upserts.single()
        assertEquals(29, leap.date.dayOfMonth)
        assertEquals(LocalDate.of(2027, 2, 28), leap.nextOccurrence(today))
    }

    // ------------------------------------------------------------ routing order
    @Test fun appointmentsStillReachTheAssistant() {
        val all = listOf(
            "Dentist tomorrow at 10am", "Lunch with Nikos at home on Saturday at 2pm", "Remind me to call mum in 20 minutes",
            "Meeting with the sales team about the forecast on Friday at 11", "Pick up the shopping on Friday",
        )
        all.forEach { t ->
            assertNull(t, WeatherSpeech.parse(t, now))
            assertNull(t, Clock.parse(t, now))
            assertNull(t, Places.parse(t))
            assertNull(t, Lists.parse(t))
        }
    }
}
