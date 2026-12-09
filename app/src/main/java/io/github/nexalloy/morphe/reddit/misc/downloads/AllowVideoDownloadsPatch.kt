/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/6098
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.misc.downloads

import app.morphe.extension.reddit.patches.AllowVideoDownloadsPatch
import app.morphe.extension.reddit.patches.AllowVideoDownloadsPatch.EventClassNameReader
import io.github.nexalloy.morphe.reddit.misc.downloadlocation.RedditDownloadLocation
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import java.lang.reflect.Modifier

/**
 * Port of Morphe's `Downloads` video download hooks (#6098):
 * - Falls back to packaged MP4 URL when Reddit omits a video's download URL.
 * - Adds a Download menu item to the comment video viewer.
 *
 * Kept separate from [RedditDownloadLocation] to preserve existing user toggle preferences.
 */
val RedditAllowVideoDownloads = patch(
    name = "Allow video downloads",
    description = "Enables downloading videos that Reddit omits a download URL for, including videos in comments.",
) {
    dependsOn(SettingsHook, RedditDownloadLocation)

    // 1. Subreddit/post videos without a server downloadUrl: fall back to packagedMp4Url.
    val redditVideoClass = RedditVideoGetDownloadUrlFingerprint.declaredClass
    val getPackagedMp4Url = redditVideoClass.getMethod("getPackagedMp4Url")

    RedditVideoGetDownloadUrlFingerprint.hookMethod {
        after {
            if (it.hasThrowable()) return@after
            val video = it.thisObject ?: return@after
            val original = it.result as? String
            val packaged = getPackagedMp4Url.invoke(video) as? String
            it.result = AllowVideoDownloadsPatch.getDownloadUrl(original, packaged)
        }
    }

    // 2. Comment video viewer: add Download menu item and handle its click event.
    val videoPageClass = CommentVideoPageToStringFingerprint.declaredClass
    val videoUrlsField = ::commentVideoUrlsField.field.apply { isAccessible = true }
    val getLegacyUrl = classLoader.loadClass("com.reddit.domain.model.VideoUrls")
        .getMethod("getLegacyUrl")
    val openMenuPagesField = ::commentVideoOpenMenuPagesField.field.apply { isAccessible = true }

    CommentVideoOpenMenuFingerprint.hookMethod {
        before {
            val state = it.args.firstOrNull() ?: return@before
            val pages = openMenuPagesField.get(state) as? List<*>
            val page = pages?.firstOrNull()
            val legacyUrl = if (page != null && videoPageClass.isInstance(page)) {
                videoUrlsField.get(page)?.let { urls -> getLegacyUrl.invoke(urls) as? String }
            } else {
                null
            }
            AllowVideoDownloadsPatch.setMenuVideoUrl(legacyUrl)
        }
    }

    val menuItemCtor = CommentVideoMenuItemConstructorFingerprint.constructor.apply { isAccessible = true }
    val menuItemEventField = ::commentVideoMenuItemEventField.field.apply { isAccessible = true }
    val onVideoClickedCtor = CommentVideoClickedEventConstructorFingerprint.constructor.apply { isAccessible = true }
    val onVideoClickedClass = onVideoClickedCtor.declaringClass
    val clickedMediaIdField = ::commentVideoClickedMediaIdField.field.apply { isAccessible = true }
    val iconTypeClass = classLoader.loadClass("com.reddit.fullbleedplayer.composables.IconType")
    val downloadIcon = iconTypeClass.getDeclaredField("Download").apply { isAccessible = true }.get(null)
    val listBuilderBuild = ::commentVideoListBuilderBuildMethod.method

    CommentVideoMenuItemsFingerprint.hookMethod(
        scopedHook(listBuilderBuild) {
            before {
                if (innerDepth != 0) return@before
                val url = AllowVideoDownloadsPatch.consumeMenuVideoUrl() ?: return@before
                @Suppress("UNCHECKED_CAST")
                val list = it.thisObject as? MutableList<Any?> ?: return@before
                val event = onVideoClickedCtor.newInstance(
                    AllowVideoDownloadsPatch.DOWNLOAD_EVENT_PREFIX + url,
                )
                val downloadItem = menuItemCtor.newInstance(
                    downloadIcon,
                    AllowVideoDownloadsPatch.getDownloadActionLabel(),
                    false,
                    event,
                )
                val index = AllowVideoDownloadsPatch.getDownloadItemIndex(
                    list,
                    EventClassNameReader { item ->
                        item?.let(menuItemEventField::get)?.javaClass?.name
                    },
                )
                list.add(index, downloadItem)
            }
        },
    )

    val kotlinUnitClass = classLoader.loadClass("kotlin.Unit")
    val kotlinUnit = kotlinUnitClass.declaredFields
        .first { Modifier.isStatic(it.modifiers) && it.type == kotlinUnitClass }
        .apply { isAccessible = true }
        .get(null)

    CommentVideoHandleEventFingerprint.hookMethod {
        before {
            val event = it.args.firstOrNull() ?: return@before
            if (!onVideoClickedClass.isInstance(event)) return@before
            val mediaId = clickedMediaIdField.get(event) as? String
            if (AllowVideoDownloadsPatch.handleEvent(mediaId)) {
                it.result = kotlinUnit
            }
        }
    }

    setExtensionIsPatchIncluded(AllowVideoDownloadsPatch::class.java)
}
