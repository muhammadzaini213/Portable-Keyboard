package id.portablekeyboard.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import id.portablekeyboard.plugin.Api
import java.io.File

/** Why a plugin is used or not. */
enum class PluginStatus {
    ON, OFF, CRASHED, OLD_PLUGIN, OLD_KEYBOARD, OTHER_KEY;

    companion object {
        fun of(sameKey: Boolean, api: Int, kind: String, crashed: Boolean, off: Boolean) = when {
            // First: nothing else a stranger's package says about itself counts.
            !sameKey -> OTHER_KEY
            api < Api.OLDEST -> OLD_PLUGIN
            api > Api.VERSION || kind !in KINDS -> OLD_KEYBOARD
            crashed -> CRASHED
            off -> OFF
            else -> ON
        }

        private val KINDS = listOf(Api.KIND_PANEL, Api.KIND_LANGUAGE, Api.KIND_SWIPE)
    }
}

class InstalledPlugin(
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val apk: String,
    /** One of Api.KIND_…, or something newer. */
    val kind: String,
    /** What the package says about itself, or "" for a stranger. */
    val label: String,
    val description: String,
    /** The class to start with, or "" when the plugin is not to be used. */
    val entry: String,
    val status: PluginStatus,
)

/** Finds and checks plugins (spec/PLUGINS.md). No plugin code runs here. */
class Plugins(private val context: Context) {
    private val prefs = Prefs(context)

    fun scan(): List<InstalledPlugin> =
        context.packageManager.queryIntentServices(Intent(Api.ACTION), 0)
            .mapNotNull { it.serviceInfo?.packageName }
            .filter { it.startsWith(Api.PACKAGE_PREFIX) }
            .distinct()
            .mapNotNull { find(it) }
            .sortedBy { it.packageName }

    /** The plugin as it is installed at this moment, or null. */
    fun find(packageName: String): InstalledPlugin? {
        if (!packageName.startsWith(Api.PACKAGE_PREFIX)) return null
        val manager = context.packageManager
        return try {
            val info = manager.getPackageInfo(packageName, 0)
            val meta = manager.queryIntentServices(
                Intent(Api.ACTION).setPackage(packageName), PackageManager.GET_META_DATA,
            ).firstOrNull()?.serviceInfo?.metaData ?: return null
            @Suppress("DEPRECATION") val code = info.versionCode
            val kind = meta.getString(Api.META_KIND).orEmpty()
            val status = PluginStatus.of(
                sameKey = manager.checkSignatures(context.packageName, packageName) == PackageManager.SIGNATURE_MATCH,
                api = meta.getInt(Api.META_API, 0),
                kind = kind,
                crashed = prefs.crashedVersion(packageName) == code,
                off = prefs.isOff(packageName),
            )
            val app = info.applicationInfo ?: return null
            val trusted = status != PluginStatus.OTHER_KEY
            InstalledPlugin(
                packageName, info.versionName.orEmpty(), code, app.sourceDir ?: return null, kind,
                if (trusted) app.loadLabel(manager).toString() else "",
                if (trusted) app.loadDescription(manager)?.toString().orEmpty() else "",
                if (status == PluginStatus.ON) meta.getString(Api.META_ENTRY).orEmpty() else "",
                status,
            )
        } catch (e: PackageManager.NameNotFoundException) {
            null // removed this very moment
        }
    }

    companion object {
        const val EMOJI = Api.PACKAGE_PREFIX + "emoji"
        const val CLIPBOARD = Api.PACKAGE_PREFIX + "clipboard"
        const val SWIPE = Api.PACKAGE_PREFIX + "swipe"
        const val LANGUAGE = Api.PACKAGE_PREFIX + "lang."
        const val SPANISH = LANGUAGE + "es"

        private fun folder(context: Context) = File(context.noBackupFilesDir, "plugins")

        /** The keyboard's private folder for one plugin. */
        fun storage(context: Context, packageName: String) =
            File(folder(context), packageName.removePrefix(Api.PACKAGE_PREFIX)).apply { mkdirs() }

        /**
         * Deletes what removed plugins left behind. Only for a phone that was unlocked. A package
         * can be missing for a moment while it is updated, so it has to stay away for a while.
         */
        fun tidy(context: Context, now: Long = System.currentTimeMillis()) {
            val prefs = Prefs(context)
            for (left in folder(context).listFiles().orEmpty()) {
                Kept.expire(File(left, Api.HOUR_FOLDER), now)
                val name = Api.PACKAGE_PREFIX + left.name
                try {
                    context.packageManager.getPackageInfo(name, 0)
                    prefs.setMissingSince(name, 0)
                } catch (e: PackageManager.NameNotFoundException) {
                    val since = prefs.missingSince(name)
                    if (since == 0L || since > now) {
                        prefs.setMissingSince(name, now)
                    } else if (now - since > GONE_MS) {
                        left.deleteRecursively()
                        prefs.setMissingSince(name, 0)
                    }
                }
            }
        }

        private const val GONE_MS = 5 * 60_000L
    }
}
