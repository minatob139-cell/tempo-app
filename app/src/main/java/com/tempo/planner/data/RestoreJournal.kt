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
}
