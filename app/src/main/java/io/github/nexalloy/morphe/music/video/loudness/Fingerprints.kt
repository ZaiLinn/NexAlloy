/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5768
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.music.video.loudness

import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findFieldListDirect
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.string
import io.github.nexalloy.morphe.music.interaction.crossfade.MusicExoPlayerImplFingerprint
import io.github.nexalloy.morphe.music.video.drc.volumeNormalizationConfigMethod
import io.github.nexalloy.morphe.Opcode

private const val EXO_PLAYER = "Landroidx/media3/exoplayer/ExoPlayer;"
internal const val AUDIO_TRACK = "Landroid/media/AudioTrack;"

/**
 * The loudness normalization values of the current track.
 * Matches the field reads of normalization mode, loudness, normalization gain and final volume.
 */
internal object VolumeStatsToStringFingerprint : Fingerprint(
    name = "toString",
    filters = listOf(
        string("VolumeStats(normalizationMode="),
        fieldAccess(type = "I", opcode = Opcode.IGET, location = MatchAfterWithin(4)),
        string(", loudnessForNormalization="),
        fieldAccess(type = "Ljava/lang/Float;", opcode = Opcode.IGET_OBJECT, location = MatchAfterWithin(3)),
        string(", absoluteNormalizationGain="),
        fieldAccess(type = "Ljava/lang/Float;", opcode = Opcode.IGET_OBJECT, location = MatchAfterWithin(3)),
        string(", finalVolume="),
        fieldAccess(type = "F", opcode = Opcode.IGET, location = MatchAfterWithin(3)),
    ),
)

/**
 * Reads the final volume of the volume stats and applies it to the player.
 * The match is before the player skips the volume if it is unchanged.
 */
private val applyNormalizedVolumeFilters = listOf(
    fieldAccess(
        reference = { VolumeStatsToStringFingerprint.instructionMatches[7].instruction.fieldRef!! },
        opcode = Opcode.IGET
    ),
    fieldAccess(type = EXO_PLAYER, opcode = Opcode.IGET_OBJECT, location = MatchAfterWithin(8)),
    methodCall(
        definingClass = EXO_PLAYER,
        parameters = listOf("F"),
        returnType = "V",
        location = MatchAfterImmediately()
    ),
)

internal object ApplyNormalizedVolumeFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("F"),
    filters = listOf(
        methodCall(reference = { volumeNormalizationConfigMethod() }),
        opcode(Opcode.MOVE_RESULT_OBJECT, location = MatchAfterImmediately()),
    ) + applyNormalizedVolumeFilters,
)

/**
 * Constructor of ExoPlayerImpl that stores the renderers of the renderers factory.
 */
internal object ExoPlayerRenderersFingerprint : Fingerprint(
    classFingerprint = MusicExoPlayerImplFingerprint,
    name = "<init>",
    filters = listOf(
        methodCall(
            parameters = listOf("Landroid/os/Handler;", "L", "L", "L", "L"),
            returnType = "[L",
            opcodes = listOf(Opcode.INVOKE_INTERFACE, Opcode.INVOKE_INTERFACE_RANGE),
        ),
        opcode(Opcode.MOVE_RESULT_OBJECT, location = MatchAfterImmediately()),
        fieldAccess(opcode = Opcode.IPUT_OBJECT, definingClass = "this", location = MatchAfterImmediately()),
    ),
)

/**
 * DefaultAudioSink.handleBuffer().
 */
internal object AudioSinkHandleBufferFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf("Ljava/nio/ByteBuffer;", "J", "I"),
    filters = listOf(
        methodCall(smali = "$AUDIO_TRACK->getAudioSessionId()I"),
        opcode(Opcode.MOVE_RESULT, location = MatchAfterImmediately()),
    ),
)

private val audioSinkField = fieldAccess(
    definingClass = "this",
    type = { AudioSinkHandleBufferFingerprint().declaredClass!!.interfaces.single().descriptor },
    opcode = Opcode.IPUT_OBJECT,
)

/**
 * MediaCodecAudioRenderer.getName().
 */
internal object MediaCodecAudioRendererNameFingerprint : Fingerprint(
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("MediaCodecAudioRenderer"),
        opcode(Opcode.RETURN_OBJECT, location = MatchAfterImmediately())
    ),
)

internal object MediaCodecAudioRendererConstructorFingerprint : Fingerprint(
    classFingerprint = MediaCodecAudioRendererNameFingerprint,
    name = "<init>",
    filters = listOf(audioSinkField),
)

/**
 * DecoderAudioRenderer, the superclass of the Opus renderer.
 */
internal object DecoderAudioRendererStreamChangesFingerprint : Fingerprint(
    filters = listOf(
        string("Too many stream changes, so dropping offset: ")
    ),
)

internal object DecoderAudioRendererConstructorFingerprint : Fingerprint(
    classFingerprint = DecoderAudioRendererStreamChangesFingerprint,
    name = "<init>",
    filters = listOf(audioSinkField),
)

/**
 * ForwardingAudioSink.handleBuffer().
 */
internal object ForwardingAudioSinkHandleBufferFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf("Ljava/nio/ByteBuffer;", "J", "I"),
    filters = listOf(
        fieldAccess(
            definingClass = "this",
            type = { AudioSinkHandleBufferFingerprint().declaredClass!!.interfaces.single().descriptor },
            opcode = Opcode.IGET_OBJECT
        ),
        methodCall(
            opcode = Opcode.INVOKE_INTERFACE,
            parameters = listOf("Ljava/nio/ByteBuffer;", "J", "I"),
            returnType = "Z",
            location = MatchAfterImmediately()
        ),
    ),
)

/**
 * DefaultAudioSink method that applies the volume to the AudioTrack.
 */
internal object AudioSinkApplyVolumeFingerprint : Fingerprint(
    classFingerprint = AudioSinkHandleBufferFingerprint,
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        // The output that holds the AudioTrack.
        fieldAccess(definingClass = "this", opcode = Opcode.IGET_OBJECT),
        // The volume.
        fieldAccess(definingClass = "this", type = "F", opcode = Opcode.IGET, location = MatchAfterImmediately()),
        fieldAccess(type = AUDIO_TRACK, opcode = Opcode.IGET_OBJECT, location = MatchAfterWithin(3)),
        methodCall(smali = "$AUDIO_TRACK->setVolume(F)I", location = MatchAfterImmediately()),
    ),
)

internal val loudnessStatsFields = findFieldListDirect {
    VolumeStatsToStringFingerprint.instructionMatches.let { matches ->
        listOf(matches[1], matches[3], matches[5]).map { it.instruction.fieldRef!! }
    }
}

internal val normalizedVolumePlayerField = findFieldDirect {
    ApplyNormalizedVolumeFingerprint.instructionMatches[3].instruction.fieldRef!!
}

internal val loudnessRenderersField = findFieldDirect {
    ExoPlayerRenderersFingerprint.instructionMatches[2].instruction.fieldRef!!
}

internal val loudnessRendererSinkFields = findFieldListDirect {
    listOf(
        MediaCodecAudioRendererConstructorFingerprint.instructionMatches.first().instruction.fieldRef!!,
        DecoderAudioRendererConstructorFingerprint.instructionMatches.first().instruction.fieldRef!!,
    )
}

internal val loudnessForwardingSinkField = findFieldDirect {
    ForwardingAudioSinkHandleBufferFingerprint.instructionMatches.first().instruction.fieldRef!!
}

internal val loudnessOutputFields = findFieldListDirect {
    AudioSinkApplyVolumeFingerprint.instructionMatches.take(3).map { it.instruction.fieldRef!! }
}

internal object LoudnessPlayerMenuItemsFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/util/List;",
    parameters = listOf("L", "Z"),
    filters = listOf(
        methodCall(name = "isEmpty", parameters = listOf(), returnType = "Z"),
        opcode(Opcode.INSTANCE_OF),
        opcode(Opcode.INSTANCE_OF),
        methodCall(opcode = Opcode.INVOKE_INTERFACE, parameters = listOf(), returnType = "L"),
    ),
)

internal val loudnessMenuDefaultInstance = findFieldDirect {
    val item = LoudnessPlayerMenuItemsFingerprint.instructionMatches.last().instruction.methodRef!!.returnType!!
    item.fields.single {
        java.lang.reflect.Modifier.isStatic(it.modifiers) &&
            java.lang.reflect.Modifier.isFinal(it.modifiers) && it.type.descriptor == item.descriptor
    }
}
