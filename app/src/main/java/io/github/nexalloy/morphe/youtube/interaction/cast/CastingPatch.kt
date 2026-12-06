/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5441
 * https://github.com/MorpheApp/morphe-patches/pull/5484
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.youtube.interaction.cast

import app.morphe.extension.youtube.patches.CastingPatch
import io.github.nexalloy.morphe.shared.misc.settings.preference.PreferenceScreenPreference
import io.github.nexalloy.morphe.shared.misc.settings.preference.PreferenceScreenPreference.Sorting
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.youtube.insertLiteralOverride
import io.github.nexalloy.morphe.youtube.misc.playservice.VersionCheck
import io.github.nexalloy.morphe.youtube.misc.playservice.is_21_28_or_greater
import io.github.nexalloy.morphe.youtube.misc.playservice.is_21_30_or_greater
import io.github.nexalloy.morphe.youtube.misc.settings.PreferenceScreen
import io.github.nexalloy.morphe.youtube.misc.settings.SettingsHook
import io.github.nexalloy.patch

/**
 * Port of Morphe's `Casting` / `Restore old Cast behavior` patch (#5441, #5510, #5484).
 *
 * Note: The "Restore old Cast behavior" feature flag overrides work directly in Xposed.
 * The "Cast without ads" local server foreground service (`CastAdFreeService`) requires
 * declaring a `<service android:foregroundServiceType="mediaPlayback">` and
 * `ACCESS_LOCAL_NETWORK` permission in YouTube's `AndroidManifest.xml`, which cannot be
 * statically injected in an Xposed/LSPosed module, so only the feature flag overrides are
 * hooked here while the upstream extension classes remain synced.
 */
val castingPatch = patch(
    name = "Casting",
    description = "Adds options to keep the Cast session connected when selecting a different video " +
            "or closing the player."
) {
    dependsOn(
        SettingsHook,
        VersionCheck,
    )

    PreferenceScreen.PLAYER.addPreferences(
        PreferenceScreenPreference(
            key = "morphe_cast_screen",
            sorting = Sorting.UNSORTED,
            preferences = setOf(
                SwitchPreference("morphe_restore_old_cast_behavior", summary = true),
            )
        )
    )

    // When a different video is selected while casting, this flag disconnects the Cast session
    // and plays the video on the phone, unless the video is from the TV queue.
    insertLiteralOverride(45693138L, CastingPatch::disconnectCastOnVideoSelect)

    if (is_21_30_or_greater) {
        // When swiping down the player while casting, this flag dismisses it instead of minimizing.
        insertLiteralOverride(45783248L, CastingPatch::dismissPlayerOnSwipeWhileCasting)
    }

    if (is_21_28_or_greater) {
        // When the player is closed or minimized while casting, this flag disconnects the Cast session.
        insertLiteralOverride(45798912L, CastingPatch::disconnectCastOnPlayerClose)
    }
}
