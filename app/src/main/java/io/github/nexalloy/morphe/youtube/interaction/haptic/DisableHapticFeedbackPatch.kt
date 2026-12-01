package io.github.nexalloy.morphe.youtube.interaction.haptic

import android.os.VibrationEffect
import app.morphe.extension.youtube.settings.Settings
import io.github.nexalloy.ReversibleNullOverride
import io.github.nexalloy.SwitchableHookGroup
import io.github.nexalloy.addHook
import io.github.nexalloy.findClass
import io.github.nexalloy.watchHookSettings
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.shared.misc.settings.preference.PreferenceScreenPreference
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.youtube.misc.settings.PreferenceScreen
import io.github.nexalloy.patch

/**
 * The field of the tap and hold haptics handler that stores the vibrator.
 */
internal val tapAndHoldVibratorField = findFieldDirect {
    TapAndHoldHapticsHandlerFingerprint.instructionMatches.last().instruction.fieldRef!!
}

private fun allHapticFeedbackDisabled() =
    Settings.DISABLE_HAPTIC_FEEDBACK_CHAPTERS.get() &&
            Settings.DISABLE_HAPTIC_FEEDBACK_PRECISE_SEEKING.get() &&
            Settings.DISABLE_HAPTIC_FEEDBACK_SEEK_UNDO.get() &&
            Settings.DISABLE_HAPTIC_FEEDBACK_TAP_AND_HOLD.get() &&
            Settings.DISABLE_HAPTIC_FEEDBACK_ZOOM.get()

val DisableHapticFeedback = patch(
    name = "Disable haptic feedback",
    description = "Adds an option to disable haptic feedback in the player for various actions.",
) {
    PreferenceScreen.PLAYER.addPreferences(
        PreferenceScreenPreference(
            key = "morphe_disable_haptic_feedback",
            preferences = setOf(
                SwitchPreference("morphe_disable_haptic_feedback_chapters"),
                SwitchPreference("morphe_disable_haptic_feedback_precise_seeking"),
                SwitchPreference("morphe_disable_haptic_feedback_seek_undo"),
                SwitchPreference("morphe_disable_haptic_feedback_tap_and_hold"),
                SwitchPreference("morphe_disable_haptic_feedback_zoom"),
            )
        )
    )

    // Resolve before startup closes DexKit; live changes only attach/detach callbacks.
    val operations = listOf(
        Settings.DISABLE_HAPTIC_FEEDBACK_CHAPTERS to MarkerHapticsFingerprint.method,
        Settings.DISABLE_HAPTIC_FEEDBACK_PRECISE_SEEKING to ScrubbingHapticsFingerprint.method,
        Settings.DISABLE_HAPTIC_FEEDBACK_SEEK_UNDO to SeekUndoHapticsFingerprint.method,
        Settings.DISABLE_HAPTIC_FEEDBACK_ZOOM to ZoomHapticsFingerprint.method,
    )
    val operationHooks = operations.map { (setting, method) ->
        setting to SwitchableHookGroup {
            addHook(method) { before { if (setting.get()) it.result = null } }
        }
    }

    // Keep just this low-frequency constructor tracker while off. It lets a live
    // toggle update existing handlers and restore their original vibrator, rather
    // than leaving a permanently null field until the next activity is created.
    val vibratorField = ::tapAndHoldVibratorField.field.apply { isAccessible = true }
    val tapAndHold = ReversibleNullOverride<Any, Any>(
        read = { vibratorField.get(it) },
        write = { holder, value -> vibratorField.set(holder, value) },
    )
    TapAndHoldHapticsHandlerFingerprint.constructor.hookMethod {
        after { if (!it.hasThrowable()) tapAndHold.track(it.thisObject) }
    }

    // Process-wide vibration interception is needed only when every category is disabled.
    val vibratorClass = "android.os.Vibrator".findClass(classLoader)
    val effectVibrate = vibratorClass.getDeclaredMethod("vibrate", VibrationEffect::class.java)
    val durationVibrate = vibratorClass.getDeclaredMethod("vibrate", Long::class.javaPrimitiveType)
    val globalHooks = SwitchableHookGroup {
        for (method in listOf(effectVibrate, durationVibrate)) {
            addHook(method) { before { if (allHapticFeedbackDisabled()) it.result = null } }
        }
    }
    watchHookSettings(
        "Haptic feedback",
        *operations.map { it.first }.toTypedArray(),
        Settings.DISABLE_HAPTIC_FEEDBACK_TAP_AND_HOLD,
    ) {
        for ((setting, hooks) in operationHooks) hooks.setEnabled(setting.get())
        tapAndHold.setEnabled(Settings.DISABLE_HAPTIC_FEEDBACK_TAP_AND_HOLD.get())
        globalHooks.setEnabled(allHapticFeedbackDisabled())
    }
}
