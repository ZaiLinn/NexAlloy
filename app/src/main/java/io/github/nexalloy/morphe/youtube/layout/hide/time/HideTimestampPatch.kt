package io.github.nexalloy.morphe.youtube.layout.hide.time

import app.morphe.extension.youtube.settings.Settings
import io.github.nexalloy.SwitchableHookGroup
import io.github.nexalloy.addHook
import io.github.nexalloy.watchHookSettings
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.youtube.misc.settings.PreferenceScreen
import io.github.nexalloy.patch

val HideTimestamp = patch(
    name = "Hide timestamp",
    description = "Adds an option to hide the timestamp in the bottom left of the video player.",
) {
    PreferenceScreen.SEEKBAR.addPreferences(
        SwitchPreference("morphe_hide_timestamp"),
    )

    val timeCounter = TimeCounterFingerprint.method
    val hooks = SwitchableHookGroup {
        addHook(timeCounter) {
            before { if (Settings.HIDE_TIMESTAMP.get()) it.result = null }
        }
    }
    watchHookSettings("Hide timestamp", Settings.HIDE_TIMESTAMP) {
        hooks.setEnabled(Settings.HIDE_TIMESTAMP.get())
    }
}
