package id.portablekeyboard.app

import android.content.Context
import android.os.Build

/** [Context.getColor] needs Android 6. */
fun Context.getColorCompat(id: Int): Int =
    if (Build.VERSION.SDK_INT >= 23) getColor(id) else @Suppress("DEPRECATION") resources.getColor(id)
