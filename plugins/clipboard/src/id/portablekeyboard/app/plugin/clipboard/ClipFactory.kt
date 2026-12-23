package id.portablekeyboard.app.plugin.clipboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import id.portablekeyboard.plugin.ClipboardListener
import id.portablekeyboard.plugin.Panel
import id.portablekeyboard.plugin.PanelFactory
import id.portablekeyboard.plugin.PanelHost
import java.io.File
import java.io.IOException

/** The entry named in the manifest. It holds the history while the keyboard runs. */
class ClipFactory : PanelFactory, ClipboardListener {
    private val handler = Handler(Looper.getMainLooper())
    private var file: File? = null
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
        if (file == null) {
            val file = File(host.storage(), "history.txt")
            history = History(try { if (file.exists()) file.readText() else "" } catch (e: IOException) { "" })
            this.file = file
        }
        if (history.expire(System.currentTimeMillis())) changed() else schedule()
    }

    /** Saves and shows the history after any change. */
    fun changed() {
        val file = file ?: return
        try {
            file.parentFile?.mkdirs()
            val next = File(file.path + ".new")
            next.writeText(history.text())
            next.renameTo(file)
        } catch (e: IOException) {
            // A full disk: what is deleted here must not stay there.
            file.delete()
        }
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
