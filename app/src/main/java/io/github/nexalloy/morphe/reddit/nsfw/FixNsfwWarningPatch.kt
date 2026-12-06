/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/4869
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.nsfw

import android.content.res.Resources
import app.morphe.extension.shared.Logger
import io.github.nexalloy.callMethod
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.ResourceType
import io.github.nexalloy.morphe.getResourceId
import io.github.nexalloy.morphe.hasResourceId
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook

private const val NSFW_BOTTOM_SHEET_BACK_CALLBACK_CLASS =
    "com.reddit.agegating.impl.nsfw.composables.NsfwBottomSheet\$onInitialize\$1\$1"

internal val FixNsfwWarning = patch(
    name = "Fix NSFW warnings and unintended reveals",
    description = "Makes the NSFW warning and the back gesture return to the previous screen instead of the home screen, " +
        "prevents brief flashes of NSFW posts and profiles, and stops tagged feed images from opening when NSFW viewing is off.",
) {
    dependsOn(SettingsHook, PreventNsfwFlashing)

    // Replace the blocked screen with the warning, instead of showing the warning on top
    // of the blocked screen. Then going back cannot show the blocked screen.
    runCatching {
        val replaceScreen = ReplaceScreenFingerprint.method
        val addBottomSheet = ::showNsfwBottomSheetAddMethod.method
        ShowNsfwBottomSheetFingerprint.method.hookMethod(scopedHook(addBottomSheet) {
            before {
                if (innerDepth != 0) return@before
                replaceScreen.invoke(null, it.args[0], it.args[1])
                it.result = null
            }
        })
    }.onFailure { ex ->
        Logger.printException({ "FixNsfwWarning: ShowNsfwBottomSheet hook failure" }, ex)
    }

    // Go back when the warning is declined instead of clearing the navigation stack to Home.
    runCatching {
        val vmClass = NsfwBottomSheetViewModelConstructorFingerprint.declaredClass
        val navigateBackField = ::nsfwBottomSheetNavigateBackField.field.apply { isAccessible = true }
        val homeNav = NsfwHomeNavigationFingerprint.method
        NsfwBottomSheetHandleEventFingerprint.method.hookMethod(scopedHook(homeNav) {
            before {
                if (innerDepth != 0) return@before
                val vm = outerParam.thisObject?.takeIf(vmClass::isInstance)
                    ?: outerParam.args?.firstOrNull { arg -> arg != null && vmClass.isInstance(arg) }
                    ?: return@before
                val navigateBack = navigateBackField.get(vm) ?: return@before
                navigateBack.callMethod("invoke")
                it.result = null
            }
        })
    }.onFailure { ex ->
        Logger.printException({ "FixNsfwWarning: NsfwBottomSheetHandleEvent hook failure" }, ex)
    }

    // Enable the disabled back handler on the warning and wire it to the go-back callback.
    runCatching {
        val backCallbackCtor = classLoader.loadClass(NSFW_BOTTOM_SHEET_BACK_CALLBACK_CLASS)
            .getDeclaredConstructor(Any::class.java)
            .apply { isAccessible = true }
        val backHandler = ::nsfwBottomSheetBackHandlerMethod.method
        NsfwBottomSheetBackHandlerFingerprint.method.hookMethod(scopedHook(backHandler) {
            before {
                if (innerDepth != 0) return@before
                val sheet = outerParam.thisObject ?: return@before
                it.args[3] = backCallbackCtor.newInstance(sheet)
                it.args[4] = true
            }
        })
    }.onFailure { ex ->
        Logger.printException({ "FixNsfwWarning: NsfwBottomSheetBackHandler hook failure" }, ex)
    }

    // Change the "No thanks" button to "Go back".
    // Guarded like the regions above: a failure here must not fail the whole patch,
    // which would also drop every hook installed before it.
    runCatching {
        if (hasResourceId(ResourceType.STRING, "nsfw_no_thanks") &&
            hasResourceId(ResourceType.STRING, "action_go_back")
        ) {
            val noThanksId = getResourceId(ResourceType.STRING, "nsfw_no_thanks")
            val goBackId = getResourceId(ResourceType.STRING, "action_go_back")
            val replaceLabel: (io.github.nexalloy.MethodHookParam) -> Unit = { param ->
                if (param.args[0] == noThanksId) {
                    param.args[0] = goBackId
                }
            }
            Resources::class.java.getDeclaredMethod("getString", Int::class.javaPrimitiveType).hookMethod {
                before(replaceLabel)
            }
            Resources::class.java.getDeclaredMethod("getText", Int::class.javaPrimitiveType).hookMethod {
                before(replaceLabel)
            }
        }
    }.onFailure { ex ->
        Logger.printException({ "FixNsfwWarning: warning label hook failure" }, ex)
    }
}
