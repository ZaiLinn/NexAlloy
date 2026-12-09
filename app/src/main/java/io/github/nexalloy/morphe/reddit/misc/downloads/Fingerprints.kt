/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/6098
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.misc.downloads

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.checkCast
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.instanceOf
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.newInstance
import io.github.nexalloy.morphe.string

private const val FULL_BLEED_CONTAINER_EVENT_CLASS =
    "Lcom/reddit/fullbleedcontainer/impl/screen/FullBleedContainerEvent;"
private const val VIDEO_URLS_CLASS = "Lcom/reddit/domain/model/VideoUrls;"

/**
 * Returns the url Reddit downloads a video from. Reddit offers no download of a video without one.
 */
@StrictQuery
internal object RedditVideoGetDownloadUrlFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/domain/model/RedditVideo;",
    name = "getDownloadUrl",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = "this",
            name = "downloadUrl",
        ),
    ),
)

/**
 * Video page of the comment video viewer. The match reads its video urls.
 */
@StrictQuery
internal object CommentVideoPageToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
    filters = listOf(
        string("VideoPageElement(mediaId="),
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = "this",
            type = VIDEO_URLS_CLASS,
        ),
    ),
)

internal val commentVideoUrlsField = findFieldDirect {
    CommentVideoPageToStringFingerprint.instructionMatches[1].instruction.fieldRef!!
}

/**
 * Opens the menu of the comment video viewer. The match checks if the page it's opened for is a video page.
 */
@StrictQuery
internal object CommentVideoOpenMenuFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/fullbleedcontainer/",
    custom = {
        addInvoke {
            declaredClass("com.reddit.fullbleedcontainer.impl.data.events.OnClickOverflowShownEventHandler\$openBottomSheet\$1")
            name = "<init>"
        }
    },
    filters = listOf(
        newInstance(
            "Lcom/reddit/fullbleedcontainer/impl/data/events/OnClickOverflowShownEventHandler\$openBottomSheet\$1;",
        ),
        instanceOf(type = { CommentVideoPageToStringFingerprint().declaredClass!!.descriptor }),
        checkCast(
            type = { CommentVideoPageToStringFingerprint().declaredClass!!.descriptor },
            location = MatchAfterWithin(5),
        ),
    ),
)

/**
 * Pages list field read from the first parameter of [CommentVideoOpenMenuFingerprint]
 * immediately before checking if the first page is a video page.
 */
internal val commentVideoOpenMenuPagesField = findFieldDirect {
    val match = CommentVideoOpenMenuFingerprint.match()
    val stateDescriptor = match.method.paramTypes.first().descriptor
    val instanceOfIndex = match.instructionMatches[1].index
    match.method.instructions.toList()
        .take(instanceOfIndex)
        .last { insn ->
            insn.opcode == Opcode.IGET_OBJECT.opCode &&
                insn.fieldRef?.declaredClass?.descriptor == stateDescriptor
        }
        .fieldRef!!
}

/**
 * Creates the items of the menu of the comment video viewer. The match builds the list of the items.
 */
@StrictQuery
internal object CommentVideoMenuItemsFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/fullbleedcontainer/",
    custom = {
        addInvoke {
            declaredClass("com.reddit.fullbleedcontainer.impl.screen.FullBleedContainerEvent\$OnReportCommentClicked")
            name = "<init>"
        }
    },
    filters = listOf(
        newInstance("Lcom/reddit/fullbleedcontainer/impl/screen/FullBleedContainerEvent\$OnReportCommentClicked;"),
        checkCast("Lkotlin/collections/builders/ListBuilder;", location = MatchAfterWithin(8)),
        methodCall(
            definingClass = "Lkotlin/collections/builders/ListBuilder;",
            name = "build",
            location = MatchAfterImmediately(),
        ),
    ),
)

internal val commentVideoListBuilderBuildMethod = findMethodDirect {
    CommentVideoMenuItemsFingerprint.instructionMatches.last().instruction.methodRef!!
}

@StrictQuery
internal object CommentVideoMenuItemConstructorFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/fullbleedcontainer/impl/composables/bottomsheet/BottomSheetMenuItemUiState;",
    name = "<init>",
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = FULL_BLEED_CONTAINER_EVENT_CLASS,
        ),
    ),
)

internal val commentVideoMenuItemEventField = findFieldDirect {
    CommentVideoMenuItemConstructorFingerprint.instructionMatches[0].instruction.fieldRef!!
}

@StrictQuery
internal object CommentVideoClickedEventConstructorFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/fullbleedcontainer/impl/screen/FullBleedContainerEvent\$OnVideoClicked;",
    name = "<init>",
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;",
        ),
    ),
)

internal val commentVideoClickedMediaIdField = findFieldDirect {
    CommentVideoClickedEventConstructorFingerprint.instructionMatches[0].instruction.fieldRef!!
}

/**
 * Sends an event of the comment video viewer to its handler. The match gets the handler of the event type,
 * and the last match returns after the event is handled.
 */
@StrictQuery
internal object CommentVideoHandleEventFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/fullbleedcontainer/",
    returnType = "Ljava/lang/Object;",
    parameters = listOf(FULL_BLEED_CONTAINER_EVENT_CLASS, "L"),
    custom = {
        addInvoke {
            declaredClass("com.reddit.fullbleedcontainer.impl.screen.viewmodel.FullBleedContainerViewModel\$handleEvents\$2\$emit\$1")
            name = "<init>"
        }
    },
    filters = listOf(
        newInstance(
            "Lcom/reddit/fullbleedcontainer/impl/screen/viewmodel/FullBleedContainerViewModel\$handleEvents\$2\$emit\$1;",
        ),
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = FULL_BLEED_CONTAINER_EVENT_CLASS,
            type = "Lcom/reddit/fullbleedcontainer/impl/screen/FullBleedContainerEventType;",
        ),
        methodCall(
            definingClass = "Ljava/util/Map;",
            name = "get",
            location = MatchAfterWithin(3),
        ),
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            type = "Lkotlin/Unit;",
        ),
    ),
)
