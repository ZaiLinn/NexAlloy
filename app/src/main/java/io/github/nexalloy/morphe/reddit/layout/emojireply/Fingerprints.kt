/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5575
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.emojireply

import io.github.nexalloy.AllowAbstract
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.checkCast
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.newInstance
import io.github.nexalloy.morphe.string

private const val CREATE_MARKDOWN_CONTINUATION =
    $$"Lcom/reddit/comment/data/repository/RedditCommentRepository$createMarkdown$1;"

/**
 * Pointer input handler of a comment.
 */
@StrictQuery
internal object CommentGestureInvokeFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/comments/elements/usercomment/composables/",
    name = "invoke",
    filters = listOf(
        newInstance(
            $$"Lcom/reddit/comments/elements/usercomment/composables/UserCommentElement$commentGestureHandling$1$3;"
        )
    )
)

/**
 * Parameters are the double tap, haptic feedback, long press, press and tap handlers.
 */
@StrictQuery
internal object CommentGestureConstructorFingerprint : Fingerprint(
    classFingerprint = CommentGestureInvokeFingerprint,
    name = "<init>",
    parameters = listOf(
        "Lkotlin/jvm/functions/Function0;",
        "L",
        "Lkotlin/jvm/functions/Function0;",
        "Lkotlin/jvm/functions/Function0;",
        "Lkotlin/jvm/functions/Function0;"
    )
)

@StrictQuery
internal object OnClickCommentEventToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("OnClickCommentEvent(modelPosition=-1, modelIdWithKind=")
    )
)

/**
 * Comment click and long press action, which sends a click event for the comment.
 */
@StrictQuery
internal object CommentActionLambdaFingerprint : Fingerprint(
    name = "invoke",
    returnType = "Ljava/lang/Object;",
    parameters = listOf(),
    filters = listOf(
        newInstance(type = { OnClickCommentEventToStringFingerprint().declaredClass!!.descriptor }),
        // Comment id.
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;"
        ),
        methodCall(
            definingClass = { OnClickCommentEventToStringFingerprint().declaredClass!!.descriptor },
            name = "<init>"
        ),
        // Event sink.
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = "this"
        ),
        methodCall(
            name = "onEvent",
            returnType = "V"
        )
    )
)

@StrictQuery
internal object CreateMarkdownFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/comment/data/repository/",
    returnType = "Ljava/lang/Object;",
    filters = listOf(
        newInstance(CREATE_MARKDOWN_CONTINUATION),
        methodCall(
            definingClass = CREATE_MARKDOWN_CONTINUATION,
            name = "<init>"
        ),
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Lkotlin/coroutines/intrinsics/CoroutineSingletons;",
            name = "COROUTINE_SUSPENDED"
        ),
        fieldAccess(
            opcode = Opcode.IPUT,
            definingClass = CREATE_MARKDOWN_CONTINUATION,
            name = "label",
            type = "I"
        ),
        // Value of the successful result.
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            type = "Ljava/lang/Object;"
        ),
        checkCast(
            "Lcom/reddit/domain/model/Comment;",
            location = MatchAfterWithin(2)
        )
    )
)

@StrictQuery
internal object RepositoryConstructorFingerprint : Fingerprint(
    classFingerprint = CreateMarkdownFingerprint,
    name = "<init>",
    filters = listOf(
        methodCall(
            definingClass = "Ljava/lang/Object;",
            name = "<init>"
        )
    )
)

@StrictQuery
internal object ReceiveCommentReplyEventFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("OnReceiveCommentReplyEvent(comment=")
    )
)

@StrictQuery
internal object ReceiveCommentReplyEventConstructorFingerprint : Fingerprint(
    classFingerprint = ReceiveCommentReplyEventFingerprint,
    name = "<init>",
    parameters = listOf(
        "Lcom/reddit/domain/model/Comment;",
        "I",
        "L",
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Z",
        "Z"
    )
)

internal val createMarkdownContinuationCtor = findMethodDirect {
    CreateMarkdownFingerprint.instructionMatches[1].instruction.methodRef!!
}

internal val createMarkdownSuspendedField = findFieldDirect {
    CreateMarkdownFingerprint.instructionMatches[2].instruction.fieldRef!!
}

internal val createMarkdownLabelField = findFieldDirect {
    CreateMarkdownFingerprint.instructionMatches[3].instruction.fieldRef!!
}

internal val createMarkdownSuccessValueField = findFieldDirect {
    CreateMarkdownFingerprint.instructionMatches[4].instruction.fieldRef!!
}

internal val commentActionCommentIdField = findFieldDirect {
    CommentActionLambdaFingerprint.instructionMatches[1].instruction.fieldRef!!
}

internal val commentActionEventSinkField = findFieldDirect {
    CommentActionLambdaFingerprint.instructionMatches[3].instruction.fieldRef!!
}

@get:AllowAbstract
internal val commentActionOnEventMethod = findMethodDirect {
    CommentActionLambdaFingerprint.instructionMatches[4].instruction.methodRef!!
}
