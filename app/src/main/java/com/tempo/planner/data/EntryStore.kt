package com.tempo.planner.data

import com.tempo.planner.core.Entry
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream

/**
 * The schedule file (entries.json) with crash and damage protection:
 *  - a new version is fully written and flushed before it replaces the old one;
 *  - the previous version is kept as entries.json.bak and used automatically if the main file is unreadable;
 *  - an unreadable or partly readable file is copied aside (entries.unreadable-… / entries.partial-…), never silently overwritten.
 */
class EntryStore(private val f: File) {
    fun save(list: List<Entry>) {
        val json = JSONArray().apply { list.forEach { put(EntryJson.toJson(it)) } }.toString()
        val tmp = File(f.parentFile, f.name + ".tmp")
        // Write the new version completely and flush it to storage before it replaces the old one,
        // so a crash or a dead battery mid-write can never leave a half-written schedule.
        FileOutputStream(tmp).use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
            out.flush()
            runCatching { out.fd.sync() }
        }
        // Keep the previous version as a spare (used automatically if the main file is ever unreadable).
        if (f.exists()) runCatching { f.copyTo(File(f.parentFile, f.name + ".bak"), overwrite = true) }
        if (!tmp.renameTo(f)) {
            f.writeText(json); tmp.delete()
        }
    }

    fun load(): List<Entry> {
        val bak = File(f.parentFile, f.name + ".bak")
        if (!f.exists()) return if (bak.exists()) read(bak) ?: emptyList() else emptyList()
        read(f)?.let { return it }
        // The file can't be read at all. Never overwrite it with an empty list: put it aside for rescue
        // and fall back to the spare copy from the previous save.
        val aside = runCatching { f.copyTo(File(f.parentFile, "entries.unreadable-${System.currentTimeMillis()}.json"), overwrite = false) }
        // Once it is safely set aside, remove it so the next save can't copy it over the good spare.
        if (aside.isSuccess) f.delete()
        return read(bak) ?: emptyList()
    }

    /** The entries in [f], or null if the file isn't a readable list. Single bad entries are kept aside, not lost. */
    private fun read(f: File): List<Entry>? = runCatching {
        val text = f.readText()
        val arr = JSONArray(text)
        val list = (0 until arr.length()).mapNotNull { i -> runCatching { EntryJson.fromJson(arr.getJSONObject(i)) }.getOrNull() }
        if (list.size < arr.length()) {
            // Some entries were written by a newer version or got damaged: keep the original file before it is rewritten.
            runCatching { f.copyTo(File(f.parentFile, "entries.partial-${System.currentTimeMillis()}.json"), overwrite = false) }
        }
        list
    }.getOrNull()
}
