/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5590
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.videoquality

import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.RequireAppVersion
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.literal
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.string

/**
 * ExoPlayer Format.toString().
 */
@StrictQuery
internal object FormatToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("Format("),
        string(", ["),
        // Width.
        fieldAccess(opcode = Opcode.IGET, type = "I", location = MatchAfterWithin(3)),
        // Height.
        fieldAccess(opcode = Opcode.IGET, type = "I", location = MatchAfterWithin(4)),
        string("], [")
    )
)

/**
 * ExoPlayer AdaptiveTrackSelection constructor.
 */
@StrictQuery
internal object AdaptiveTrackSelectionConstructorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    filters = listOf(
        string("Adjusting minDurationToRetainAfterDiscardMs to be at least minDurationForQualityIncreaseMs")
    )
)

/**
 * ExoPlayer AdaptiveTrackSelection.determineIdealSelectedIndex().
 */
@StrictQuery
internal object AdaptiveTrackSelectionIdealIndexFingerprint : Fingerprint(
    classFingerprint = AdaptiveTrackSelectionConstructorFingerprint,
    returnType = "I",
    filters = listOf(
        // Long.MIN_VALUE as the time to ignore excluded tracks.
        literal(Long.MIN_VALUE),
        // Formats of the tracks.
        opcode(Opcode.IGET_OBJECT, location = MatchAfterWithin(10)),
        opcode(Opcode.AGET_OBJECT, location = MatchAfterImmediately()),
        // Bitrate of the format.
        fieldAccess(opcode = Opcode.IGET, type = "I", location = MatchAfterImmediately())
    )
)

/**
 * Sets the video size limit of the app's Data Saver in the track selector.
 */
@StrictQuery
internal object DataSaverVideoLimitFingerprint : Fingerprint(
    definingClass = $$"Lcom/reddit/mediacomponent/initializer/trackselector/RedditTrackSelector$init$1$1$1;",
    name = "invokeSuspend",
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IGET_BOOLEAN,
            definingClass = "this",
            name = $$"$enabled"
        )
    )
)

/**
 * Cache-aware track selection (Reddit 2026.47.0+) and its two fingerprints were removed:
 * com.reddit.exokit.internal.abr.ChunkCoverage does not exist on 2026.39.1.
 */

internal val formatWidthField = findFieldDirect {
    FormatToStringFingerprint.instructionMatches[2].instruction.fieldRef!!
}

internal val formatHeightField = findFieldDirect {
    FormatToStringFingerprint.instructionMatches[3].instruction.fieldRef!!
}

internal val formatBitrateField = findFieldDirect {
    AdaptiveTrackSelectionIdealIndexFingerprint.instructionMatches.last().instruction.fieldRef!!
}

internal val trackSelectionFormatsField = findFieldDirect {
    AdaptiveTrackSelectionIdealIndexFingerprint.instructionMatches[1].instruction.fieldRef!!
}

internal val dataSaverEnabledField = findFieldDirect {
    DataSaverVideoLimitFingerprint.instructionMatches.first().instruction.fieldRef!!
}

/**
 * Optional isTrackExcluded(int, long) method called inside determineIdealSelectedIndex.
 */
internal val trackSelectionIsExcludedMethod = findMethodDirect {
    val method = AdaptiveTrackSelectionIdealIndexFingerprint()
    val startIndex = AdaptiveTrackSelectionIdealIndexFingerprint.instructionMatches[0].index
    val endIndex = AdaptiveTrackSelectionIdealIndexFingerprint.instructionMatches[1].index
    method.instructions.subList(startIndex, endIndex).firstNotNullOf { instruction ->
        val ref = instruction.methodRef ?: return@firstNotNullOf null
        if (ref.returnTypeName == "boolean" && ref.paramTypeNames == listOf("int", "long")) ref else null
    }
}
