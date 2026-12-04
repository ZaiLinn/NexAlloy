// Adapted from browzomje/browzomje-patches (GPL-3.0):
// patches/src/main/kotlin/app/browzomje/patches/easysudoku/ads/remove_ads/RemoveAdsFingerprints.kt
package io.github.nexalloy.revanced.sudoku.ads.removeads

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.methodCall

// Easy Sudoku does not obfuscate its own class names (com.meevii.*), only method names, and
// R8 reshuffles those letters on every build. Every fingerprint below therefore anchors on
// class + signature + contained calls, never on the method name.
//
// 5.70.0 -> 5.87.0 drift (verified by REA decompilation of the installed 5.87.0 APK):
//   IapHelper.w()            -> w()      (body unchanged: same-class ()Z call + LiveData booleanValue)
//   AdUtil.G()               -> J()      (the only static ()Z of AdUtil calling IapHelper ()Z)
//   AdUtil.n(AdPositionType, Z) -> o(...)  (signature unique in AdUtil)
//   AdUtil.R(String, ViewGroup)  -> W(...)  (signature unique in AdUtil)
internal const val SUDOKU_AD_UTIL = "Lcom/meevii/common/utils/AdUtil;"
internal const val SUDOKU_IAP_HELPER = "Lcom/meevii/iap/hepler/d;"

/**
 * `IapHelper.w()` -> "the user already removed ads" (one-time purchase or subscription).
 * The main switch: ~45 call sites, among them every AdUtil ad path and the unlocks of the
 * Fun/Ice/Killer Sudoku modes. The unique method of the IapHelper that both calls another
 * `()Z` of the same class ("local purchase registered") and unwraps the ad-free LiveData
 * Boolean (5.87 body also gained a `debug_remove_ads_status` branch ahead of those calls).
 */
internal object AdFreeStateFingerprint : Fingerprint(
    definingClass = SUDOKU_IAP_HELPER,
    returnType = "Z",
    parameters = emptyList(),
    filters = listOf(
        methodCall(definingClass = SUDOKU_IAP_HELPER, parameters = emptyList(), returnType = "Z"),
        methodCall(definingClass = "Ljava/lang/Boolean;", name = "booleanValue", returnType = "Z"),
    ),
)

/**
 * `AdUtil.J()` (5.70: G()) -> the same question through the service locator. Must be hooked as
 * well: during startup the IapHelper may not be registered yet, and `J()` then returns false
 * without ever reaching `w()` — exactly the window in which the app-open ad would slip through.
 */
internal object AdUtilIsAdFreeFingerprint : Fingerprint(
    definingClass = SUDOKU_AD_UTIL,
    returnType = "Z",
    parameters = emptyList(),
    filters = listOf(
        methodCall(definingClass = SUDOKU_IAP_HELPER, parameters = emptyList(), returnType = "Z"),
    ),
)

/**
 * `AdUtil.o(AdPositionType, boolean)` (5.70: n()) -> "may an interstitial be shown right now?".
 * The nested enum AdUtil$AdPositionType is not obfuscated, so the signature is a solid anchor.
 * Safety net for interstitials, independent of the IAP state.
 */
internal object AdUtilShouldShowInterstitialFingerprint : Fingerprint(
    definingClass = SUDOKU_AD_UTIL,
    returnType = "Z",
    parameters = listOf("Lcom/meevii/common/utils/AdUtil\$AdPositionType;", "Z"),
)

/**
 * `AdUtil.W(String, ViewGroup)` (5.70: R()) -> loads the banner into the passed container, the
 * only `static void (String, ViewGroup)` of the class. Also the anchor the "Reclaim ad banner
 * space" patch uses to collapse the empty strip.
 */
internal object AdUtilShowBannerFingerprint : Fingerprint(
    definingClass = SUDOKU_AD_UTIL,
    returnType = "V",
    parameters = listOf("Ljava/lang/String;", "Landroid/view/ViewGroup;"),
)
