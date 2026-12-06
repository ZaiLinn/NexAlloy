/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.customfeeds

import app.morphe.extension.reddit.patches.CustomFeedsSidebarRowPatch
import app.morphe.extension.reddit.settings.Settings
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.reddit.layout.hide.CommunityDrawerBuilderFingerprint
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook

val RedditCustomFeedsSidebarRow = patch(
    name = "Custom Feeds sidebar row",
    description = "Adds an option to show Custom Feeds as its own row above Favorites in the sidebar.",
) {
    dependsOn(SettingsHook)

    val rowField = ::customFeedsRowField.field.apply { isAccessible = true }
    val communitiesMethod = CustomFeedsCommunitiesFingerprint.method
    val favoritesMethod = CustomFeedsFavoritesFingerprint.method
    val builderMethod = CommunityDrawerBuilderFingerprint.method
    val listParamIndex = builderMethod.parameterTypes.indexOfFirst {
        List::class.java.isAssignableFrom(it)
    }
    check(listParamIndex >= 0)

    // Remove Custom Feeds from the Communities section when the standalone row is enabled.
    communitiesMethod.hookMethod(scopedHook(builderMethod) {
        before {
            if (innerDepth != 0 || !Settings.CUSTOM_FEEDS_SIDEBAR_ROW.get()) return@before
            val presenter = outerParam.thisObject ?: return@before
            val row = rowField.get(presenter) ?: return@before
            val candidates = it.args[1] as? Collection<*> ?: return@before
            if (candidates.any { item -> item === row }) {
                it.args[1] = candidates.filter { item -> item !== row }
            }
        }
    })
    communitiesMethod.hookMethod {
        after {
            if (it.hasThrowable() || !Settings.CUSTOM_FEEDS_SIDEBAR_ROW.get()) return@after
            val presenter = it.thisObject ?: return@after
            val row = rowField.get(presenter) ?: return@after
            for (arg in it.args) {
                val list = arg as? MutableList<*> ?: continue
                val index = list.indexOfLast { item -> item === row }
                if (index >= 0) {
                    list.removeAt(index)
                }
            }
        }
    }

    // Insert Custom Feeds as a standalone row right before the Favorites section.
    favoritesMethod.hookMethod(scopedHook(builderMethod) {
        before {
            if (innerDepth != 0 || !Settings.CUSTOM_FEEDS_SIDEBAR_ROW.get()) return@before
            val presenter = outerParam.thisObject ?: return@before
            val row = rowField.get(presenter) ?: return@before
            @Suppress("UNCHECKED_CAST")
            val list = it.args[listParamIndex] as? MutableList<Any?> ?: return@before
            if (list.none { item -> item === row }) {
                CustomFeedsSidebarRowPatch.addStandaloneRow(list) { row }
            }
        }
    })

    setExtensionIsPatchIncluded(CustomFeedsSidebarRowPatch::class.java)
}
