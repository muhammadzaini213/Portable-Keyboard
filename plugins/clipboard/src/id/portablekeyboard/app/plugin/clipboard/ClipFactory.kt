package id.portablekeyboard.app.plugin.clipboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import id.portablekeyboard.plugin.Api
import id.portablekeyboard.plugin.ClipboardListener
import id.portablekeyboard.plugin.Panel
import id.portablekeyboard.plugin.PanelFactory
import id.portablekeyboard.plugin.PanelHost
import java.io.File
import java.io.IOException

/** Pinned texts in one file, and the others where the keyboard deletes them even when this plugin is off. */
private class Files(folder: File) {
    private val lasting = File(folder, "pinned.txt")
    private val hourly = File(File(folder, Api.HOUR_FOLDER), "clips.txt")

    /** Everything in one, up to version 1.0.0. */
    private val old = File(folder, "history.txt")

    fun read() = listOf(old, lasting, hourly).joinToString("\n") {
        try { if (it.exists()) it.readText() else "" } catch (e: IOException) { "" }
    }

    fun write(history: History) {
        write(lasting, history.lasting())
        write(hourly, history.hourly())
        old.delete()
        File(old.path + ".new").delete()
    }

    private fun write(file: File, text: String) {
        val next = File(file.path + ".new")
        try {
            if (text.isEmpty()) {
                file.delete()
                return
            }
            file.parentFile?.mkdirs()
            next.writeText(text)
            if (!next.renameTo(file)) file.delete()
        } catch (e: IOException) {
            // A full disk: what was deleted in the panel must not stay there.
            file.delete()
        } finally {
            next.delete()
        }
    }
}

/** The entry named in the manifest. It holds the history while the keyboard runs. */
class ClipFactory : PanelFactory, ClipboardListener {
    private val handler = Handler(Looper.getMainLooper())
    private var files: Files? = null
    var history = History()
        private set

    /** The open panel, to show a change at once. */
    private var panel: ClipPanel? = null

    private val expire = Runnable {
        if (history.expire(System.currentTimeMillis())) changed() else schedule()
    }

    override fun create(context: Context, host: PanelHost): Panel {
        load(host)
        return ClipPanel(context, host, this).also { panel = it }
    }

    override fun copied(context: Context, host: PanelHost, text: String, time: Long) {
        load(host)
        if (history.copied(text, time, System.currentTimeMillis())) changed()
    }

    fun closed(old: ClipPanel) {
        if (panel === old) panel = null
    }

    private fun load(host: PanelHost) {
        if (files == null) files = Files(host.storage()).also { history = History(it.read()) }
        if (history.expire(System.currentTimeMillis())) changed() else schedule()
    }

    /** Saves and shows the history after any change. */
    fun changed() {
        files?.write(history)
        schedule()
        panel?.show()
    }

    /** Deletes a text when its hour is over, not only when somebody looks. */
    private fun schedule() {
        handler.removeCallbacks(expire)
        val next = history.nextExpiry() ?: return
        handler.postDelayed(expire, Math.max(1000, next - System.currentTimeMillis()))
    }
}
