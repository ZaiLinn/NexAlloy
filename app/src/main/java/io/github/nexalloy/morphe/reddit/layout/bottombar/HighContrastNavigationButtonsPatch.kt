/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5460
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.bottombar

import app.morphe.extension.reddit.patches.HighContrastNavigationButtonsPatch
import io.github.nexalloy.HookDsl
import io.github.nexalloy.IScopedHookCallback
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import java.lang.reflect.Member

val RedditHighContrastNavigationButtons = patch(
    name = "High-contrast navigation buttons",
    description = "Adds an option to show the unselected buttons of the navigation bar and the top tabs in black or white instead of grey.",
) {
    dependsOn(SettingsHook)

    val buttonMethods = ::bottomNavButtonColorMethods.dexMethodList.map { it.toMethod() }
    val buttonUnselectedGetters = ::bottomNavButtonUnselectedColorMethods.dexMethodList.map { it.toMethod() }
    val labelMethods = ::bottomNavButtonLabelMethods.dexMethodList.map { it.toMethod() }
    val labelUnselectedGetters = ::bottomNavButtonLabelUnselectedColorMethods.dexMethodList.map { it.toMethod() }
    val topTabMethod = TopTabContentColorFingerprint.method
    val topTabUnselectedGetter = ::topTabUnselectedColorMethod.method

    val buttonColorHook: HookDsl<IScopedHookCallback>.() -> Unit = {
        after {
            if (innerDepth == 0 && !it.hasThrowable()) {
                it.result = HighContrastNavigationButtonsPatch.getUnselectedButtonColor(it.result as Long)
            }
        }
    }

    val buttonTargets = buttonUnselectedGetters.map { (it as Member) to buttonColorHook }.toTypedArray()
    for (method in buttonMethods) {
        method.hookMethod(scopedHook(*buttonTargets))
    }

    val labelTargets = labelUnselectedGetters.map { (it as Member) to buttonColorHook }.toTypedArray()
    for (method in labelMethods) {
        method.hookMethod(scopedHook(*labelTargets))
    }

    topTabMethod.hookMethod(scopedHook(topTabUnselectedGetter) {
        after {
            if (innerDepth == 0 && !it.hasThrowable()) {
                it.result = HighContrastNavigationButtonsPatch.getUnselectedTabColor(it.result as Long)
            }
        }
    })

    setExtensionIsPatchIncluded(HighContrastNavigationButtonsPatch::class.java)
}
