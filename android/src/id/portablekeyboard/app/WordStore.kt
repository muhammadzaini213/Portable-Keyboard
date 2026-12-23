package id.portablekeyboard.app

import android.content.Context
import android.os.Build
import android.os.UserManager
import java.io.File
import java.io.IOException

/**
 * The file with the learned words: private to the app, outside every backup, and only readable
 * after the phone was unlocked once. Call it from a background thread.
 */
class WordStore(private val context: Context) {
    val learned = Learned()
    private var loaded = false

    private val file get() = File(context.noBackupFilesDir, "learned.txt")

    private val unlocked get() = unlocked(context)

    fun load() {
        if (loaded || !unlocked) return
        loaded = true
        try {
            if (file.exists()) learned.load(file.readText())
        } catch (e: IOException) {
            // Without the file the keyboard starts with no learned words.
        }
    }

    fun save() {
        if (!loaded || !unlocked) return
        try {
            val next = File(file.path + ".new")
            next.writeText(learned.text())
            next.renameTo(file)
        } catch (e: IOException) {
            // A full disk: the words stay in memory.
        }
    }

    fun clear() {
        learned.clear()
        if (unlocked) file.delete()
    }

    companion object {
        /** False after a restart, until the screen lock was opened for the first time. */
        fun unlocked(context: Context) = Build.VERSION.SDK_INT < 24 ||
            (context.getSystemService(Context.USER_SERVICE) as UserManager).isUserUnlocked
    }
}
