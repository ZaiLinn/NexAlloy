/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5693
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.post

import app.morphe.extension.reddit.patches.HidePostHeaderElementsPatch
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.scopedHook
import java.lang.reflect.Field

/**
 * Hides the username, the user avatar, the subreddit icon and the mod badge in the header of
 * posts in the feeds, and the whole header of posts that show the author, such as in subreddit
 * feeds. Requires Reddit 2026.24.0+.
 */
internal fun PatchExecutor.hidePostHeaderElements() {
    val headerIcon = PostHeaderIconFingerprint.method
    val postHeader = PostHeaderFingerprint.method
    val compactHeaderIcon = CompactPostHeaderIconFingerprint.method
    val labelMethod = MetadataHeaderElementLabelFingerprint.method
    val usernameCtor = ::usernameLabelConstructor.constructor
    val usernameLabelClass = usernameCtor.declaringClass
    val compactHeader = CompactPostHeaderFingerprint.method
    val compactSourceField = ::compactHeaderSourceField.field.apply { isAccessible = true }
    val compactLabelCtor = ::compactHeaderLabelConstructor.constructor
    val compactHeaderRow = CompactPostHeaderRowFingerprint.method
    val compactLabelText = ::compactHeaderLabelTextField.field.apply { isAccessible = true }

    // Card view header: hide whole header, hide post age, and hide icon (avatar / subreddit icon).
    postHeader.hookMethod {
        before {
            val isUsername = usernameLabelClass.isInstance(it.args[0])
            if (HidePostHeaderElementsPatch.hideCardPostHeader(isUsername)) {
                it.result = null
                return@before
            }
            if (it.args.size > 4 && it.args[4] is String?) {
                it.args[4] = HidePostHeaderElementsPatch.getPostAge(isUsername, it.args[4] as? String)
            }
        }
    }
    postHeader.hookMethod(scopedHook(headerIcon) {
        before {
            if (innerDepth == 0 &&
                HidePostHeaderElementsPatch.hideCardIcon(usernameLabelClass.isInstance(outerParam.args[0]))
            ) {
                it.result = null
            }
        }
    })

    // Compact view header icon (subreddit icon).
    compactHeaderIcon.hookMethod(scopedHook(headerIcon) {
        before {
            if (innerDepth == 0 && HidePostHeaderElementsPatch.hideCompactIcon()) {
                it.result = null
            }
        }
    })

    // Card view username label text.
    labelMethod.hookMethod(scopedHook(usernameCtor) {
        before {
            if (innerDepth == 0) {
                val text = it.args[0] as? String ?: return@before
                it.args[0] = HidePostHeaderElementsPatch.getUsernameLabel(text)
            }
        }
    })

    // Compact view header row: hide whole header when showing author.
    compactHeaderRow.hookMethod {
        before {
            val label = it.args[0] ?: return@before
            val text = compactLabelText.get(label) as? String
            if (HidePostHeaderElementsPatch.hideCompactPostHeader(text)) {
                it.result = null
            }
        }
    }

    // Compact view username label & post age.
    val showAgeIsBool = compactHeader.parameterTypes.getOrNull(2) == Boolean::class.javaPrimitiveType
    if (showAgeIsBool) {
        compactHeader.hookMethod {
            before {
                val post = it.args[0] ?: return@before
                val text = compactSourceField.get(post) as? String
                if (HidePostHeaderElementsPatch.hideCompactLabel(text)) {
                    it.args[2] = false
                }
            }
        }
    }
    compactHeader.hookMethod(scopedHook(compactLabelCtor) {
        before {
            if (innerDepth == 0) {
                val text = it.args[0] as? String
                if (HidePostHeaderElementsPatch.hideCompactLabel(text)) {
                    it.args[0] = ""
                }
            }
        }
    })

    // Mod and admin badges on card and compact feed post models.
    val modRoleClass = classLoader.loadClass("com.reddit.feeds.model.PostMetadataModRoleIndicator")
    for (mapper in listOf(
        MetadataHeaderElementMapperFingerprint.method,
        ClassicPostElementMapperFingerprint.method,
    )) {
        val modelClass = mapper.returnType
        val directFields = modelClass.declaredFields
            .filter { it.type == modRoleClass }
            .onEach { it.isAccessible = true }
        val listFields = modelClass.declaredFields
            .filter { List::class.java.isAssignableFrom(it.type) }
            .onEach { it.isAccessible = true }

        mapper.hookMethod {
            after {
                if (it.hasThrowable() || !HidePostHeaderElementsPatch.hideModBadge()) return@after
                val result = it.result ?: return@after
                clearModRoleFields(result, directFields, listFields, modRoleClass)
            }
        }
    }

    setExtensionIsPatchIncluded(HidePostHeaderElementsPatch::class.java)
}

private fun clearModRoleFields(
    target: Any,
    directFields: List<Field>,
    listFields: List<Field>,
    modRoleClass: Class<*>,
) {
    for (field in directFields) {
        if (field.get(target) != null) {
            field.set(target, null)
        }
    }
    for (field in listFields) {
        val list = field.get(target) as? List<*> ?: continue
        if (list.any { modRoleClass.isInstance(it) }) {
            field.set(target, list.filterNot { modRoleClass.isInstance(it) })
        }
    }
}
