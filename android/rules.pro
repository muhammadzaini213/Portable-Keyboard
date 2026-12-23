# R8 only removes unused code (mostly the Kotlin standard library). Names stay readable, so a
# stack trace in a bug report can be used as it is.
-dontobfuscate
-dontoptimize
-dontwarn **
-keep class id.portablekeyboard.app.** extends android.app.Activity
-keep class id.portablekeyboard.app.** extends android.app.Service
# Plugins are compiled against these.
-keep class id.portablekeyboard.plugin.** { *; }
