package io.github.nexalloy.morphe.twitter

import io.github.nexalloy.morphe.twitter.downloads.XDownloadMedia
import io.github.nexalloy.morphe.twitter.live.XHideLiveVideoCarousel
import io.github.nexalloy.morphe.twitter.timeline.XFilterChineseSearchPosts
import io.github.nexalloy.morphe.twitter.timeline.XFilterChineseTimelinePosts
import io.github.nexalloy.morphe.twitter.timeline.XHideTimelineAds
import io.github.nexalloy.morphe.twitter.upsell.XHideUpgradeButton

internal const val X_PACKAGE = "com.twitter.android"

val XPatches = arrayOf(
    XHideTimelineAds,
    XFilterChineseTimelinePosts,
    XFilterChineseSearchPosts,
    XHideUpgradeButton,
    XHideLiveVideoCarousel,
    XDownloadMedia,
)
