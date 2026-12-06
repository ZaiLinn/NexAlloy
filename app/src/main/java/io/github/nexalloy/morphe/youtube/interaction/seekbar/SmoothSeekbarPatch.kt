/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5532
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.youtube.interaction.seekbar

import android.graphics.Rect
import android.view.View
import app.morphe.extension.youtube.patches.SmoothSeekbarPatch
import app.morphe.extension.youtube.settings.Settings
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.youtube.misc.settings.PreferenceScreen
import io.github.nexalloy.morphe.youtube.misc.settings.SettingsHook
import io.github.nexalloy.morphe.youtube.video.information.SeekFingerprint
import io.github.nexalloy.morphe.youtube.video.information.VideoInformationPatch
import io.github.nexalloy.patch

val smoothSeekbarPatch = patch(
    name = "Smooth seekbar",
    description = "Adds an option to move the seekbar progress continuously while the video plays."
) {
    dependsOn(SettingsHook, VideoInformationPatch)

    PreferenceScreen.SEEKBAR.addPreferences(
        SwitchPreference("morphe_smooth_seekbar", summary = true)
    )

    val drawStateField = ::seekbarDrawStateField.field.apply { isAccessible = true }
    val playedRectCopyField = ::seekbarPlayedRectCopyField.field.apply { isAccessible = true }
    val boundsField = ::seekbarBoundsField.field.apply { isAccessible = true }
    val durationHolderField = ::seekbarDurationHolderField.field.apply { isAccessible = true }
    val durationField = ::seekbarDurationField.field.apply { isAccessible = true }
    val playedTimeMethod = ::seekbarPlayedTimeMethod.method.apply { isAccessible = true }
    val thumbDraggedMethod = ::seekbarThumbDraggedMethod.method.apply { isAccessible = true }
    val thumbXField = ::seekbarThumbXField.field.apply { isAccessible = true }

    SeekFingerprint.hookMethod {
        before {
            val source = it.args.getOrNull(1) as? Enum<*> ?: return@before
            SmoothSeekbarPatch.onSeek(source)
        }
    }

    SeekbarCopyPlayedRectFingerprint.hookMethod {
        after {
            if (it.hasThrowable() || !Settings.SMOOTH_SEEKBAR.get()) return@after
            val seekbar = it.thisObject as? View ?: return@after
            val drawState = drawStateField.get(seekbar) ?: return@after
            val playedRect = playedRectCopyField.get(drawState) as? Rect ?: return@after
            val bounds = boundsField.get(seekbar) as? Rect ?: return@after
            val durationHolder = durationHolderField.get(seekbar) ?: return@after
            SmoothSeekbarPatch.setPlayedRect(
                seekbar, playedRect, bounds, durationField.getLong(durationHolder),
                playedTimeMethod.invoke(seekbar) as Long, thumbXField.getInt(seekbar),
                thumbDraggedMethod.invoke(seekbar) as Boolean,
            )
        }
    }

    SeekbarOnDrawThumbXFingerprint.hookMethod {
        before {
            val seekbar = it.thisObject as? View ?: return@before
            if (seekbar.visibility != View.VISIBLE || !seekbar.isShown || !Settings.SMOOTH_SEEKBAR.get()) return@before
            SmoothSeekbarPatch.onSeekbarDraw(seekbar)
            val originalThumbX = thumbXField.getInt(seekbar)
            val drawnThumbX = SmoothSeekbarPatch.getThumbX(
                seekbar, originalThumbX, thumbDraggedMethod.invoke(seekbar) as Boolean,
            )
            if (drawnThumbX != originalThumbX) {
                it.setObjectExtra("smoothSeekbarThumbX", originalThumbX)
                thumbXField.setInt(seekbar, drawnThumbX)
            }
        }
        after {
            val originalThumbX = it.getObjectExtra("smoothSeekbarThumbX") as? Int ?: return@after
            val seekbar = it.thisObject as? View ?: return@after
            thumbXField.setInt(seekbar, originalThumbX)
        }
    }
}
