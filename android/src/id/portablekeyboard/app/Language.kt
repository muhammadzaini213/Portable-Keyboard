package id.portablekeyboard.app

import android.content.Context
import java.io.IOException

/** A language plugin in use. Only its two files are read; it has no code. */
class Language(val packageName: String, val alphabet: Alphabet, private val context: Context) {

    fun words(): ByteArray = context.assets.open("words.dict").use { it.readBytes() }

    companion object {
        /** Null when the plugin holds no usable layout. */
        fun read(context: Context, plugin: InstalledPlugin): Language? = try {
            val holder = context.createPackageContext(plugin.packageName, 0)
            holder.assets.open("layout.txt").bufferedReader().useLines { Alphabet.read(it.toList()) }
                ?.let { Language(plugin.packageName, it, holder) }
        } catch (e: IOException) {
            null
        } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
            null // removed this very moment
        }
    }
}
