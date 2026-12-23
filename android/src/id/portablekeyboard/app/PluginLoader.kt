package id.portablekeyboard.app

import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.HandlerThread
import dalvik.system.PathClassLoader
import id.portablekeyboard.plugin.Api
import id.portablekeyboard.plugin.ClipboardListener
import id.portablekeyboard.plugin.Panel
import id.portablekeyboard.plugin.PanelFactory
import id.portablekeyboard.plugin.PanelHost
import id.portablekeyboard.plugin.SwipeReader
import java.util.Locale

/** Runs plugin code inside the keyboard, and switches a plugin off when it fails. */
class PluginLoader(private val context: Context) {
    private val prefs = Prefs(context)
    private val plugins = Plugins(context)

    private class Loaded(val plugin: InstalledPlugin, val entry: Any, val context: Context)
    private val loaded = HashMap<String, Loaded>()

    /**
     * Opens the panel of [packageName] and hands it to [show]. False when the plugin may not be
     * used or failed; the keyboard itself goes on either way.
     */
    fun open(packageName: String, host: PanelHost, show: (Panel) -> Unit): Boolean {
        // Checked again right before its code runs: the package may have been replaced since.
        val plugin = plugins.find(packageName)?.takeIf { it.status == PluginStatus.ON } ?: return false
        return run(plugin) {
            val ready = ready(plugin)
            show((ready.entry as PanelFactory).create(ready.context, host))
        }
    }

    /** Tells [packageName] what was copied. False as in [open]. */
    fun copied(packageName: String, host: PanelHost, text: String, time: Long): Boolean {
        val plugin = plugins.find(packageName)?.takeIf { it.status == PluginStatus.ON } ?: return false
        return run(plugin) {
            val ready = ready(plugin)
            (ready.entry as ClipboardListener).copied(ready.context, host, text, time)
        }
    }

    /** The Swipe plugin, once it was checked for the field that is open. */
    private var swipe: Loaded? = null

    /** Another field opened: check the plugin again before its code runs. */
    fun recheck() { swipe = null }

    /** Lets [packageName] read a swipe. False as in [open]. */
    fun swipe(packageName: String, call: (SwipeReader) -> Unit): Boolean {
        val plugin = swipe?.plugin ?: plugins.find(packageName)?.takeIf { it.status == PluginStatus.ON } ?: return false
        return run(plugin, often = true) {
            call((swipe ?: ready(plugin).also { swipe = it }).entry as SwipeReader)
        }.also { if (!it) swipe = null }
    }

    private fun ready(plugin: InstalledPlugin): Loaded =
        loaded[plugin.packageName]?.takeIf { it.plugin.apk == plugin.apk && it.plugin.versionCode == plugin.versionCode }
            ?: load(plugin).also { loaded[plugin.packageName] = it }

    fun close(packageName: String, panel: Panel) {
        val plugin = loaded[packageName]?.plugin ?: return
        run(plugin) { panel.closed() }
    }

    /** Writes the marker of a call that takes too long. */
    private val watch = lazy { Handler(HandlerThread("plugins").apply { start() }.looper) }

    fun close() {
        if (watch.isInitialized()) watch.value.looper.quitSafely()
    }

    /**
     * Calls plugin code. The marker survives if Android has to kill the keyboard meanwhile.
     * [often]: writing takes longer than the call itself, so only a call that hangs is marked.
     */
    private fun run(plugin: InstalledPlugin, often: Boolean = false, call: () -> Unit): Boolean {
        val marker = Marker("${plugin.packageName}:${plugin.versionCode}")
        if (often) watch.value.postDelayed(marker, HANGS_MS) else marker.run()
        return try {
            call()
            true
        } catch (e: Throwable) { // also a missing class or a full memory
            prefs.setCrashed(plugin.packageName, plugin.versionCode)
            loaded.remove(plugin.packageName)
            false
        } finally {
            if (often) watch.value.removeCallbacks(marker)
            marker.remove()
        }
    }

    private inner class Marker(private val name: String) : Runnable {
        private var written = false
        private var over = false

        @Synchronized override fun run() {
            if (over) return
            prefs.calling = name
            written = true
        }

        @Synchronized fun remove() {
            over = true
            if (written) prefs.calling = ""
        }
    }

    private fun load(plugin: InstalledPlugin): Loaded {
        val loader = PathClassLoader(plugin.apk, OnlyApi(context.classLoader))
        val entry = loader.loadClass(plugin.entry).getDeclaredConstructor().newInstance()
        PluginGuard.loaded[plugin.packageName] = plugin.versionCode
        var resources = context.createPackageContext(plugin.packageName, 0)
        if (prefs.language.isNotEmpty()) {
            val configuration = Configuration(context.resources.configuration)
            configuration.setLocale(Locale(prefs.language))
            resources = resources.createConfigurationContext(configuration)
        }
        return Loaded(plugin, entry, resources)
    }

    private companion object {
        const val HANGS_MS = 1000L
    }

    /**
     * Shows a plugin Android's classes and the shared [Api], nothing else of the keyboard. The
     * keyboard's copy of Kotlin's library in particular is cut down to what the keyboard uses.
     */
    private class OnlyApi(private val app: ClassLoader) : ClassLoader(Context::class.java.classLoader) {
        override fun findClass(name: String): Class<*> {
            if (name.startsWith("id.portablekeyboard.plugin.")) return app.loadClass(name)
            throw ClassNotFoundException(name)
        }
    }
}

/**
 * The last resort: a plugin's panel is touched and drawn by Android, where nothing catches its
 * errors. They end the keyboard, but the plugin is off when Android starts it again.
 */
object PluginGuard {
    /** Package to version code of every plugin whose code is in this process. */
    val loaded = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** The package whose panel is on the screen. */
    @Volatile var open: String? = null

    private var watching = false

    fun watch(context: Context) {
        val prefs = Prefs(context)
        // The keyboard was killed in the middle of a call, for example because it hung.
        val calling = prefs.calling
        if (calling.isNotEmpty()) {
            prefs.setCrashed(calling.substringBefore(':'), calling.substringAfter(':').toIntOrNull() ?: 0)
            prefs.calling = ""
        }
        if (watching) return
        watching = true
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                blame(error, loaded.keys, open)?.let { prefs.setCrashed(it, loaded[it] ?: 0) }
            } catch (e: Throwable) {
                // The first error is the one that matters.
            }
            next?.uncaughtException(thread, error)
        }
    }

    /** The plugin that caused [error], or null when it was the keyboard's own fault. */
    fun blame(error: Throwable, loaded: Collection<String>, open: String?): String? {
        val frames = generateSequence(error) { it.cause }.take(10).flatMap { it.stackTrace.asSequence() }
            .map { it.className }.toList()
        loaded.firstOrNull { plugin -> frames.any { it.startsWith("$plugin.") } }?.let { return it }
        // Only Android's code in the trace, for example while it draws the panel's views.
        return open.takeIf { frames.none { it.startsWith("id.portablekeyboard.app.") } }
    }
}
