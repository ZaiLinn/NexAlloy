/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.youtube.interaction.playlist

import app.morphe.extension.youtube.patches.PlaylistPatch
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.youtube.insertLiteralOverride
import io.github.nexalloy.morphe.youtube.misc.playservice.VersionCheck
import io.github.nexalloy.morphe.youtube.misc.playservice.is_21_25_or_greater
import io.github.nexalloy.morphe.youtube.misc.settings.PreferenceScreen
import io.github.nexalloy.morphe.youtube.misc.settings.SettingsHook
import io.github.nexalloy.patch

val restoreOldPlaylistButtonPatch = patch(
    name = "Restore old playlist button",
    description = "Restores the old bar that opens the playlist below the player instead of the round button.",
) {
    dependsOn(
        SettingsHook,
        VersionCheck,
    )

    if (is_21_25_or_greater) {
        PreferenceScreen.PLAYER.addPreferences(
            SwitchPreference("morphe_restore_old_playlist_button", summary = true),
        )

        // If the playlist below the player is opened with a round button, instead of a bar.
        insertLiteralOverride(45798642L, PlaylistPatch::usePlaylistRoundButton)
    }
}
