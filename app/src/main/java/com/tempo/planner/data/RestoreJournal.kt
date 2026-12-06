package com.tempo.planner.data

import java.io.File
import java.io.FileOutputStream

/**
 * A restore that can't be left half done. Before anything changes, the opened backup is written to a
 * private journal file on the phone. The schedule and the settings are then replaced; only then is the
 * journal removed. If the phone dies or the app is killed in between, the next start finds the journal
 * and finishes the same restore.
 */
class RestoreJournal(dir: File) {
    private val f = File(dir, "restore.pending.json")

    val isPending: Boolean get() = f.exists()

    /** Written completely and flushed before it becomes visible under its real name. */
    fun write(contents: BackupContents) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(BackupFile.build(contents).toByteArray(Charsets.UTF_8))
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
    }

    /** The restore still to finish, or null (a damaged journal is dropped: nothing was changed from it yet, or it is redone). */
    fun read(): BackupContents? = if (!f.exists()) null else runCatching { BackupFile.parse(f.readText()) }.getOrNull()

    fun clear() { f.delete(); File(f.parentFile, f.name + ".tmp").delete() }

    /**
     * Journals [contents], then runs [apply]. The journal is removed only when [apply] reports that
     * everything (schedule and settings) was saved; on failure it stays, so the next start retries.
     */
    fun runWith(contents: BackupContents, apply: (BackupContents) -> Boolean): Boolean {
        write(contents)
        val ok = runCatching { apply(contents) }.getOrDefault(false)
        if (ok) clear()
        return ok
    }

    /**
     * Finishes a pending restore. Returns null when nothing was pending, true when it was finished,
     * false when saving failed again (the journal is kept for the next try). A damaged journal is dropped.
     */
    fun resumeWith(apply: (BackupContents) -> Boolean): Boolean? {
        if (!isPending) return null
        val b = read() ?: run { clear(); return null }
        val ok = runCatching { apply(b) }.getOrDefault(false)
        if (ok) clear()
        return ok
    }
}
