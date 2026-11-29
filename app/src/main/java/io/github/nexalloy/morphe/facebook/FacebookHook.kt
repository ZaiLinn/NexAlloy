package io.github.nexalloy.morphe.facebook

import io.github.nexalloy.morphe.facebook.ad.HideFeedAds
import io.github.nexalloy.morphe.facebook.ad.HideMarketplaceAds
import io.github.nexalloy.morphe.facebook.ad.HideReelsAds
import io.github.nexalloy.morphe.facebook.ad.HideStoryAds
import io.github.nexalloy.morphe.facebook.ad.HideVideoAds

val FacebookPatches = arrayOf(HideFeedAds, HideReelsAds, HideVideoAds, HideStoryAds, HideMarketplaceAds)
