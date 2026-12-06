/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5516
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.statusbar

import app.morphe.extension.reddit.patches.ImmersiveModePatch
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch

val RedditImmersiveMode = patch(
    name = "Immersive mode",
    description = "Adds an option to hide the system status bar throughout Reddit.",
) {
    dependsOn(SettingsHook)
    // Hook isPatchIncluded() before triggering ImmersiveModePatch.<clinit>,
    // which caches ENABLED = isPatchIncluded() && Settings.IMMERSIVE_MODE.get().
    setExtensionIsPatchIncluded(ImmersiveModePatch::class.java)
    ImmersiveModePatch.initialize(appContext)
}
