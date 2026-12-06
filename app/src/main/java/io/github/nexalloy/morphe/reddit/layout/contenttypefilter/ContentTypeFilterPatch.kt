/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5615
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.contenttypefilter

import app.morphe.extension.reddit.patches.ContentTypeFilterPatch
import app.morphe.extension.reddit.patches.ContentTypeFilterPatch.ContentType
import app.morphe.extension.reddit.settings.Settings
import io.github.nexalloy.SwitchableHookGroup
import io.github.nexalloy.addHook
import io.github.nexalloy.morphe.reddit.layout.feed.FeedElementProcessorFingerprint
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch
import io.github.nexalloy.watchHookSettings
import java.util.IdentityHashMap

private object VideoMarker : ContentTypeFilterPatch.VideoElement
private object ImageMarker : ContentTypeFilterPatch.ImageElement
private object LinkMarker : ContentTypeFilterPatch.LinkElement
private object ClassicPostMarker : ContentTypeFilterPatch.ClassicPostElement

internal val contentTypeFilterPatch = patch(
    name = "Content-type filter",
    description = "Adds an option to show only video, image, text or link posts in the Home and Popular feeds.",
) {
    dependsOn(SettingsHook)

    val processor = FeedElementProcessorFingerprint.method
    val postElementClass = PostElementConstructorFingerprint.declaredClass
    val childrenField = ::postElementChildrenField.field.apply { isAccessible = true }
    val crosspostElementClass = CrosspostElementConstructorFingerprint.declaredClass
    val postField = ::crosspostElementPostField.field.apply { isAccessible = true }

    val videoClasses = listOf(
        VideoElementToStringFingerprint.declaredClass,
        YouTubeElementToStringFingerprint.declaredClass,
    )
    val imageClasses = listOf(
        PostSelfImageElementToStringFingerprint.declaredClass,
        GalleryElementToStringFingerprint.declaredClass,
        GalleryWithLinkFooterElementToStringFingerprint.declaredClass,
    )
    val linkClasses = listOf(
        PostMediaWebsiteElementToStringFingerprint.declaredClass,
        TitleWithLinkedPreviewElementToStringFingerprint.declaredClass,
        TitleWithThumbnailElementToStringFingerprint.declaredClass,
    )
    val classicPostClass = ClassicPostElementToStringFingerprint.declaredClass

    fun adaptElement(element: Any?): Any? {
        if (element == null) return null
        return when {
            crosspostElementClass.isInstance(element) -> object : ContentTypeFilterPatch.CrosspostElement {
                override fun patch_getPost(): Any? = adaptElement(postField.get(element))
            }
            postElementClass.isInstance(element) -> object : ContentTypeFilterPatch.PostElement {
                override fun patch_getChildren(): List<*>? {
                    val children = childrenField.get(element) as? List<*> ?: return null
                    return children.map(::adaptElement)
                }
            }
            classicPostClass.isInstance(element) -> ClassicPostMarker
            videoClasses.any { it.isInstance(element) } -> VideoMarker
            imageClasses.any { it.isInstance(element) } -> ImageMarker
            linkClasses.any { it.isInstance(element) } -> LinkMarker
            else -> element
        }
    }

    val hooks = SwitchableHookGroup {
        addHook(processor) {
            before {
                if (Settings.CONTENT_TYPE_FILTER.get() == ContentType.ALL) return@before
                val elements = it.args[1] as? List<*> ?: return@before
                val originals = IdentityHashMap<Any, Any>()
                val adapted = elements.map { element ->
                    if (element != null &&
                        (postElementClass.isInstance(element) || crosspostElementClass.isInstance(element))
                    ) {
                        adaptElement(element)!!.also { wrapper -> originals[wrapper] = element }
                    } else {
                        element
                    }
                }
                val filtered = ContentTypeFilterPatch.filterFeedElements(it.args[0], adapted)
                if (filtered !== adapted) {
                    it.args[1] = filtered.map { item -> originals[item] ?: item }
                }
            }
        }
    }

    setExtensionIsPatchIncluded(ContentTypeFilterPatch::class.java)
    watchHookSettings("Reddit Content-type filter", Settings.CONTENT_TYPE_FILTER) {
        hooks.setEnabled(Settings.CONTENT_TYPE_FILTER.get() != ContentType.ALL)
    }
}
