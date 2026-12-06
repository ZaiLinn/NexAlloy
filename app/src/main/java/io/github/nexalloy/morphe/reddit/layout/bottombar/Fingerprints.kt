/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5702
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.bottombar

import io.github.nexalloy.RequireAppVersion
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.string

/**
 * Navigation screen content state toString (Reddit 2026.47.0+), used to locate the
 * constructor that carries whether the current screen shows the bottom navigation bar.
 */
@RequireAppVersion(minVersion = "2026.47.0")
@StrictQuery
internal object NavScreenContentStateToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("showBottomNav=")
    )
)

@RequireAppVersion(minVersion = "2026.47.0")
@StrictQuery
internal object NavScreenContentStateConstructorFingerprint : Fingerprint(
    classFingerprint = NavScreenContentStateToStringFingerprint,
    name = "<init>",
)
