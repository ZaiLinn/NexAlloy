/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5082
 * https://github.com/MorpheApp/morphe-patches/pull/5858
 * https://github.com/MorpheApp/morphe-patches/pull/6001
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 *
 * Runtime port of "Animated artwork"
 * (morphe-patches/patches/src/main/kotlin/app/morphe/patches/music/layout/animatedartwork/AnimatedArtworkPatch.kt).
 *
 * The upstream patch injects the thumbnail capture right after the constructor of the player
 * controls overlay stores the artwork view; the runtime port reads the same field after the
 * constructor ran and hands the view to the extension.
 */

package io.github.nexalloy.morphe.music.layout.animatedartwork

import android.widget.ImageView
import app.morphe.extension.music.patches.animatedartwork.AnimatedArtworkAboutPreference
import app.morphe.extension.music.patches.animatedartwork.AnimatedArtworkPatch
import app.morphe.extension.music.settings.preference.SpotifyTokenPreference
import app.morphe.extension.shared.settings.preference.SeekBarPreference
import io.github.nexalloy.morphe.music.misc.mediasession.addSetMetadataHook
import io.github.nexalloy.morphe.music.misc.mediasession.addSetPlaybackStateHook
import io.github.nexalloy.morphe.music.misc.mediasession.mediaSessionHookPatch
import io.github.nexalloy.morphe.music.misc.settings.PreferenceScreen
import io.github.nexalloy.morphe.shared.misc.settings.preference.ListPreference
import io.github.nexalloy.morphe.shared.misc.settings.preference.NonInteractivePreference
import io.github.nexalloy.morphe.shared.misc.settings.preference.PreferenceScreenPreference
import io.github.nexalloy.morphe.shared.misc.settings.preference.PreferenceScreenPreference.Sorting
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.shared.misc.settings.preference.screenInfoPreferenceCategory
import io.github.nexalloy.patch

val animatedArtworkPatch = patch(
    name = "Animated artwork",
    description = "Adds options to show the animated artwork of Spotify (Canvas), " +
        "Apple Music and Yandex Music (video shots) in the player.",
) {
    dependsOn(mediaSessionHookPatch)

    PreferenceScreen.PLAYER.addPreferences(
        PreferenceScreenPreference(
            key = "morphe_music_animated_artwork_screen",
            sorting = Sorting.UNSORTED,
            preferences = setOf(
                SwitchPreference("morphe_music_apple_music_artwork", summary = true),
                SwitchPreference("morphe_music_spotify_canvas", summary = true),
                NonInteractivePreference(
                    key = "morphe_music_animated_artwork_spotify_token",
                    tag = SpotifyTokenPreference::class.java,
                    selectable = true,
                    dependency = "morphe_music_spotify_canvas",
                ),
                SwitchPreference("morphe_music_yandex_music_video_shot", summary = true),
                NonInteractivePreference(
                    key = "morphe_music_artwork_background_brightness",
                    summaryKey = null,
                    tag = SeekBarPreference::class.java,
                    selectable = true,
                ),
                ListPreference("morphe_music_animated_artwork_priority"),
                screenInfoPreferenceCategory(
                    key = "morphe_music_animated_artwork_about_category",
                    preferences = setOf(
                        NonInteractivePreference(
                            key = "morphe_music_animated_artwork_about",
                            titleKey = null,
                            tag = AnimatedArtworkAboutPreference::class.java,
                        )
                    ),
                ),
            ),
        )
    )

    val thumbnailField = ::playerThumbnailField.field.apply { isAccessible = true }
    PlayerThumbnailFingerprint.hookMethod {
        after {
            if (it.hasThrowable()) return@after
            val thumbnail = thumbnailField.get(it.thisObject) as? ImageView ?: return@after
            AnimatedArtworkPatch.setPlayerThumbnail(thumbnail)
        }
    }

    addSetMetadataHook(AnimatedArtworkPatch::onSetMetadata)
    addSetPlaybackStateHook(AnimatedArtworkPatch::onSetPlaybackState)
}
