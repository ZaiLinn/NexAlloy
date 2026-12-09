/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5897
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.posttext

import app.morphe.extension.reddit.patches.ShowPostTextInFeedPatch
import app.morphe.extension.reddit.patches.ShowPostTextInFeedPatch.PostSection
import app.morphe.extension.reddit.settings.Settings
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.reddit.layout.feed.FeedFilterLinkConstructorFingerprint
import io.github.nexalloy.morphe.reddit.layout.feed.PreviewTextElementConstructorFingerprint
import io.github.nexalloy.morphe.reddit.layout.feed.feedElementLinkIdMethod
import io.github.nexalloy.morphe.reddit.layout.hide.homeFlairPersistentList
import io.github.nexalloy.morphe.reddit.layout.hide.homeFlairSectionFields
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook

private const val PADDING_TOP_DEFAULT_MASK = 2

/**
 * Port of Morphe's `Show post text in feed` patch (#5897).
 */
val RedditShowPostTextInFeed = patch(
    name = "Show post text in feed",
    description = "Shows the text of image, gallery and video posts below the media in feeds.",
) {
    dependsOn(SettingsHook)

    // Save the text of each post model that Reddit creates.
    val linkConstructor = FeedFilterLinkConstructorFingerprint.constructor
    val linkClass = linkConstructor.declaringClass
    val getKindWithId = linkClass.getMethod("getKindWithId")
    val getSpoiler = linkClass.getMethod("getSpoiler")
    val getQuarantine = linkClass.getMethod("getQuarantine")
    val getSelftext = linkClass.getMethod("getSelftext")

    linkConstructor.hookMethod {
        after {
            if (it.hasThrowable() || !Settings.SHOW_POST_TEXT_IN_FEED.get()) return@after
            val link = it.thisObject ?: return@after
            ShowPostTextInFeedPatch.rememberText(
                getKindWithId.invoke(link) as? String,
                getSpoiler.invoke(link) == true,
                getQuarantine.invoke(link) == true,
                getSelftext.invoke(link) as? String,
            )
        }
    }

    // Resolve the app types and methods used to create a preview text section.
    val (linkIdField, sectionsField, uniqueIdField, identifierField) =
        ::homeFlairSectionFields.fieldList.map { it.apply { isAccessible = true } }
    val elementConstructor = PreviewTextElementConstructorFingerprint.constructor.apply { isAccessible = true }
    val elementParamTypes = elementConstructor.parameterTypes
    val previewTextSectionCtor = PreviewTextSectionConstructorFingerprint.constructor.apply { isAccessible = true }
    val previewTextSectionClass = PreviewTextSectionToStringFingerprint.declaredClass
    val richTextSectionClass = RichTextSectionToStringFingerprint.declaredClass
    val mediaSectionClasses = listOf(
        ImageSectionToStringFingerprint.declaredClass,
        GallerySectionToStringFingerprint.declaredClass,
        VideoSectionToStringFingerprint.declaredClass,
    )
    val persistentListOf = ::homeFlairPersistentList.method.apply { isAccessible = true }

    fun findInsertIndex(sections: List<*>): Int {
        var insertIndex = -1
        for (i in sections.indices) {
            val item = sections[i] ?: continue
            if (previewTextSectionClass.isInstance(item) || richTextSectionClass.isInstance(item)) {
                return -1
            }
            if (mediaSectionClasses.any { it.isInstance(item) }) {
                insertIndex = i + 1
            }
        }
        return insertIndex
    }

    FeedPostSectionContentFingerprint.hookMethod {
        before {
            if (!Settings.SHOW_POST_TEXT_IN_FEED.get()) return@before
            val post = it.thisObject ?: return@before
            ShowPostTextInFeedPatch.showPostText(object : PostSection {
                override fun patch_getPostTextLinkId(): String? = linkIdField.get(post) as? String

                override fun patch_canAddPostText(): Boolean {
                    val sections = sectionsField.get(post) as? List<*> ?: return false
                    return findInsertIndex(sections) >= 0
                }

                override fun patch_addPostText(text: String, maxLines: Int): Boolean {
                    synchronized(post) {
                        val sections = sectionsField.get(post) as? List<*> ?: return false
                        val insertIndex = findInsertIndex(sections)
                        if (insertIndex < 0) return false

                        val args = Array<Any?>(elementParamTypes.size) { index ->
                            when (index) {
                                0 -> linkIdField.get(post)
                                1 -> uniqueIdField.get(post)
                                3 -> identifierField.get(post)
                                4 -> text
                                5 -> maxLines
                                else -> defaultArgFor(elementParamTypes[index])
                            }
                        }
                        val element = elementConstructor.newInstance(*args)
                        val previewSection = previewTextSectionCtor.newInstance(element)
                        val updated = ArrayList<Any?>(sections.size + 1)
                        updated.addAll(sections)
                        updated.add(insertIndex, previewSection)
                        sectionsField.set(post, persistentListOf.invoke(null, updated.toTypedArray()))
                        return true
                    }
                }
            })
        }
    }

    // Add top padding between the media and the added preview text.
    val previewDataField = ::previewTextSectionDataField.field.apply { isAccessible = true }
    val getLinkIdMethod = ::feedElementLinkIdMethod.method.apply { isAccessible = true }
    val paddingDefaultMethod = ::previewTextPaddingDefaultMethod.method

    PreviewTextSectionContentFingerprint.hookMethod(
        scopedHook(paddingDefaultMethod) {
            before {
                if (innerDepth != 0 || !Settings.SHOW_POST_TEXT_IN_FEED.get()) return@before
                val mask = it.args[5] as? Int ?: return@before
                if ((mask and PADDING_TOP_DEFAULT_MASK) == 0) return@before
                val section = outerParam.thisObject ?: return@before
                val element = previewDataField.get(section) ?: return@before
                val linkId = getLinkIdMethod.invoke(element) as? String ?: return@before
                if (ShowPostTextInFeedPatch.hasAddedPostText(linkId)) {
                    it.args[2] = ShowPostTextInFeedPatch.POST_TEXT_TOP_PADDING_DP
                    it.args[5] = mask and PADDING_TOP_DEFAULT_MASK.inv()
                }
            }
        },
    )

    setExtensionIsPatchIncluded(ShowPostTextInFeedPatch::class.java)
}

private fun defaultArgFor(type: Class<*>): Any? = when (type) {
    java.lang.Boolean.TYPE -> false
    java.lang.Byte.TYPE -> 0.toByte()
    java.lang.Short.TYPE -> 0.toShort()
    java.lang.Integer.TYPE -> 0
    java.lang.Long.TYPE -> 0L
    java.lang.Float.TYPE -> 0f
    java.lang.Double.TYPE -> 0.0
    java.lang.Character.TYPE -> '\u0000'
    else -> null
}
