package id.portablekeyboard.app

import java.io.File
import java.io.IOException

/** What is written to the phone. Without Android classes, so it can be checked on a computer. */
object Kept {
    /** Writes [text] in one step, so a full disk never leaves half a file, or a second one. */
    fun write(file: File, text: String): Boolean {
        val next = draft(file)
        return try {
            next.writeText(text)
            next.renameTo(file)
        } catch (e: IOException) {
            false
        } finally {
            next.delete()
        }
    }

    fun delete(file: File) {
        file.delete()
        draft(file).delete()
    }

    private fun draft(file: File) = File(file.path + ".new")

    /**
     * Deletes the files of a plugin that were only to be kept for an hour. The plugin does this
     * itself while it runs, but it may be switched off, or not loaded yet after a restart.
     */
    fun expire(hour: File, now: Long) {
        for (file in hour.listFiles().orEmpty()) {
            val age = now - file.lastModified()
            if (age >= HOUR_MS || age < -HOUR_MS) file.delete() // or the clock was changed
        }
    }

    private const val HOUR_MS = 60 * 60_000L
}
