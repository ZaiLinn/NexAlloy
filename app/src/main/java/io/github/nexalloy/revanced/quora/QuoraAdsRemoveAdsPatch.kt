// Adapted from JoFSlash/morphe-patches (GPL-3.0):
// - patches/src/main/kotlin/app/jofslash/patches/quora/ads/RemoveAdsPatch.kt
// - extensions/quora/src/main/java/app/jofslash/extension/quora/RemoveAdsPatch.java
package io.github.nexalloy.revanced.quora

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import app.morphe.extension.shared.Logger
import io.github.nexalloy.patch
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Ad elements on quora.com. Taken from the EasyList and uBlock Origin rules for Quora,
 * keeping only the selectors that use Quora's stable class names.
 */
private val QUORA_ADS_SELECTORS = listOf(
    "[class*=\"dom_annotate_ad_\"]",
    ".dom_annotate_multifeed_bundle_AdBundle",
    // Other ad units, such as BrandSafetyAdBundle on the Home feed.
    "[class*=\"dom_annotate_multifeed_bundle_\"][class*=\"AdBundle\"]",
    ".dom_annotate_google_ad",
    ".spacing_log_question_page_ad",
    ".AdBundle",
    ".AdStory",
    ".q-sticky:has(.dom_annotate_google_ad)",
    "[class^=\"q-box dom_annotate_question_answer_item_\"] .qu-borderTop:has(.dom_annotate_google_ad)",
).joinToString(",")

/**
 * Injected once per document. The style also applies to content Quora loads later,
 * such as more feed items while scrolling.
 */
private val QUORA_ADS_INJECT_SCRIPT = "(function(){" +
    "if(document.getElementById('nexalloy-remove-ads'))return;" +
    "var s=document.createElement('style');" +
    "s.id='nexalloy-remove-ads';" +
    "s.textContent='" + QUORA_ADS_SELECTORS.replace("'", "\\'") + "{display:none !important;}';" +
    "(document.head||document.documentElement).appendChild(s);" +
    "})();"

private val QUORA_ADS_HOSTS = arrayOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "googletagservices.com",
    "adservice.google.com",
    "imasdk.googleapis.com",
    "amazon-adsystem.com",
    "adnxs.com",
    "adsrvr.org",
    "criteo.com",
    "criteo.net",
    "pubmatic.com",
    "rubiconproject.com",
    "openx.net",
    "casalemedia.com",
    "indexww.com",
    "3lift.com",
    "sharethrough.com",
    "taboola.com",
    "outbrain.com",
    "moatads.com",
    "scorecardresearch.com",
)

private val quoraAdsErrors = AtomicInteger()

private fun isQuoraAdUrl(uri: Uri): Boolean {
    val host = uri.host?.lowercase() ?: return false
    if (QUORA_ADS_HOSTS.any { host == it || host.endsWith(".$it") }) return true
    val path = uri.path ?: return false
    return (host == "quora.com" || host.endsWith(".quora.com")) && path.startsWith("/ads/")
}

/**
 * Runtime port of the build-time patch that injected the extension at the start of
 * QWebViewClient.onPageFinished and QWebViewClient.shouldInterceptRequest.
 * The patch toggle replaces the per-page PatchSettings check of the upstream extension.
 */
val QuoraAdsRemoveAds = patch(
    name = "Remove ads",
    description = "Hides promoted answers, sponsored posts and Google ads in the feed and on question " +
            "pages, and blocks requests to ad servers. Adapted for Quora 3.2.47.",
    use = true,
) {
    // Inject a stylesheet that hides ad elements whenever a page finishes loading.
    QuoraAdsPageFinishedFingerprint.hookMethod {
        before { param ->
            val webView = param.args[0] as? WebView ?: return@before
            runCatching {
                webView.evaluateJavascript(QUORA_ADS_INJECT_SCRIPT, null)
            }.onFailure {
                if (quoraAdsErrors.incrementAndGet() <= 3) {
                    Logger.printException({ "Quora ads: failed to inject ad stylesheet" }, it)
                }
            }
        }
    }

    // Answer requests to ad servers with an empty response.
    QuoraAdsInterceptRequestFingerprint.hookMethod {
        before { param ->
            runCatching {
                val request = param.args[1] as? WebResourceRequest ?: return@runCatching
                if (request.isForMainFrame) return@runCatching
                val uri = request.url ?: return@runCatching
                if (!isQuoraAdUrl(uri)) return@runCatching
                param.result = WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }.onFailure {
                if (quoraAdsErrors.incrementAndGet() <= 3) {
                    Logger.printException({ "Quora ads: failed to check request, loading it normally" }, it)
                }
            }
        }
    }

    Logger.printInfo { "Quora ads hooks installed" }
}
