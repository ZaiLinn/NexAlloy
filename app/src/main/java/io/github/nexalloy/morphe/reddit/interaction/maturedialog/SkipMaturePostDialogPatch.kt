/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5614
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.interaction.maturedialog

import app.morphe.extension.reddit.patches.SkipMaturePostDialogPatch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch

internal val SkipMaturePostDialog = patch(
    name = "Skip mature post dialog",
    description = "Adds an option to skip the mature post warning dialog when opening an 18+ post.",
) {
    dependsOn(SettingsHook)

    val shownField = ::shownOver18DialogField.field.apply { isAccessible = true }

    ContinueVerifyNsfwIncognitoFingerprint.method.hookMethod {
        before {
            val target = it.thisObject ?: return@before
            val current = shownField.getBoolean(target)
            val spoofed = SkipMaturePostDialogPatch.spoofShownOver18Dialog(current)
            if (spoofed != current) {
                shownField.setBoolean(target, spoofed)
            }
        }
    }

    setExtensionIsPatchIncluded(SkipMaturePostDialogPatch::class.java)
}
