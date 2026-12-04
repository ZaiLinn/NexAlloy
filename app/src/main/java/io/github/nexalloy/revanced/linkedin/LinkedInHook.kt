package io.github.nexalloy.revanced.linkedin

import io.github.nexalloy.patch

val LinkedInHideFeedAds = patch(
    name = "Hide feed ads",
    description = "Hide sponsored posts in LinkedIn's native and server-driven feeds.",
    prewarmDexKit = false,
) {
    hideNativeFeedAds()
    dependsOn(HideServerDrivenFeedItems)
}

val LinkedInHideFeedRecommendations = patch(
    name = "Hide home recommendations",
    description = "Remove the Recommended for you section at the top of the LinkedIn home feed.",
    prewarmDexKit = false,
) {
    dependsOn(HideServerDrivenFeedItems)
}

val LinkedInPatches = arrayOf(LinkedInHideFeedAds, LinkedInHideFeedRecommendations, LinkedInOptimizeHomeScrolling)
