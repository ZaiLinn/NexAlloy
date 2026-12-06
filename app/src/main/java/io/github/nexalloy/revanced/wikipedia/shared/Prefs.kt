// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/wikipedia/shared/Prefs.kt
package io.github.nexalloy.revanced.wikipedia.shared

import android.content.Context
import io.github.nexalloy.PatchExecutor

/** Patches already run before WikipediaApp.onCreate, so write the flags during patch setup. */
internal fun PatchExecutor.setPrefsTrueAtStart(keys: List<String>) {
    val prefs = appContext.getSharedPreferences("${appContext.packageName}_preferences", Context.MODE_PRIVATE)
    val editor = prefs.edit()
    for (key in keys) {
        editor.putBoolean(key, true)
    }
    editor.apply()
}
