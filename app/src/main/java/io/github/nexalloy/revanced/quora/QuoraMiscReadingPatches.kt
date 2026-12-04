// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/reading/ReadingPatches.kt
// (Keep screen on, AMOLED dark mode) and extensions/quora/src/main/java/app/jofslash/extension/quora/ReadingPatch.java
package io.github.nexalloy.revanced.quora

import android.content.res.Configuration
import android.webkit.WebView
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

private const val QUORA_DARK = "body.q-color-mode--dark"

/**
 * Adds the stylesheet once per document; it also applies to content Quora loads
 * later. The WebView's own background is painted black as well, because it shows
 * before the page paints.
 */
private val QUORA_AMOLED_SCRIPT = """
(function(){
if(document.getElementById('nexalloy-amoled'))return;
var s=document.createElement('style');
s.id='nexalloy-amoled';
s.textContent='html:has($QUORA_DARK),$QUORA_DARK,$QUORA_DARK #root,$QUORA_DARK [class*="qu-bg--raised"],$QUORA_DARK [class*="qu-bg--base"],$QUORA_DARK [class*="qu-bg--gray_ultralight"],$QUORA_DARK [class*="qu-bg--white"]{background-color:#000 !important;}';
(document.head||document.documentElement).appendChild(s);
})();
""".filterNot { it == '\n' }

private fun isQuoraNightMode(webView: WebView): Boolean {
    val mode = webView.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return mode == Configuration.UI_MODE_NIGHT_YES
}

/**
 * Injection point: start of QWebViewClient.onPageFinished, which runs on the main
 * thread, so it is safe to touch the WebView after the original method.
 * Verified against Quora 3.2.47: onPageFinished(WebView, String): void.
 */
val QuoraMiscKeepScreenOn = patch(
    name = "Keep screen on",
    description = "Keeps the screen from turning off while a page is open.",
) {
    val onPageFinished = runCatching {
        val clientClass = classLoader.loadClass("com.quora.android.fragments.qwvf.QWebViewClient")
        XposedHelpers.findMethodExactIfExists(
            clientClass, "onPageFinished", WebView::class.java, String::class.java
        )
    }.getOrNull()
    if (onPageFinished == null) {
        Logger.printInfo { "Quora Keep screen on: onPageFinished not found, skipping" }
        return@patch
    }
    onPageFinished.hookMethod {
        after { param ->
            val webView = param.args[0] as? WebView ?: return@after
            runCatching { webView.setKeepScreenOn(true) }
                .onFailure {
                    Logger.printException({ "Quora Keep screen on: failed to keep the screen on" }, it)
                }
        }
    }
}

/**
 * Only applies while Quora's dark theme is on, exactly like the upstream page patch.
 * Injection point: start of QWebViewClient.onPageFinished.
 */
val QuoraMiscAmoledDark = patch(
    name = "AMOLED dark mode",
    description = "Uses a pure black background when Quora's dark theme is on.",
) {
    val onPageFinished = runCatching {
        val clientClass = classLoader.loadClass("com.quora.android.fragments.qwvf.QWebViewClient")
        XposedHelpers.findMethodExactIfExists(
            clientClass, "onPageFinished", WebView::class.java, String::class.java
        )
    }.getOrNull()
    if (onPageFinished == null) {
        Logger.printInfo { "Quora AMOLED dark: onPageFinished not found, skipping" }
        return@patch
    }
    onPageFinished.hookMethod {
        after { param ->
            val webView = param.args[0] as? WebView ?: return@after
            runCatching {
                // The WebView shows its own background before the page paints.
                if (isQuoraNightMode(webView)) webView.setBackgroundColor(0xFF000000.toInt())
                webView.evaluateJavascript(QUORA_AMOLED_SCRIPT, null)
            }.onFailure {
                Logger.printException({ "Quora AMOLED dark: failed to apply" }, it)
            }
        }
    }
}
