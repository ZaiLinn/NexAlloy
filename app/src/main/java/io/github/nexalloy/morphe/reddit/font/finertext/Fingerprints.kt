/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5605
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.font.finertext

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.literal
import io.github.nexalloy.morphe.opcode

/**
 * Static initializer of the class holding the "Increase text size" slider steps
 * (130%, 150%, 180%, 200%).
 */
internal object TextSizeStepsFingerprint : Fingerprint(
    name = "<clinit>",
    returnType = "V",
    filters = listOf(
        literal(1.3f),
        literal(1.5f),
        literal(1.8f),
        literal(2.0f),
        opcode(Opcode.FILLED_NEW_ARRAY),
        fieldAccess(opcode = Opcode.SPUT_OBJECT, type = "Ljava/util/List;")
    )
)

internal val textSizeStepsField = findFieldDirect {
    TextSizeStepsFingerprint.instructionMatches.last().instruction.fieldRef!!
}
