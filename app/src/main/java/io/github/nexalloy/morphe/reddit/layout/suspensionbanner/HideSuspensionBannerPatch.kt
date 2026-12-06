/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5577
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.suspensionbanner

import app.morphe.extension.reddit.patches.HideSuspensionBannerPatch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch

internal val HideSuspensionBanner = patch(
    name = "Hide suspension banner",
    description = "Adds an option to hide the banner shown while your account is suspended or banned.",
) {
    dependsOn(SettingsHook)

    ShouldShowSuspendedBannerFingerprint.method.hookMethod {
        before {
            if (HideSuspensionBannerPatch.hideSuspensionBanner()) {
                it.result = java.lang.Boolean.FALSE
            }
        }
    }

    setExtensionIsPatchIncluded(HideSuspensionBannerPatch::class.java)
}
