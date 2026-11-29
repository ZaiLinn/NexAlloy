package io.github.nexalloy.revanced.scpreader

import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

/**
 * Reader for SCP Wiki is unobfuscated and ships its own "ads removed" premium state
 * (PrefsController.removedAds) that the ad-removal in-app purchase sets: it hides the
 * bottom AdMob banner, suppresses the 10/25/50-launch ad-removal prompts and removes
 * the drawer upsell item. Forcing that flag after the app loads its preferences runs
 * the app's own premium code paths instead of patching the GMA SDK, so nothing about
 * ad loading changes shape across SDK updates.
 */
val HideAds = patch(
    name = "Hide ads",
    description = "Set the app's own ads-removed state: bottom banner hidden, ad-removal prompts and drawer upsell gone.",
) {
    val prefs = runCatching {
        classLoader.loadClass("ca.vsong.scpreader.utils.PrefsController")
    }.getOrElse {
        Logger.printInfo { "SCP Reader: PrefsController not found, skipping" }
        return@patch
    }
    val removedAds = prefs.getDeclaredField("removedAds").apply { isAccessible = true }
    val loadPrefs = prefs.methods.single { it.name == "loadPrefs" }
    loadPrefs.hookMethod {
        after { removedAds.setBoolean(null, true) }
    }
}
