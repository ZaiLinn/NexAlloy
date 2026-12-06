/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5460
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.bottombar

import io.github.nexalloy.SkipTest
import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.string

/**
 * Color of a selected and of an unselected navigation button, chosen with the selected state.
 */
private val buttonColorFilters = arrayOf(
    // Selected color.
    methodCall(opcode = Opcode.INVOKE_VIRTUAL, parameters = listOf(), returnType = "J"),
    opcode(Opcode.MOVE_RESULT_WIDE, location = MatchAfterImmediately()),
    // Unselected color.
    methodCall(
        opcode = Opcode.INVOKE_VIRTUAL,
        parameters = listOf(),
        returnType = "J",
        location = MatchAfterWithin(10)
    ),
    opcode(Opcode.MOVE_RESULT_WIDE, location = MatchAfterImmediately())
)

/**
 * Button of the bottom navigation bar and of the side rail. Some app versions have two of these
 * methods, chosen by a server flag. Each chooses the icon color and then creates
 * the composable lambda that draws the label.
 */
@SkipTest
internal object BottomNavButtonColorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "V",
    filters = listOf(
        string("bottom_nav_button"),
        *buttonColorFilters,
        // Label lambda.
        methodCall(opcode = Opcode.INVOKE_DIRECT, name = "<init>"),
        // Compose group key.
        opcode(Opcode.CONST, location = MatchAfterImmediately()),
        // rememberComposableLambda()
        methodCall(
            opcode = Opcode.INVOKE_STATIC,
            returnType = "Landroidx/compose/runtime/internal/a;",
            location = MatchAfterImmediately()
        )
    )
)

/**
 * Label lambda of a navigation button, that chooses the label color.
 * It can be a lambda class shared with other composables.
 */
internal class BottomNavButtonLabelFingerprint(labelClass: String) : Fingerprint(
    definingClass = labelClass,
    name = "invoke",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
    filters = listOf(*buttonColorFilters)
)

/**
 * Design-system tab used by every top tab row. Chooses the disabled, selected and then
 * the unselected content color.
 */
internal object TopTabContentColorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "V",
    filters = listOf(
        // Disabled color.
        methodCall(opcode = Opcode.INVOKE_VIRTUAL, parameters = listOf(), returnType = "J"),
        opcode(Opcode.MOVE_RESULT_WIDE, location = MatchAfterImmediately()),
        // Selected color.
        methodCall(
            opcode = Opcode.INVOKE_VIRTUAL,
            parameters = listOf(),
            returnType = "J",
            location = MatchAfterWithin(8)
        ),
        opcode(Opcode.MOVE_RESULT_WIDE, location = MatchAfterImmediately()),
        // Unselected color.
        methodCall(
            opcode = Opcode.INVOKE_VIRTUAL,
            parameters = listOf(),
            returnType = "J",
            location = MatchAfterWithin(10)
        ),
        opcode(Opcode.MOVE_RESULT_WIDE, location = MatchAfterImmediately()),
        // TabSize.getIconSize()
        methodCall(definingClass = "Lcom/reddit/ui/compose/ds/TabSize;", returnType = "F")
    )
)

internal val bottomNavButtonColorMethods = findMethodListDirect {
    BottomNavButtonColorFingerprint.matchAll().map { it.method }
}

internal val bottomNavButtonSelectedColorMethods = findMethodListDirect {
    BottomNavButtonColorFingerprint.matchAll()
        .map { it.instructionMatches[1].instruction.methodRef!! }
        .distinctBy { it.descriptor }
}

internal val bottomNavButtonUnselectedColorMethods = findMethodListDirect {
    BottomNavButtonColorFingerprint.matchAll()
        .map { it.instructionMatches[3].instruction.methodRef!! }
        .distinctBy { it.descriptor }
}

internal val bottomNavButtonLabelMethods = findMethodListDirect {
    BottomNavButtonColorFingerprint.matchAll()
        .map { it.instructionMatches[5].instruction.methodRef!!.declaredClass!!.descriptor }
        .distinct()
        .map { labelClass -> BottomNavButtonLabelFingerprint(labelClass).run() }
}

internal val bottomNavButtonLabelSelectedColorMethods = findMethodListDirect {
    BottomNavButtonColorFingerprint.matchAll()
        .map { it.instructionMatches[5].instruction.methodRef!!.declaredClass!!.descriptor }
        .distinct()
        .map { labelClass ->
            BottomNavButtonLabelFingerprint(labelClass).instructionMatches[0].instruction.methodRef!!
        }
        .distinctBy { it.descriptor }
}

internal val bottomNavButtonLabelUnselectedColorMethods = findMethodListDirect {
    BottomNavButtonColorFingerprint.matchAll()
        .map { it.instructionMatches[5].instruction.methodRef!!.declaredClass!!.descriptor }
        .distinct()
        .map { labelClass ->
            BottomNavButtonLabelFingerprint(labelClass).instructionMatches[2].instruction.methodRef!!
        }
        .distinctBy { it.descriptor }
}

internal val topTabSelectedColorMethod = findMethodDirect {
    TopTabContentColorFingerprint.instructionMatches[2].instruction.methodRef!!
}

internal val topTabUnselectedColorMethod = findMethodDirect {
    TopTabContentColorFingerprint.instructionMatches[4].instruction.methodRef!!
}
