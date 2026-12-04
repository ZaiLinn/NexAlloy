package io.github.nexalloy.revanced.facebook

import io.github.nexalloy.revanced.facebook.ad.HideFeedAds
import io.github.nexalloy.revanced.facebook.ad.HideMarketplaceAds
import io.github.nexalloy.revanced.facebook.ad.HideReelsAds
import io.github.nexalloy.revanced.facebook.ad.HideStoriesTray
import io.github.nexalloy.revanced.facebook.ad.HideStoryAds
import io.github.nexalloy.revanced.facebook.ad.HideVideoAds
import io.github.nexalloy.revanced.facebook.download.FacebookDownloadPhoto

val FacebookPatches = arrayOf(
    HideFeedAds, HideStoriesTray, HideReelsAds, HideVideoAds, HideStoryAds, HideMarketplaceAds,
    FacebookDownloadPhoto,
)
