package id.portablekeyboard.app.plugin.emoji

import android.content.Context
import android.view.View
import id.portablekeyboard.plugin.Panel
import id.portablekeyboard.plugin.PanelFactory
import id.portablekeyboard.plugin.PanelHost

class CrashFactory : PanelFactory {
    override fun create(context: Context, host: PanelHost) = object : Panel {
        private val view = View(context).apply { setOnClickListener { throw IllegalStateException("on purpose") } }
        override fun view() = view
        override fun closed() {}
    }
}
