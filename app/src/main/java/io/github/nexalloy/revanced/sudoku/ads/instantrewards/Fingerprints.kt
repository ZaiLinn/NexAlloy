// Adapted from browzomje/browzomje-patches (GPL-3.0):
// patches/src/main/kotlin/app/browzomje/patches/easysudoku/ads/instant_rewards/InstantRewardsFingerprints.kt
package io.github.nexalloy.revanced.sudoku.ads.instantrewards

import io.github.nexalloy.morphe.Fingerprint

/**
 * `AdUtil.c0(Context, String placement, String from, String scene, jd.l listener)` -> shows a
 * rewarded ad (5.70: `V(...)`, listener type was `vc.k`). The only method of AdUtil with five
 * parameters; the other two show paths have six and seven. The last parameter is the app's
 * IADListener interface (`jd.l` on 5.87.0 — obfuscated and drifting), so it is declared as
 * `"L"`, which the fingerprint DSL reads as "any object type".
 */
internal object RewardedAdShowFingerprint : Fingerprint(
    definingClass = "Lcom/meevii/common/utils/AdUtil;",
    returnType = "Z",
    parameters = listOf(
        "Landroid/content/Context;",
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "L",
    ),
)
