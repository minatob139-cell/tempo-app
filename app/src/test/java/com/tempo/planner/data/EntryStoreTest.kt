package com.tempo.planner.data

import com.tempo.planner.core.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class EntryStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private val a = Entry(id = "a", title = "Call Maria", date = LocalDate.of(2026, 12, 7), time = LocalTime.of(9, 0))
    private val b = Entry(id = "b", title = "Board meeting", date = LocalDate.of(2026, 12, 8), time = LocalTime.of(11, 0))

    private fun dir() = tmp.root
    private fun main() = File(dir(), "entries.json")

    @Test fun roundTrip() {
        EntryStore(main()).save(listOf(a, b))
        assertEquals(listOf("a", "b"), EntryStore(main()).load().map { it.id })
    }

    @Test fun damagedFileFallsBackToSpareAndIsKept() {
        val store = EntryStore(main())
        store.save(listOf(a))
        store.save(listOf(a, b)) // the spare now holds [a]
        main().writeText("[{\"id\":\"a\",\"tit") // cut off mid-write
        val loaded = EntryStore(main()).load()
        assertEquals(listOf("a"), loaded.map { it.id })
        assertTrue("damaged file kept for rescue", dir().listFiles()!!.any { it.name.startsWith("entries.unreadable-") })
        // the next save must not overwrite the good spare with the damaged file
        EntryStore(main()).save(loaded)
        assertEquals(listOf("a"), EntryStore(main()).load().map { it.id })
    }

    @Test fun emptyFileIsNotAnEmptySchedule() {
        val store = EntryStore(main())
        store.save(listOf(a, b))
        store.save(listOf(a, b))
        main().writeText("")
        assertEquals(listOf("a", "b"), EntryStore(main()).load().map { it.id })
    }

    @Test fun oneBadEntryKeepsTheRestAndACopy() {
        main().writeText("[" + EntryJson.toJson(a) + ",{\"id\":\"x\"}]")
        assertEquals(listOf("a"), EntryStore(main()).load().map { it.id })
        assertTrue(dir().listFiles()!!.any { it.name.startsWith("entries.partial-") })
    }

    @Test fun noFileIsEmpty() {
        assertEquals(emptyList<Entry>(), EntryStore(main()).load())
    }
    @Test fun fileSavedByV05LoadsAndSavesUnchanged() {
        // An entries.json as v0.5.0 wrote it: a repeating promise-free entry, a promise and a birthday.
        val v05 = """[{"v":2,"id":"g","title":"Gym","date":"2026-12-07","time":"07:00","reminders":[15,60],"recurrence":"WEEKLY","weekDays":["MONDAY","THURSDAY"],"skipped":["2026-12-14"],"category":"PERSONAL","completed":["2026-12-10"],"createdAt":5},""" +
            """{"v":2,"id":"p","title":"Numbers for Maria","date":"2026-12-10","reminders":[],"taskReminderTime":"09:00","recurrence":"NONE","weekDays":[],"skipped":[],"category":"WORK","completed":[],"createdAt":6,"promise":true,"promisedTo":"Maria"},""" +
            """{"v":2,"id":"b","title":"Maria's birthday","date":"2027-03-12","location":"Athens","notes":"Cake","reminders":[],"taskReminderTime":"09:00","recurrence":"YEARLY","weekDays":[],"monthlyWeek":null,"skipped":[],"category":"PERSONAL","completed":[],"createdAt":7,"advanceDays":3}]"""
        main().writeText(v05)
        val loaded = EntryStore(main()).load()
        assertEquals(listOf("g", "p", "b"), loaded.map { it.id })
        assertTrue(loaded.all { it.until == null })
        val before = org.json.JSONArray(v05)
        val after = EntryJson.listToJson(loaded)
        for (i in 0 until before.length()) {
            val o = before.getJSONObject(i).apply { remove("monthlyWeek") }
            o.keys().forEach { k -> assertEquals(k, o.get(k).toString(), after.getJSONObject(i).get(k).toString()) }
            assertEquals(o.keySet(), after.getJSONObject(i).keySet())
        }
    }
}
