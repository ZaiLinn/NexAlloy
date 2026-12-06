package io.github.nexalloy.morphe.music.misc.musiclinks

import io.github.nexalloy.patch

internal const val MUSIC_PACKAGE = "com.google.android.apps.youtube.music"

// The share and app-link entry points live in NexAlloy's manifest, in the module process.
val OpenMusicLinks = patch(
    name = "Open other music player links",
    description = "Open shared Spotify, Apple Music, and Deezer tracks, albums, and artists in YouTube Music.",
    use = false,
    prewarmDexKit = false,
) {}
