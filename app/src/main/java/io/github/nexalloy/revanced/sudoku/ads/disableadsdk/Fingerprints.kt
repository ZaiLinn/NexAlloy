// Adapted from browzomje/browzomje-patches (GPL-3.0):
// patches/src/main/kotlin/app/browzomje/patches/easysudoku/ads/disable_ad_sdk/DisableAdSdkFingerprints.kt
package io.github.nexalloy.revanced.sudoku.ads.disableadsdk

import io.github.nexalloy.morphe.Fingerprint

/**
 * The real ad-module initialisation (5.70: `xa.b.a(ya.b)`; 5.87: `jb.b.a(kb.b)`, both
 * obfuscated and drifting every release). The method builds the MeeviiAd/AppLovin MAX
 * configuration and hands it to the SDK init (5.87 body: `uc.f.f(new uc.b.a((Application) ...)
 * .e(bVar.o()).d("config/ad_config.json") ...)`), lighting up the whole mediation stack
 * (Pangle, Amazon APS, Chartboost, InMobi, Mintegral, Fyber, Bigo, ...).
 *
 * The stable anchor is the bundled config file name: the string "config/ad_config.json"
 * appears exactly once in the entire APK (verified on 5.87.0 — a single const-string
 * reference, in this method). `a(...)` is hooked rather than its try/catch caller so the
 * module's own init flow stays intact: the module is marked initialised, nothing throws,
 * and no SDK ever starts. Without initialisation the placement table stays empty and every
 * SDK query (isReady/show/load) takes the app's existing "config never arrived" null path.
 */
internal object AdModuleInitFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L"),
    strings = listOf("config/ad_config.json"),
)
