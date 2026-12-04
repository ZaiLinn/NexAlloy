// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/wikipedia/shared/Prefs.kt
package io.github.nexalloy.revanced.wikipedia.shared

import android.content.Context
import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod

/**
 * Runtime version of the build-time setPrefsTrueAtStart: it makes the app set the boolean
 * "already shown" preferences to true each time it starts, before anything reads them. R8
 * inlines Prefs and most of the checks that read these flags into their callers, so writing
 * the flag is steadier than hooking every check. The app keeps them in the default
 * SharedPreferences file ("<packageName>_preferences"), which org.wikipedia.settings.Prefs
 * reads.
 *
 * Both Hide feature prompts and Hide surveys register keys here; the WikipediaApp.onCreate
 * hook is installed once and writes every key registered so far, so enabling both patches
 * does not hook onCreate twice.
 */
private object StartupPrefs {
    val keys = LinkedHashSet<String>()
    var installed = false
}

internal fun PatchExecutor.setPrefsTrueAtStart(keys: List<String>) {
    synchronized(StartupPrefs) {
        StartupPrefs.keys.addAll(keys)
        if (StartupPrefs.installed) return
        StartupPrefs.installed = true
        runCatching {
            val onCreate = classLoader.loadClass("org.wikipedia.WikipediaApp")
                .getDeclaredMethod("onCreate")
            onCreate.hookMethod {
                before { param ->
                    val context = param.thisObject as Context
                    val prefs = context.getSharedPreferences(
                        context.packageName + "_preferences", Context.MODE_PRIVATE
                    )
                    val editor = prefs.edit()
                    for (key in StartupPrefs.keys) {
                        editor.putBoolean(key, true)
                    }
                    editor.apply()
                }
            }
        }.onFailure {
            StartupPrefs.installed = false
            XposedBridge.log(
                "NexAlloy Wikipedia: WikipediaApp.onCreate not found, cannot set startup preferences: $it"
            )
        }
    }
}
