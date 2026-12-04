// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/privacy/PrivacyPatches.kt
package io.github.nexalloy.revanced.quora

import android.app.Activity
import android.webkit.WebView
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XC_MethodReplacement.returnConstant
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

/**
 * onPostExecute only sends the advertising ID and Android ID when the
 * AsyncTask result is not null, so returning null drops the report.
 * Verified against Quora 3.2.47: AdvertisingIDTask.doInBackground(Void[]): QJSONObject
 * (the extra doInBackground2 is the R8 synthetic overload kept in the dex).
 */
val QuoraPrivacyBlockAdvertisingId = patch(
    name = "Block advertising ID",
    description = "Stops the app from sending your advertising ID and Android ID to Quora.",
) {
    val taskClass = runCatching {
        classLoader.loadClass("com.quora.android.util.AdvertisingIDTask")
    }.getOrElse {
        Logger.printInfo { "Quora Block advertising ID: AdvertisingIDTask not found, skipping" }
        return@patch
    }
    val doInBackground = listOf("doInBackground", "doInBackground2").mapNotNull { name ->
        XposedHelpers.findMethodExactIfExists(taskClass, name, Array<Void>::class.java)
    }
    if (doInBackground.isEmpty()) {
        Logger.printInfo { "Quora Block advertising ID: doInBackground not found, skipping" }
        return@patch
    }
    doInBackground.forEach { it.hookMethod(returnConstant(null)) }
}

/**
 * Both methods only hand the clipboard to the page; returning an empty string
 * leaves pasting with the keyboard alone.
 * Verified against Quora 3.2.47: ClipboardUtil.getClipboardData/getClipboardText(Activity): String.
 */
val QuoraPrivacyBlockClipboardReading = patch(
    name = "Block clipboard reading",
    description = "Stops Quora's pages from reading what you copied. Pasting with the keyboard still works.",
) {
    val clipboardClass = runCatching {
        classLoader.loadClass("com.quora.android.util.ClipboardUtil")
    }.getOrElse {
        Logger.printInfo { "Quora Block clipboard reading: ClipboardUtil not found, skipping" }
        return@patch
    }
    val getClipboard = listOf("getClipboardData", "getClipboardText").mapNotNull { name ->
        XposedHelpers.findMethodExactIfExists(clipboardClass, name, Activity::class.java)
    }
    if (getClipboard.isEmpty()) {
        Logger.printInfo { "Quora Block clipboard reading: clipboard methods not found, skipping" }
        return@patch
    }
    getClipboard.forEach { it.hookMethod(returnConstant("")) }
}

/**
 * The upstream build-time patch rewrites the argument of the two
 * WebView.setWebContentsDebuggingEnabled call sites (QWebView's page loader and
 * QWebViewMessageHandler's setNativeDebuggable message). A runtime hook cannot
 * rewrite a register, so this port instead forces the framework method itself to
 * false inside the Quora process, which covers every call site, including new ones.
 */
val QuoraPrivacyDisableWebViewDebugging = patch(
    name = "Disable WebView debugging",
    description = "Stops the app from letting a connected computer inspect its pages, " +
        "which would show your account's cookies.",
) {
    val webViewClass = runCatching {
        classLoader.loadClass("android.webkit.WebView")
    }.getOrElse {
        Logger.printInfo { "Quora Disable WebView debugging: WebView not found, skipping" }
        return@patch
    }
    val setDebugging = XposedHelpers.findMethodExactIfExists(
        webViewClass, "setWebContentsDebuggingEnabled", Boolean::class.javaPrimitiveType
    )
    if (setDebugging == null) {
        Logger.printInfo { "Quora Disable WebView debugging: setWebContentsDebuggingEnabled not found, skipping" }
        return@patch
    }
    setDebugging.hookMethod {
        before { param -> param.args[0] = false }
    }
}
