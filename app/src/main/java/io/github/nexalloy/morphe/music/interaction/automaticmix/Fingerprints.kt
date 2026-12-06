/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5712
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.music.interaction.automaticmix

import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findFieldListDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.InstructionLocation.MatchBeforeWithin
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.string
import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Opcode

internal object PlaybackStartDescriptorToStringFingerprint : Fingerprint(
    name = "toString",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/String;",
    filters = listOf(
        methodCall(smali = "Ljava/util/Locale;->getDefault()Ljava/util/Locale;"),
        // Video id.
        methodCall(definingClass = "this", parameters = listOf(), returnType = "Ljava/lang/String;"),
        // Playlist id.
        methodCall(
            definingClass = "this",
            parameters = listOf(),
            returnType = "Ljava/lang/String;",
            location = MatchAfterWithin(5)
        ),
        string("PlaybackStartDescriptor:\n  VideoId:%s\n  PlaylistId:%s\n  Index:%d\n  VideoIds:%s")
    )
)

internal object MusicPlaybackQueueFingerprint : Fingerprint(
    name = "<clinit>",
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        string("com/google/android/apps/youtube/music/player/queue/MusicPlaybackQueue")
    )
)

/**
 * Puts the songs of a parsed server reply in the queue.
 * Parameters are the song list of the reply, the parsed songs and a callback.
 */
internal object QueueLoadFingerprint : Fingerprint(
    classFingerprint = MusicPlaybackQueueFingerprint,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "L", "L"),
    filters = listOf(
        // Songs of the parsed reply.
        fieldAccess(opcode = Opcode.IGET_OBJECT),
        methodCall(smali = "Ljava/util/List;->isEmpty()Z", location = MatchAfterImmediately()),
        // Index of the current song.
        fieldAccess(opcode = Opcode.IGET, type = "I"),
        methodCall(smali = "Ljava/lang/Math;->max(II)I", location = MatchAfterImmediately()),
        // Number of songs in a lane.
        methodCall(opcode = Opcode.INVOKE_VIRTUAL, parameters = listOf("I"), returnType = "I"),
        // Removes songs from a lane.
        methodCall(opcode = Opcode.INVOKE_VIRTUAL, parameters = listOf("I", "I", "I"), returnType = "V"),
        // Adds songs to a lane.
        methodCall(
            opcode = Opcode.INVOKE_VIRTUAL,
            parameters = listOf("I", "I", "Ljava/util/Collection;"),
            returnType = "V"
        )
    )
)

/**
 * Loads a watch reply in the queue. Parameters are the reply and a callback.
 */
internal object QueueWatchReplyFingerprint : Fingerprint(
    classFingerprint = MusicPlaybackQueueFingerprint,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "L"),
    filters = listOf(
        // Observable flag that the queue is endless, which hides the autoplay lane in the queue list.
        // It is set from the song list of the reply.
        methodCall(smali = "Ljava/lang/Boolean;->valueOf(Z)Ljava/lang/Boolean;"),
        fieldAccess(opcode = Opcode.IGET_OBJECT, definingClass = "this", location = MatchBeforeWithin(5)),
        methodCall(
            parameters = listOf("Ljava/lang/Object;"),
            returnType = "V",
            location = MatchAfterWithin(5)
        ),
        // Parses the songs of the reply and loads them.
        methodCall(
            definingClass = "this",
            returnType = { QueueLoadFingerprint().paramTypes[1].descriptor }
        ),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately()),
        methodCall(reference = { QueueLoadFingerprint() }, location = MatchAfterWithin(5))
    )
)

/**
 * Event with a watch reply and the playback start it answers.
 */
internal object WatchReplyEventConstructorFingerprint : Fingerprint(
    name = "<init>",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    parameters = {
        listOf(
            PlaybackStartDescriptorToStringFingerprint().declaredClass!!.descriptor,
            QueueWatchReplyFingerprint().paramTypes[0].descriptor
        )
    }
)

/**
 * Loads a saved queue. Parameters are the songs of the two lanes, the index of the current song
 * and a callback.
 */
internal object QueueRestoreFingerprint : Fingerprint(
    classFingerprint = MusicPlaybackQueueFingerprint,
    parameters = listOf("Ljava/util/List;", "Ljava/util/List;", "I", "L"),
    filters = listOf(
        // Flag that the autoplay lane holds a mix. It routes the next pages of the mix to the
        // autoplay lane, and keeps the queue list from waiting for more songs.
        fieldAccess(opcode = Opcode.IPUT_BOOLEAN, definingClass = "this")
    )
)

internal val singleSongPlaybackIds = findMethodListDirect {
    PlaybackStartDescriptorToStringFingerprint.instructionMatches.slice(1..2).map { it.instruction.methodRef!! }
}

internal val parsedMixFields = findFieldListDirect {
    QueueLoadFingerprint.instructionMatches.let { matches ->
        listOf(matches[0], matches[2]).map { it.instruction.fieldRef!! }
    }
}

internal val autoplayLaneMethods = findMethodListDirect {
    QueueLoadFingerprint.instructionMatches.slice(4..6).map { it.instruction.methodRef!! }
}

internal val endlessQueueStateField = findFieldDirect {
    QueueWatchReplyFingerprint.instructionMatches[1].instruction.fieldRef!!
}

internal val setEndlessQueueMethod = findMethodDirect {
    QueueWatchReplyFingerprint.instructionMatches[2].instruction.methodRef!!
}

internal val autoplayLaneHasMixField = findFieldDirect {
    QueueRestoreFingerprint.instructionMatches.first().instruction.fieldRef!!
}
