/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5754
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package io.github.nexalloy.morphe.youtube.interaction.markwatched

import app.morphe.extension.youtube.patches.MarkAsWatchedPatch
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.youtube.layout.flyout.flyoutPatch
import io.github.nexalloy.morphe.youtube.misc.auth.authHookPatch
import io.github.nexalloy.morphe.youtube.misc.settings.PreferenceScreen
import io.github.nexalloy.morphe.youtube.misc.settings.SettingsHook
import io.github.nexalloy.patch

val markAsWatchedPatch = patch(
    name = "Mark as watched",
    description = "Adds an item to the menus of videos in the feeds that adds the video to your watch history " +
            "without playing it.",
) {
    dependsOn(
        SettingsHook,
        authHookPatch,
        flyoutPatch,
    )

    PreferenceScreen.FEED.addPreferences(
        SwitchPreference("morphe_mark_as_watched_flyout_button", summary = true)
    )

    setExtensionIsPatchIncluded(MarkAsWatchedPatch::class.java)
}
