// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/ads/Fingerprints.kt
package io.github.nexalloy.revanced.quora

import io.github.nexalloy.morphe.Fingerprint

// Quora renders its content in a WebView. QWebViewClient is the shared WebViewClient of
// com.quora.android.fragments.qwvf.QWebView, so every finished page and every resource
// request passes through these two methods. Verified against Quora 3.2.47.
internal object QuoraAdsPageFinishedFingerprint : Fingerprint(
    definingClass = "Lcom/quora/android/fragments/qwvf/QWebViewClient;",
    name = "onPageFinished",
    returnType = "V",
    parameters = listOf("Landroid/webkit/WebView;", "Ljava/lang/String;"),
)

internal object QuoraAdsInterceptRequestFingerprint : Fingerprint(
    definingClass = "Lcom/quora/android/fragments/qwvf/QWebViewClient;",
    name = "shouldInterceptRequest",
    returnType = "Landroid/webkit/WebResourceResponse;",
    parameters = listOf("Landroid/webkit/WebView;", "Landroid/webkit/WebResourceRequest;"),
)
