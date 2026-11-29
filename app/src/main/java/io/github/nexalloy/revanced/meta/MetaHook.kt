package io.github.nexalloy.revanced.meta

import io.github.nexalloy.revanced.meta.ads.HideAds
import io.github.nexalloy.revanced.meta.download.DownloadMedia
import io.github.nexalloy.revanced.meta.filter.SimplifiedChineseFilter
import io.github.nexalloy.revanced.meta.filter.TraditionalChineseFilter

val MetaPatches = arrayOf(HideAds, DownloadMedia)

val ThreadsPatches = arrayOf(HideAds, SimplifiedChineseFilter, TraditionalChineseFilter)
