/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5645
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.youtube.layout.shortsincognito

import app.morphe.extension.youtube.patches.EnableShortsIncognitoScrollingPatch
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.youtube.misc.contexthook.Endpoint
import io.github.nexalloy.morphe.youtube.misc.contexthook.addUserIncognitoHook
import io.github.nexalloy.morphe.youtube.misc.contexthook.clientContextHookPatch
import io.github.nexalloy.morphe.youtube.misc.settings.PreferenceScreen
import io.github.nexalloy.morphe.youtube.misc.settings.SettingsHook
import io.github.nexalloy.patch

val enableShortsIncognitoScrollingPatch = patch(
    name = "Enable Shorts scrolling in incognito",
    description = "Adds an option to scroll through Shorts while in incognito mode.",
) {
    dependsOn(
        SettingsHook,
        clientContextHookPatch,
    )

    PreferenceScreen.SHORTS.addPreferences(
        SwitchPreference("morphe_enable_shorts_incognito_scrolling", summary = true),
    )

    addUserIncognitoHook(
        Endpoint.REEL,
        EnableShortsIncognitoScrollingPatch::overrideIncognito,
    )

    // A soft refresh can replace the next Short while it is already shown.
    ReelSoftRefreshFingerprint.hookMethod {
        before {
            if (EnableShortsIncognitoScrollingPatch.disableSoftRefresh()) {
                it.result = null
            }
        }
    }
}
