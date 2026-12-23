package id.portablekeyboard.app

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import java.util.Locale

/**
 * The settings. They sit in device-protected storage, because the keyboard is also used for the
 * screen lock password before the phone was unlocked for the first time. Nothing private goes here.
 */
class Prefs(context: Context) {
    private val store: SharedPreferences =
        (if (Build.VERSION.SDK_INT >= 24) context.createDeviceProtectedStorageContext() else context)
            .getSharedPreferences("settings", Context.MODE_PRIVATE)

    var vibrate: Boolean
        get() = store.getBoolean("vibrate", true)
        set(value) = store.edit().putBoolean("vibrate", value).apply()

    var sound: Boolean
        get() = store.getBoolean("sound", false)
        set(value) = store.edit().putBoolean("sound", value).apply()

    var previews: Boolean
        get() = store.getBoolean("previews", true)
        set(value) = store.edit().putBoolean("previews", value).apply()

    var suggestions: Boolean
        get() = store.getBoolean("suggestions", true)
        set(value) = store.edit().putBoolean("suggestions", value).apply()

    var correction: Boolean
        get() = store.getBoolean("correction", true)
        set(value) = store.edit().putBoolean("correction", value).apply()

    var learning: Boolean
        get() = store.getBoolean("learning", true)
        set(value) = store.edit().putBoolean("learning", value).apply()

    /** One of Palette.THEMES. */
    var theme: String
        get() = store.getString("theme", "").orEmpty().ifEmpty { Palette.THEMES[0] }
        set(value) = store.edit().putString("theme", value).apply()

    /** The height of the keys in percent, for each way the phone is held. */
    fun height(landscape: Boolean) = store.getInt("height.$landscape", 100)

    fun setHeight(landscape: Boolean, percent: Int) = store.edit().putInt("height.$landscape", percent).apply()

    fun side(landscape: Boolean): Side = Side.values().getOrElse(store.getInt("side.$landscape", 0)) { Side.FULL }

    fun setSide(landscape: Boolean, side: Side) = store.edit().putInt("side.$landscape", side.ordinal).apply()

    /** Goes up when the user clears the learned words, so a running keyboard forgets them too. */
    var cleared: Int
        get() = store.getInt("cleared", 0)
        set(value) = store.edit().putInt("cleared", value).apply()

    // --- Plugins. Written at once (commit): the keyboard may be about to end. ---

    /** "package:version" while plugin code runs, otherwise "". */
    var calling: String
        get() = store.getString("plugin.calling", "").orEmpty()
        set(value) { store.edit().putString("plugin.calling", value).commit() }

    /** The version that crashed, or null. An update gets a new chance. */
    fun crashedVersion(plugin: String): Int? =
        if (store.contains("plugin.crashed.$plugin")) store.getInt("plugin.crashed.$plugin", 0) else null

    fun setCrashed(plugin: String, version: Int?) {
        val edit = store.edit()
        if (version == null) edit.remove("plugin.crashed.$plugin") else edit.putInt("plugin.crashed.$plugin", version)
        edit.commit()
    }

    /** When a plugin with a folder was first found missing, or 0. */
    fun missingSince(plugin: String) = store.getLong("plugin.missing.$plugin", 0)

    fun setMissingSince(plugin: String, time: Long) {
        if (missingSince(plugin) != time) store.edit().putLong("plugin.missing.$plugin", time).apply()
    }

    /** The language plugin in use, or "" for Indonesian and English. */
    var typing: String
        get() = store.getString("typing", "").orEmpty()
        set(value) = store.edit().putString("typing", value).apply()

    fun isOff(plugin: String) = store.getBoolean("plugin.off.$plugin", false)

    fun setOff(plugin: String, off: Boolean) = store.edit().putBoolean("plugin.off.$plugin", off).apply()

    /** "" follows the system; otherwise "en" or "in". */
    var language: String
        get() = store.getString("language", "").orEmpty()
        set(value) = store.edit().putString("language", value).apply()
}

/** This context in the language chosen in Settings. */
fun Context.localized(): Context {
    val language = Prefs(this).language
    if (language.isEmpty()) return this
    val configuration = Configuration(resources.configuration)
    configuration.setLocale(Locale(language))
    return createConfigurationContext(configuration)
}
