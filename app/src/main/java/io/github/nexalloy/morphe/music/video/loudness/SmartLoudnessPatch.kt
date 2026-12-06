/*
 * Adapted from Morphe, https://github.com/MorpheApp/morphe-patches/pull/5768
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */
package io.github.nexalloy.morphe.music.video.loudness

import android.media.AudioTrack
import app.morphe.extension.music.patches.SmartLoudnessMenuPatch
import app.morphe.extension.music.patches.SmartLoudnessPatch
import app.morphe.extension.music.settings.Settings
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.music.interaction.downloads.MusicGeneratedRegistryFingerprint
import io.github.nexalloy.morphe.music.interaction.downloads.MusicMenuItemClickFingerprint
import io.github.nexalloy.morphe.music.interaction.downloads.MusicProtobufParseFromWithRegistryFingerprint
import io.github.nexalloy.morphe.music.interaction.downloads.musicMenuItemField
import io.github.nexalloy.morphe.music.misc.playservice.is_9_20_or_greater
import io.github.nexalloy.morphe.music.misc.playservice.versionCheckPatch
import io.github.nexalloy.morphe.music.misc.settings.PreferenceScreen
import io.github.nexalloy.morphe.music.video.drc.volumeNormalizationConfigMethod
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook

val SmartLoudnessControl = patch(
    name = "Smart loudness control",
    description = "Adds an adjustable loudness target and a boost limit to the YouTube Music player menu.",
    use = false,
) {
    dependsOn(versionCheckPatch)
    if (!is_9_20_or_greater) return@patch

    val (mode, loudness, nativeGain) = ::loudnessStatsFields.fieldList.onEach { it.isAccessible = true }
    val playerField = ::normalizedVolumePlayerField.field.apply { isAccessible = true }
    val renderers = ::loudnessRenderersField.field.apply { isAccessible = true }
    val rendererSinks = ::loudnessRendererSinkFields.fieldList.onEach { it.isAccessible = true }
    val forwardingSink = ::loudnessForwardingSinkField.field.apply { isAccessible = true }
    val (output, volume, track) = ::loudnessOutputFields.fieldList.onEach { it.isAccessible = true }
    val config = ::volumeNormalizationConfigMethod.method
    val parseFrom = MusicProtobufParseFromWithRegistryFingerprint.method
    val registry = MusicGeneratedRegistryFingerprint.method.invoke(null)
    val itemDefault = ::loudnessMenuDefaultInstance.field.apply { isAccessible = true }.get(null)
    val clickedItem = ::musicMenuItemField.field.apply { isAccessible = true }

    PreferenceScreen.PLAYER.addPreferences(SwitchPreference("morphe_music_smart_loudness", summary = true))
    // This preference restarts YouTube Music. Keep the playback hooks out of the hot path when off.
    if (!Settings.SMART_LOUDNESS.get()) return@patch
    SmartLoudnessMenuPatch.setMessageSerializer { item ->
        XposedHelpers.callMethod(item, "toByteArray") as? ByteArray
    }

    ApplyNormalizedVolumeFingerprint.hookMethod(scopedHook(config) {
        after {
            if (innerDepth != 0 || it.hasThrowable()) return@after
            val stats = it.result ?: return@after
            val player = playerField.get(outerParam.thisObject) ?: return@after
            if (!renderers.declaringClass.isInstance(player)) return@after
            val playerRenderers = renderers.get(player) as? Array<*> ?: return@after
            val sinks = playerRenderers.mapNotNull { renderer ->
                if (renderer == null) return@mapNotNull null
                val sinkField = rendererSinks.firstOrNull { field -> field.declaringClass.isInstance(renderer) }
                    ?: return@mapNotNull null
                var sink = sinkField.get(renderer)
                repeat(4) {
                    if (!forwardingSink.declaringClass.isInstance(sink)) return@mapNotNull sink
                    sink = forwardingSink.get(sink)
                }
                sink
            }.toTypedArray()
            SmartLoudnessPatch.onNormalization(sinks, loudness.get(stats) as? Float, nativeGain.get(stats) as? Float, mode.getInt(stats))
        }
    })

    AudioSinkApplyVolumeFingerprint.hookMethod {
        before {
            val sink = it.thisObject
            val audioOutput = output.get(sink) ?: return@before
            if (!track.declaringClass.isInstance(audioOutput)) return@before
            val audioTrack = track.get(audioOutput) as? AudioTrack ?: return@before
            if (SmartLoudnessPatch.setVolume(sink, audioTrack, volume.getFloat(sink))) it.result = null
        }
    }

    AudioTrack::class.java.getMethod("play").hookMethod {
        before { SmartLoudnessPatch.beforeAudioTrackPlay(it.thisObject as AudioTrack) }
        after { if (!it.hasThrowable()) SmartLoudnessPatch.afterAudioTrackPlay(it.thisObject as AudioTrack) }
    }
    AudioTrack::class.java.getMethod("stop").hookMethod {
        after { if (!it.hasThrowable()) SmartLoudnessPatch.afterAudioTrackStop(it.thisObject as AudioTrack) }
    }
    AudioTrack::class.java.getMethod("release").hookMethod {
        before { SmartLoudnessPatch.beforeAudioTrackRelease(it.thisObject as AudioTrack) }
        after { SmartLoudnessPatch.onAudioTrackReleased(it.thisObject as AudioTrack) }
    }

    LoudnessPlayerMenuItemsFingerprint.hookMethod {
        after {
            if (it.hasThrowable()) return@after
            val items = it.result as? List<*> ?: return@after
            val bytes = SmartLoudnessMenuPatch.getSmartLoudnessMenuItem(items) ?: return@after
            runCatching {
                val item = parseFrom.invoke(null, itemDefault, bytes, registry) ?: return@runCatching
                it.result = SmartLoudnessMenuPatch.addSmartLoudnessMenuItem(items, item)
            }.onFailure { error -> Logger.printException({ "Could not add the loudness menu item" }, error) }
        }
    }
    MusicMenuItemClickFingerprint.hookMethod {
        before { SmartLoudnessMenuPatch.onMenuItemClick(clickedItem.get(it.thisObject)) }
    }
}
