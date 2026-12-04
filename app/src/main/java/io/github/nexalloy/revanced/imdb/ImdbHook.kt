// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/imdb/
package io.github.nexalloy.revanced.imdb

import io.github.nexalloy.revanced.imdb.ads.ImdbHideAds
import io.github.nexalloy.revanced.imdb.braze.ImdbDisableBraze
import io.github.nexalloy.revanced.imdb.prompts.ImdbHideRatingPrompt
import io.github.nexalloy.revanced.imdb.tracking.ImdbBlockTracking

val ImdbPatches = arrayOf(
    ImdbHideAds,
    ImdbHideRatingPrompt,
    ImdbBlockTracking,
    ImdbDisableBraze,
)
