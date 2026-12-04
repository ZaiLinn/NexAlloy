// Adapted from browzomje/browzomje-patches (GPL-3.0):
// patches/src/main/kotlin/app/browzomje/patches/easysudoku/ads/disable_ad_sdk/DisableAdSdkPatch.kt
package io.github.nexalloy.revanced.sudoku.ads.disableadsdk

import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XC_MethodReplacement
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.sudoku.shared.checkSudokuVersion

/**
 * Build-time: the method body is replaced with `return-void`. Runtime equivalent: the method
 * is replaced with DO_NOTHING, so it returns at once and the mediation stack never
 * initialises. A deliberate side effect (kept from upstream): the "ad init success" callback
 * never fires, so no start-up preloading starts either.
 */
val SudokuDisableAdSdk = patch(
    name = "Disable ad SDK",
    description = "Stops the AppLovin MAX mediation stack — and with it Pangle, Amazon APS, " +
        "Chartboost, InMobi, Mintegral, Fyber, Bigo and the rest — from ever initialising. " +
        "The game starts faster and makes no ad-network requests at all. Requires \"Remove ads\": " +
        "on its own it would only make the app fail to find ads, not stop asking for them. " +
        "Adapted for Easy Sudoku 5.87.0.",
) {
    checkSudokuVersion()

    AdModuleInitFingerprint.hookMethod(XC_MethodReplacement.DO_NOTHING)
    Logger.printInfo { "Sudoku: ad mediation stack never initialises" }
}
