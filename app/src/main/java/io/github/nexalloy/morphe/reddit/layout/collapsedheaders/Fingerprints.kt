/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5804
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.collapsedheaders

import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.literal
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.opcode

/**
 * Constructor of the collapsing top app bar state, used by profile and custom feed pages.
 * The parameter is if the header starts expanded.
 */
@StrictQuery
internal object TopAppBarStateConstructorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    parameters = listOf("Z"),
    filters = listOf(
        literal(1.0f),
    ),
)

/**
 * Collapses the community header when the user is subscribed and is not a moderator.
 */
@StrictQuery
internal object SubredditHeaderCollapseFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/screens/pager/v2/SubredditPagerViewModel;",
    returnType = "V",
    filters = listOf(
        methodCall(definingClass = "Lcom/reddit/domain/model/Subreddit;", name = "getUserIsSubscriber"),
        methodCall(
            definingClass = "Lkotlin/jvm/internal/Intrinsics;",
            name = "areEqual",
            location = MatchAfterWithin(5),
        ),
        opcode(Opcode.MOVE_RESULT, location = MatchAfterImmediately()),
        methodCall(
            definingClass = "Lcom/reddit/domain/model/Subreddit;",
            name = "getUserIsModerator",
            location = MatchAfterWithin(5),
        ),
        methodCall(
            definingClass = "Lkotlin/jvm/internal/Intrinsics;",
            name = "areEqual",
            location = MatchAfterWithin(5),
        ),
        opcode(Opcode.MOVE_RESULT, location = MatchAfterImmediately()),
    ),
)
