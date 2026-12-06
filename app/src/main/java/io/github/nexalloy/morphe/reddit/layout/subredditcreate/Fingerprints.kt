/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5457
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.subredditcreate

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.string

/**
 * Composable of the community top bar that draws the Search button.
 */
internal object SubredditToolbarFingerprint : Fingerprint(
    isStatic = true,
    returnType = "V",
    filters = listOf(
        string("subreddit_toolbar_search_button"),
        // Modifier testTag.
        methodCall(
            parameters = listOf("L", "Ljava/lang/String;"),
            returnType = "L",
            location = MatchAfterImmediately()
        ),
        // Icon button: icon, label, content description, click label, expanded, click,
        // modifier, interaction source, composer, changed flags.
        methodCall(
            definingClass = "this",
            returnType = "V",
            parameters = listOf(
                "L",
                "Ljava/lang/String;",
                "Ljava/lang/String;",
                "Ljava/lang/String;",
                "Z",
                "Lkotlin/jvm/functions/Function0;",
                "L",
                "L",
                "L",
                "I"
            )
        )
    )
)

internal object SubredditHeaderStateToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("SubredditHeaderState(displayName="),
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            type = "Ljava/lang/String;",
            definingClass = "this",
            location = MatchAfterWithin(5)
        )
    )
)

internal val subredditToolbarTestTagMethod = findMethodDirect {
    SubredditToolbarFingerprint.instructionMatches[1].instruction.methodRef!!
}

internal val subredditToolbarIconButtonMethod = findMethodDirect {
    SubredditToolbarFingerprint.instructionMatches[2].instruction.methodRef!!
}

internal val subredditHeaderDisplayNameField = findFieldDirect {
    SubredditHeaderStateToStringFingerprint.instructionMatches.last().instruction.fieldRef!!
}
