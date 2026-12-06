/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5614
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.interaction.maturedialog

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect

internal object ContinueVerifyNsfwIncognitoFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/postdetail/refactor/events/handlers/PostLoadedNsfwIncognitoVerifyEventHandler;",
    name = "continueVerifyNsfwIncognito",
    returnType = "Ljava/lang/Object;",
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IGET_BOOLEAN,
            definingClass = "this",
            name = "shownOver18Dialog",
            type = "Z",
        ),
    ),
)

internal val shownOver18DialogField = findFieldDirect {
    ContinueVerifyNsfwIncognitoFingerprint.instructionMatches[0].instruction.fieldRef!!
}
