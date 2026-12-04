// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/trackers/BlockTrackersPatch.kt
// and extensions/quora/src/main/java/app/jofslash/extension/quora/BlockTrackersPatch.java
package io.github.nexalloy.revanced.quora

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.io.ByteArrayInputStream

private val QUORA_TRACKER_HOSTS = arrayOf(
    "google-analytics.com",
    "analytics.google.com",
    "googletagmanager.com",
    "connect.facebook.net",
    "bat.bing.com",
    "clarity.ms",
    "static.ads-twitter.com",
    "analytics.twitter.com",
    "quantserve.com",
    "quantcount.com",
    "hotjar.com",
    "hotjar.io",
    "segment.io",
    "segment.com",
    "amplitude.com",
    "mixpanel.com",
    "chartbeat.com",
    "chartbeat.net",
    "newrelic.com",
    "nr-data.net",
    "adsymptotic.com",
    "snap.licdn.com",
    "px.ads.linkedin.com",
    "ct.pinterest.com",
    "analytics.tiktok.com",
    "sc-static.net",
    "tr.snapchat.com",
    "redditstatic.com",
    "pixel.reddit.com",
)

private fun isQuoraTrackerUrl(uri: Uri): Boolean {
    val host = uri.host?.lowercase() ?: return false
    for (trackerHost in QUORA_TRACKER_HOSTS) {
        if (host == trackerHost || host.endsWith(".$trackerHost")) return true
    }
    // Facebook pixel.
    val path = uri.path ?: return false
    return (host == "facebook.com" || host.endsWith(".facebook.com")) && path.startsWith("/tr")
}

/**
 * Blocks third-party analytics and tracking requests from Quora's pages with an
 * empty response. Injection point: start of QWebViewClient.shouldInterceptRequest.
 * Verified against Quora 3.2.47: shouldInterceptRequest(WebView, WebResourceRequest): WebResourceResponse.
 */
val QuoraMiscBlockWebTrackers = patch(
    name = "Block web trackers",
    description = "Blocks requests from Quora pages to third-party analytics and tracking services.",
) {
    val clientClass = runCatching {
        classLoader.loadClass("com.quora.android.fragments.qwvf.QWebViewClient")
    }.getOrElse {
        Logger.printInfo { "Quora Block web trackers: QWebViewClient not found, skipping" }
        return@patch
    }
    val interceptRequest = XposedHelpers.findMethodExactIfExists(
        clientClass, "shouldInterceptRequest", WebView::class.java, WebResourceRequest::class.java
    )
    if (interceptRequest == null) {
        Logger.printInfo { "Quora Block web trackers: shouldInterceptRequest not found, skipping" }
        return@patch
    }
    interceptRequest.hookMethod {
        before { param ->
            val blocked = runCatching {
                val request = param.args[1] as? WebResourceRequest
                if (request == null || request.isForMainFrame) null
                else if (!isQuoraTrackerUrl(request.url)) null
                else WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }.onFailure {
                Logger.printException({ "Quora Block web trackers: failed to check request" }, it)
            }.getOrNull()
            if (blocked != null) param.result = blocked
        }
    }
}
