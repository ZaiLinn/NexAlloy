// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/update/DisableUpdatePromptsPatch.kt
// and extensions/quora/src/main/java/app/jofslash/extension/quora/HideContentPatch.java (hideUpdateCard)
package io.github.nexalloy.revanced.quora

import android.webkit.WebView
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XC_MethodReplacement.returnConstant
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

/**
 * The feed's "Update Available" card has no stable class, so it is found by its
 * title and its Download Update button and hidden with its wrapper. It runs again,
 * at most every 300 ms, whenever the page changes, and only once per document.
 */
private val QUORA_HIDE_UPDATE_CARD_SCRIPT = """
(function(){
if(window.__nexalloyUpdateCard)return;window.__nexalloyUpdateCard=1;
function run(){var t=[].slice.call(document.querySelectorAll('div,span')).filter(function(e){return !e.children.length&&(e.textContent||'').trim()==='Update Available';});t.forEach(function(e){for(var p=e.parentElement;p&&p!==document.body;p=p.parentElement){if(/Download Update/.test(p.textContent||'')){if(p.getBoundingClientRect().height<600){p.setAttribute('data-nexalloy-hidden','');p.style.setProperty('display','none','important');}return;}}});}
run();var pending=false;new MutationObserver(function(){if(pending)return;pending=true;setTimeout(function(){pending=false;run();},300);}).observe(document.documentElement,{childList:true,subtree:true});
})();
""".filterNot { it == '\n' }

/**
 * Always reports UpdateAvailability.UPDATE_NOT_AVAILABLE (1) from
 * QUpdateAppMessageHandler.handleAppUpdateInfo, so the Google Play update flow
 * never starts, and hides the feed's own update card on every loaded page.
 * Verified against Quora 3.2.47: handleAppUpdateInfo(AppUpdateInfo, boolean): int
 * and QWebViewClient.onPageFinished(WebView, String).
 */
val QuoraMiscDisableUpdatePrompts = patch(
    name = "Disable update prompts",
    description = "Stops the app from showing the Google Play update screen and the feed's update card.",
) {
    var hooks = 0

    runCatching {
        val handlerClass = classLoader.loadClass("com.quora.android.messages.QUpdateAppMessageHandler")
        val appUpdateInfoClass = classLoader.loadClass("com.google.android.play.core.appupdate.AppUpdateInfo")
        XposedHelpers.findMethodExactIfExists(
            handlerClass, "handleAppUpdateInfo", appUpdateInfoClass, Boolean::class.javaPrimitiveType
        )
    }.getOrNull()?.let { method ->
        method.hookMethod(returnConstant(1))
        hooks++
    }

    runCatching {
        val clientClass = classLoader.loadClass("com.quora.android.fragments.qwvf.QWebViewClient")
        XposedHelpers.findMethodExactIfExists(
            clientClass, "onPageFinished", WebView::class.java, String::class.java
        )
    }.getOrNull()?.let { method ->
        method.hookMethod {
            after { param ->
                val webView = param.args[0] as? WebView ?: return@after
                runCatching { webView.evaluateJavascript(QUORA_HIDE_UPDATE_CARD_SCRIPT, null) }
                    .onFailure {
                        Logger.printException({ "Quora Disable update prompts: failed to hide the update card" }, it)
                    }
            }
        }
        hooks++
    }

    if (hooks == 0) {
        Logger.printInfo { "Quora Disable update prompts: no hook points found, skipping" }
        return@patch
    }
}
