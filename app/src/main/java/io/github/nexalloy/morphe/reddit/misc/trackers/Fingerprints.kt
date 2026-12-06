/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5576
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.misc.trackers

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.findConcreteOverrides
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.methodCall

internal const val APPS_FLYER_CLASS = "Lcom/appsflyer/AppsFlyerLib;"

/**
 * Initializes the AppsFlyer attribution SDK. Reddit 2026.10.0 does not include the SDK.
 */
internal object AppsFlyerInitFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(
        methodCall(
            definingClass = APPS_FLYER_CLASS,
            name = "init",
        ),
    ),
)

/**
 * The concrete implementations of [APPS_FLYER_CLASS].init.
 *
 * The call site references the abstract declaration, which Xposed cannot hook, so every
 * implementation is hooked instead.
 */
internal val appsFlyerInitMethods = findMethodListDirect {
    val ref = AppsFlyerInitFingerprint.instructionMatches.first().instruction.methodRef!!
    findConcreteOverrides(
        declaringClass = ref.declaredClass!!.descriptor,
        name = ref.name,
        parameters = ref.paramTypes.map { it.descriptor },
        returnType = ref.returnType?.descriptor,
    )
}
