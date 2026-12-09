/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5804
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.collapsedheaders

import app.morphe.extension.reddit.patches.CollapsedHeadersPatch
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook

private const val SUBSCRIBER_HOOK_DONE_KEY = "nexalloy_collapsed_header_sub_done"
private const val MODERATOR_HOOK_DONE_KEY = "nexalloy_collapsed_header_mod_done"

/**
 * Port of Morphe's `Collapsed page headers` patch (#5804).
 */
val RedditCollapsedHeaders = patch(
    name = "Collapsed page headers",
    description = "Opens communities, custom feeds and profiles with the header collapsed into the top bar.",
) {
    dependsOn(SettingsHook)

    // Profiles and custom feeds.
    TopAppBarStateConstructorFingerprint.hookMethod {
        before {
            val expanded = it.args[0] as? Boolean ?: return@before
            it.args[0] = CollapsedHeadersPatch.initialHeaderExpanded(expanded)
        }
    }

    // Communities: Reddit collapses the header when getUserIsSubscriber() == TRUE
    // and getUserIsModerator() != TRUE. Intercept only the first pair of calls in
    // SubredditHeaderCollapseFingerprint so downstream helper calls still observe real values.
    val subredditClass = classLoader.loadClass("com.reddit.domain.model.Subreddit")
    val getUserIsSubscriber = subredditClass.getMethod("getUserIsSubscriber")
    val getUserIsModerator = subredditClass.getMethod("getUserIsModerator")

    SubredditHeaderCollapseFingerprint.hookMethod(
        scopedHook(
            getUserIsSubscriber to {
                after {
                    if (innerDepth != 0 || it.hasThrowable()) return@after
                    if (outerParam.getObjectExtra(SUBSCRIBER_HOOK_DONE_KEY) != null) return@after
                    outerParam.setObjectExtra(SUBSCRIBER_HOOK_DONE_KEY, true)
                    if (CollapsedHeadersPatch.collapseSubredditHeader(false, true)) {
                        it.result = java.lang.Boolean.TRUE
                    }
                }
            },
            getUserIsModerator to {
                after {
                    if (innerDepth != 0 || it.hasThrowable()) return@after
                    if (outerParam.getObjectExtra(MODERATOR_HOOK_DONE_KEY) != null) return@after
                    outerParam.setObjectExtra(MODERATOR_HOOK_DONE_KEY, true)
                    if (CollapsedHeadersPatch.collapseSubredditHeader(false, true)) {
                        it.result = java.lang.Boolean.FALSE
                    }
                }
            },
        ),
    )

    setExtensionIsPatchIncluded(CollapsedHeadersPatch::class.java)
}
