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

    /** Goes up when the user clears the learned words, so a running keyboard forgets them too. */
    var cleared: Int
        get() = store.getInt("cleared", 0)
        set(value) = store.edit().putInt("cleared", value).apply()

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
