/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5902
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.snapscroll

import io.github.nexalloy.AllowAbstract
import io.github.nexalloy.SkipTest
import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.checkCast
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import org.luckypray.dexkit.query.enums.StringMatchType
import io.github.nexalloy.morphe.literal
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.newInstance
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.reddit.layout.volumekeys.LazyListRequestScrollToItemFingerprint
import io.github.nexalloy.morphe.string

/**
 * Coroutine of ScrollingLogic.doFlingAnimation, which invokes FlingBehavior.performFling.
 */
@StrictQuery
internal object FlingAnimationFingerprint : Fingerprint(
    definingClass = "Landroidx/compose/foundation/gestures/ScrollingLogic\$doFlingAnimation\$2;",
    name = "invokeSuspend",
    filters = listOf(
        fieldAccess(opcode = Opcode.IGET_OBJECT, definingClass = "this", name = "this\$0"),
        methodCall(
            opcode = Opcode.INVOKE_INTERFACE,
            returnType = "Ljava/lang/Object;",
            parameters = listOf("L", "F", "Lkotlin/coroutines/jvm/internal/ContinuationImpl;"),
        ),
    ),
)

internal val flingAnimationThis0Field = findFieldDirect {
    FlingAnimationFingerprint.instructionMatches[0].instruction.fieldRef!!
}

@get:AllowAbstract
internal val flingBehaviorPerformFlingMethod = findMethodDirect {
    FlingAnimationFingerprint.instructionMatches[1].instruction.methodRef!!
}

/**
 * ScrollingLogic constructor. The first field it stores is the scrollable state.
 */
@StrictQuery
internal object ScrollingLogicConstructorFingerprint : Fingerprint(
    definingClass = { flingAnimationThis0Field().type.descriptor },
    name = "<init>",
    filters = listOf(
        methodCall(smali = "Ljava/lang/Object;-><init>()V"),
        fieldAccess(opcode = Opcode.IPUT_OBJECT, definingClass = "this", location = MatchAfterImmediately()),
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = { flingBehaviorPerformFlingMethod().declaredClass!!.descriptor },
        ),
    ),
)

internal val scrollingLogicScrollableStateField = findFieldDirect {
    ScrollingLogicConstructorFingerprint.instructionMatches[1].instruction.fieldRef!!
}

/**
 * Coroutine of 'SnapFlingBehavior.fling', which calls the SnapLayoutInfoProvider methods
 * calculateApproachOffset(velocity, decayOffset) and calculateSnapOffset(velocity).
 */
@StrictQuery
internal object SnapFlingResultFingerprint : Fingerprint(
    definingClass = "Landroidx/compose/foundation/gestures/snapping/SnapFlingBehavior\$fling\$result\$1;",
    name = "invokeSuspend",
    filters = listOf(
        fieldAccess(opcode = Opcode.IGET_OBJECT, definingClass = "this", name = "this\$0"),
        methodCall(opcode = Opcode.INVOKE_INTERFACE, returnType = "F", parameters = listOf("F", "F")),
        methodCall(opcode = Opcode.INVOKE_INTERFACE, returnType = "F", parameters = listOf("F")),
    ),
)

internal val snapFlingResultThis0Field = findFieldDirect {
    SnapFlingResultFingerprint.instructionMatches[0].instruction.fieldRef!!
}

@get:AllowAbstract
internal val snapProviderApproachMethod = findMethodDirect {
    SnapFlingResultFingerprint.instructionMatches[1].instruction.methodRef!!
}

@get:AllowAbstract
internal val snapProviderSnapMethod = findMethodDirect {
    SnapFlingResultFingerprint.instructionMatches[2].instruction.methodRef!!
}

/**
 * SnapFlingBehavior constructor taking the snap layout info provider, decay animation spec
 * and snap animation spec.
 */
@StrictQuery
internal object SnapFlingBehaviorConstructorFingerprint : Fingerprint(
    definingClass = { snapFlingResultThis0Field().type.descriptor },
    name = "<init>",
    parameters = listOf("L", "L", "L"),
)

/**
 * Coroutine of DefaultFlingBehavior.performFling, reading its decay animation spec field.
 */
@StrictQuery
internal object DefaultFlingDecayFingerprint : Fingerprint(
    definingClass = "Landroidx/compose/foundation/gestures/DefaultFlingBehavior\$performFling\$2;",
    name = "invokeSuspend",
    filters = listOf(
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            type = { SnapFlingBehaviorConstructorFingerprint().paramTypes[1].descriptor },
        ),
    ),
)

internal val defaultFlingDecayField = findFieldDirect {
    DefaultFlingDecayFingerprint.instructionMatches[0].instruction.fieldRef!!
}

/**
 * AnimationSpecKt.spring$default factory with default damping ratio 1.0f and stiffness 1500.0f.
 */
@StrictQuery
internal object SpringFactoryFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "L",
    parameters = listOf("F", "F", "Ljava/lang/Object;", "I"),
    filters = listOf(
        literal(1.0f),
        literal(1500.0f),
        opcode(Opcode.NEW_INSTANCE),
    ),
)

/**
 * Content of the custom feed screen, which creates the list state of its feed.
 * Custom feeds do not use the feed list state holder of the other feeds.
 */
@StrictQuery
internal object CustomFeedContentFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/feeds/custom/impl/screen/",
    name = "invoke",
    filters = listOf(
        checkCast(type = { LazyListRequestScrollToItemFingerprint().declaredClass!!.descriptor }),
        string("custom_screen_surface"),
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Lcom/reddit/feeds/data/FeedType;",
            name = "CUSTOM",
            location = MatchAfterWithin(5),
        ),
    ),
)

internal val customFeedComposableMethod = findMethodDirect {
    val lazyListDescriptor = LazyListRequestScrollToItemFingerprint().declaredClass!!.descriptor
    val match = CustomFeedContentFingerprint.match()
    val customFeedTypeIndex = match.instructionMatches[2].index
    match.method.instructions.toList()
        .drop(customFeedTypeIndex + 1)
        .first { insn ->
            val ref = insn.methodRef ?: return@first false
            ref.paramTypes.any { it.descriptor == lazyListDescriptor } &&
                ref.paramTypes.any { it.descriptor == "Lcom/reddit/feeds/data/FeedType;" }
        }
        .methodRef!!
}

/**
 * Remembers the list state of a feed, with the feed list state holder that 'Volume key navigation' tracks.
 */
@StrictQuery
internal object FeedListStateFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/feeds/ui/composables/feed/",
    // Not the create method of a holder lambda, which also makes a new instance of its own class.
    isStatic = true,
    custom = {
        declaredClass("com.reddit.feeds.ui.composables.feed.", StringMatchType.StartsWith)
        addInvoke {
            declaredClass(
                "com.reddit.feeds.ui.composables.feed.LazyListStateWithPostTrackingKt\$rememberFeedListStateHolder\$",
                StringMatchType.StartsWith,
            )
            name = "<init>"
        }
    },
    filters = listOf(
        newInstance("Lcom/reddit/feeds/ui/composables/feed/LazyListStateWithPostTrackingKt\$rememberFeedListStateHolder\$"),
    ),
)

/**
 * Post screens that show comments in a list from [FeedListStateFingerprint].
 * Multiple post screens may match, so resolved via [findMethodListDirect] with a narrow native invoke matcher.
 */
internal val postDetailListStateMethods = findMethodListDirect {
    val feedListState = FeedListStateFingerprint()
    findMethod {
        matcher {
            declaredClass("com.reddit.postdetail.", StringMatchType.StartsWith)
            addInvoke {
                declaredClass(feedListState.declaredClass!!.name)
                name = feedListState.name
            }
        }
    }.distinctBy { it.descriptor }
}
