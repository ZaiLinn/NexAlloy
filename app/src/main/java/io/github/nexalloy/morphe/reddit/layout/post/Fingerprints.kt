/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/3541
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.post

import io.github.nexalloy.AllowAbstract
import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.literal
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.newInstance
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.string

/**
 * Compose Arrangement.Horizontal interface method arrange(density, totalSize, sizes, layoutDirection, outPositions).
 */
@AllowAbstract
internal object ArrangementHorizontalArrangeFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.ABSTRACT),
    returnType = "V",
    parameters = listOf("L", "I", "[I", "Landroidx/compose/ui/unit/LayoutDirection;", "[I")
)

/**
 * Class with the post action bar composables.
 */
private object PostActionBarTagsFingerprint : Fingerprint(
    filters = listOf(
        string("actionBar_comment_button")
    )
)

/**
 * Post action bar used in the feed and post details: the vote buttons, then a row with
 * the comment button in a weighted row, then the crosspost, share and mod buttons.
 * Parameters: vote state, appearance, then the comment, crosspost, share and mod states.
 */
@StrictQuery
internal object PostActionBarRowFingerprint : Fingerprint(
    classFingerprint = PostActionBarTagsFingerprint,
    returnType = "V",
    parameters = listOf("L", "L", "L", "L", "L", "L", "L", "I"),
    filters = listOf(
        // Vote buttons appearance.
        methodCall(
            definingClass = "this",
            parameters = listOf("L"),
            returnType = "L"
        ),
        // Vote buttons.
        methodCall(
            definingClass = "this",
            parameters = listOf("L", "L", "L", "L", "I"),
            returnType = "V"
        ),
        // Buttons row measure policy, with the horizontal arrangement.
        literal(54),
        methodCall(
            parameters = listOf("L", "L", "L", "I"),
            returnType = "L",
            location = MatchAfterImmediately()
        ),
        // Spacing between the buttons.
        literal(6f),
        // Comment row measure policy.
        literal(54),
        methodCall(
            parameters = listOf("L", "L", "L", "I"),
            returnType = "L",
            location = MatchAfterImmediately()
        ),
        // Comment button.
        methodCall(
            definingClass = "this",
            parameters = listOf("L", "L", "L", "L", "L", "L", "L", "I"),
            returnType = "V"
        )
    )
)


internal val composePostVoteButtons = findMethodDirect {
    PostActionBarRowFingerprint.instructionMatches[1].instruction.methodRef!!
}

internal val composePostCommentButton = findMethodDirect {
    PostActionBarRowFingerprint.instructionMatches.last().instruction.methodRef!!
}

internal val composePostButtonsRow = findMethodDirect {
    PostActionBarRowFingerprint.instructionMatches[3].instruction.methodRef!!
}

internal val composePostCommentRow = findMethodDirect {
    PostActionBarRowFingerprint.instructionMatches[6].instruction.methodRef!!
}

/**
 * Maps a post stats element for the user's own profile Posts tab.
 */
internal object PostStatsCellDataMapperFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/postinsights/feed/mapper/PostStatsCellDataMapper\$2;",
    name = "invoke",
    filters = listOf(
        methodCall(opcode = Opcode.INVOKE_STATIC, returnType = "L"),
        opcode(Opcode.MOVE_RESULT_OBJECT, location = MatchAfterImmediately())
    ),
    custom = {
        modifiers(
            java.lang.reflect.Modifier.PUBLIC or java.lang.reflect.Modifier.FINAL,
            org.luckypray.dexkit.query.enums.MatchType.Equals
        )
    }
)

internal val postStatsCellDataMapperCall = findMethodDirect {
    PostStatsCellDataMapperFingerprint.instructionMatches[0].instruction.methodRef!!
}

/**
 * Comment stats feed element toString method used to identify its obfuscated class.
 */
internal object CommentStatsElementToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("CommentStatsElement(identifier=")
    )
)

/**
 * Builds comment stats feed elements for the user's own profile Comments tab.
 */
internal object SubmittedCommentsFeedCommentStatsFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/profile/submittedcommentsfeed/data/",
    filters = listOf(
        fieldAccess(opcode = Opcode.IGET_OBJECT, type = "Ljava/lang/Integer;"),
        opcode(Opcode.IF_EQZ, location = MatchAfterImmediately()),
        methodCall(
            definingClass = "Ljava/lang/Number;",
            name = "intValue",
            location = MatchAfterImmediately()
        ),
        newInstance(
            type = { CommentStatsElementToStringFingerprint().declaredClass!!.descriptor },
            location = MatchAfterWithin(10)
        )
    )
)
