// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/ads/Fingerprints.kt
package io.github.nexalloy.revanced.quora

import io.github.nexalloy.morphe.Fingerprint

// Feed content filters run their page scripts from QWebViewClient.onPageFinished, exactly
// like the upstream build-time injection point. Kept as a separate fingerprint object so
// this patch group stays independent of the ads patch group. Verified against Quora 3.2.47.
internal object QuoraFeedPageFinishedFingerprint : Fingerprint(
    definingClass = "Lcom/quora/android/fragments/qwvf/QWebViewClient;",
    name = "onPageFinished",
    returnType = "V",
    parameters = listOf("Landroid/webkit/WebView;", "Ljava/lang/String;"),
)
