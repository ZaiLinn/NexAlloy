/*
 * Adapted from Morphe, https://github.com/MorpheApp/morphe-patches/pull/5712
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */
package io.github.nexalloy.morphe.music.interaction.automaticmix

import app.morphe.extension.music.patches.ProtoMessage
import app.morphe.extension.music.settings.Settings
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.music.misc.settings.PreferenceScreen
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicReference

val NoAutomaticMix = patch(
    name = "No automatic mix",
    description = "Keeps the selected song in the queue and moves its suggested mix to autoplay.",
) {
    val (videoId, playlistId) = ::singleSongPlaybackIds.dexMethodList.map { it.toMethod().apply { isAccessible = true } }
    val (songs, currentIndex) = ::parsedMixFields.fieldList.onEach { it.isAccessible = true }
    val (laneSize, removeFromLane, addToLane) = ::autoplayLaneMethods.dexMethodList.map { it.toMethod().apply { isAccessible = true } }
    val endlessState = ::endlessQueueStateField.field.apply { isAccessible = true }
    val setEndless = ::setEndlessQueueMethod.method.apply { isAccessible = true }
    val hasMix = ::autoplayLaneHasMixField.field.apply { isAccessible = true }
    val loadQueue = QueueLoadFingerprint.method
    val chosenReply = AtomicReference(WeakReference<Any>(null))

    PreferenceScreen.PLAYER.addPreferences(SwitchPreference("morphe_music_no_automatic_mix", summary = true))

    WatchReplyEventConstructorFingerprint.hookMethod {
        after {
            if (it.hasThrowable() || !Settings.NO_AUTOMATIC_MIX.get()) return@after
            val start = it.args[0] ?: return@after
            val reply = it.args[1] ?: return@after
            if (!(videoId.invoke(start) as? String).isNullOrEmpty() &&
                (playlistId.invoke(start) as? String).isNullOrEmpty()
            ) chosenReply.set(WeakReference(reply))
        }
    }

    val autoplayLane = 1
    val movedMixKey = "nexalloyMovedAutomaticMix"
    QueueWatchReplyFingerprint.hookMethod(scopedHook(loadQueue) {
        before {
            if (innerDepth != 0 || it.thisObject !== outerParam.thisObject) return@before
            val reply = outerParam.args[0] ?: return@before
            if (!Settings.NO_AUTOMATIC_MIX.get() || reply !== chosenReply.get().get()) return@before
            val songList = it.args[0] ?: return@before
            val parsed = it.args[1] ?: return@before

            runCatching {
                val bytes = XposedHelpers.callMethod(songList, "toByteArray") as ByteArray
                if (!ProtoMessage(bytes).stringField(5).startsWith("RD") || currentIndex.getInt(parsed) > 0) {
                    return@runCatching
                }
                @Suppress("UNCHECKED_CAST")
                val queueSongs = songs.get(parsed) as? List<Any> ?: return@runCatching
                if (queueSongs.size < 2) return@runCatching

                // Leave the original list intact until the autoplay lane accepts the mix.
                val autoplaySongs = ArrayList(queueSongs.subList(1, queueSongs.size))
                val selectedSong = arrayListOf(queueSongs.first())
                if (!songs.type.isInstance(selectedSong)) return@runCatching
                val queue = it.thisObject
                val oldCount = laneSize.invoke(queue, autoplayLane) as Int
                addToLane.invoke(queue, autoplayLane, oldCount, autoplaySongs)
                if (oldCount > 0) removeFromLane.invoke(queue, autoplayLane, 0, oldCount)
                songs.set(parsed, selectedSong)
                it.setObjectExtra(movedMixKey, true)
            }.onFailure { error -> Logger.printException({ "Could not move suggested songs to autoplay" }, error) }
        }
        after {
            if (it.hasThrowable() || it.getObjectExtra(movedMixKey) != true) return@after
            val queue = it.thisObject
            hasMix.setBoolean(queue, true)
            endlessState.get(queue)?.let { state -> setEndless.invoke(state, false) }
        }
    })
}
