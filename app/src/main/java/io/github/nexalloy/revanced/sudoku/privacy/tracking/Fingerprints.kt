// Adapted from browzomje/browzomje-patches (GPL-3.0):
// patches/src/main/kotlin/app/browzomje/patches/easysudoku/privacy/tracking/DisableTrackingFingerprints.kt
package io.github.nexalloy.revanced.sudoku.privacy.tracking

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.StringComparisonType
import io.github.nexalloy.morphe.string

internal const val SUDOKU_ADVERTISING_ID_INFO =
    "Lcom/google/android/gms/ads/identifier/AdvertisingIdClient\$Info;"

/**
 * `AdvertisingIdClient.Info.getId()` -> the Google Advertising ID, the identifier ad networks
 * use to link sessions across apps. The play-services-ads-identifier library is bundled in
 * the 5.87.0 APK (play-services-ads-identifier.properties and the class itself are present),
 * and these are public API names, so the method name is a perfectly stable anchor here.
 */
internal object AdvertisingIdGetIdFingerprint : Fingerprint(
    definingClass = SUDOKU_ADVERTISING_ID_INFO,
    name = "getId",
    returnType = "Ljava/lang/String;",
    parameters = emptyList(),
)

/**
 * `AdvertisingIdClient.Info.isLimitAdTrackingEnabled()` -> the "user asked to limit tracking"
 * flag. Forcing it true is the half that matters: an empty ID without the flag is often
 * treated as "ID not available yet, retry".
 */
internal object AdvertisingIdLimitTrackingFingerprint : Fingerprint(
    definingClass = SUDOKU_ADVERTISING_ID_INFO,
    name = "isLimitAdTrackingEnabled",
    returnType = "Z",
    parameters = emptyList(),
)

/**
 * `AppsFlyerLib.start(Context, String devKey, AppsFlyerRequestListener)` — the real
 * implementation in `com.appsflyer.internal.AFb1rSDK` (same class name on 5.87.0, AppsFlyer
 * SDK 6.14.2, verified present with all three start overloads). The implementation class
 * name changes with every SDK release; the anchor is the not-initialised error message the
 * method logs, which on 5.87.0 grew a longer suffix ("... The API call 'start()' must be
 * called after the 'init(String, AppsFlyerConversionListener)' API method, ..."), so the
 * upstream exact-equality match was loosened to a CONTAINS match to survive that drift.
 * Neutralising this overload covers the other two, which delegate to it.
 */
internal object AppsFlyerStartFingerprint : Fingerprint(
    name = "start",
    returnType = "V",
    parameters = listOf("Landroid/content/Context;", "Ljava/lang/String;", "L"),
    strings = listOf(string("ERROR: AppsFlyer SDK is not initialized!", StringComparisonType.CONTAINS)),
)
