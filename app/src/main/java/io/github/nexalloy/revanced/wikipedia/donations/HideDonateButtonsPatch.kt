// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/wikipedia/donations/HideDonateButtonsPatch.kt
package io.github.nexalloy.revanced.wikipedia.donations

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

private const val DONATE_ROW_ID = "main_drawer_donate_container"

/** Hides every view with [id] anywhere below [view] in the tree. */
private fun hideViewById(view: View, id: Int) {
    if (view.id == id) {
        view.visibility = View.GONE
    }
    if (view is ViewGroup) {
        for (index in 0 until view.childCount) {
            hideViewById(view.getChildAt(index), id)
        }
    }
}

/**
 * The source patch sets android:visibility="gone" on the Donate row of res/layout/
 * view_main_drawer.xml. A runtime hook cannot edit resources, so the same row is hidden
 * from MainActivity's view tree after onCreate: the drawer layout is inflated with the
 * activity layout and the app never changes the row's visibility, it only sets a click
 * listener on it, so the view is present right after onCreate.
 */
val HideDonateButtons = patch(
    name = "Hide Donate buttons",
    description = "Hides the Donate entry in the More menu. Off by default: it is only there for when " +
        "you want to donate, and Hide donation requests already stops the prompts.",
    use = false,
) {
    runCatching {
        classLoader.loadClass("org.wikipedia.main.MainActivity")
            .getDeclaredMethod("onCreate", Bundle::class.java)
    }.onSuccess { onCreate ->
        onCreate.hookMethod {
            after { param ->
                val activity = param.thisObject as Activity
                val id = activity.resources.getIdentifier(DONATE_ROW_ID, "id", activity.packageName)
                if (id == 0) {
                    Logger.printInfo { "NexAlloy Wikipedia: $DONATE_ROW_ID not found, nothing to hide" }
                    return@after
                }
                hideViewById(activity.window.decorView, id)
            }
        }
    }.onFailure {
        Logger.printInfo { "NexAlloy Wikipedia: MainActivity not found, skipping Hide Donate buttons: $it" }
    }
}
