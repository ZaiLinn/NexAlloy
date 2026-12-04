// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/wikipedia/tracking/RemoveInstallIdPatch.kt
package io.github.nexalloy.revanced.wikipedia.tracking

import app.morphe.extension.shared.Logger
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import java.lang.reflect.Method

/** okhttp builders that can carry a named header; Request.Builder is the one the app uses. */
private fun PatchExecutor.findHeaderMethod(className: String): Method? = runCatching {
    classLoader.loadClass(className)
        .getDeclaredMethod("header", String::class.java, String::class.java)
}.onFailure {
    Logger.printInfo { "NexAlloy Wikipedia: $className.header not found: $it" }
}.getOrNull()

/**
 * The build patch removes the builder.header("X-WMF-UUID", uuid) call inside the merged
 * CommonHeaderRequestInterceptor.intercept method (found by the header name, because R8
 * merged the interceptor into another class). At runtime the same call is skipped while
 * intercept runs: okhttp's header(name, value) is hooked only for the duration of the
 * intercepted request, and returns the builder unchanged for the install ID header, which
 * leaves the header out of the request exactly like the removed call. User-Agent and every
 * other header are untouched.
 */
val RemoveInstallId = patch(
    name = "Don't send install ID",
    description = "Stops sending the app's permanent install ID (the X-WMF-UUID header) with every request " +
        "to Wikipedia, which lets all your reading and searching on this phone be linked together, " +
        "signed in or not. Block tracking doesn't cover it. Links to donate and to edit in the browser " +
        "still carry it, as they need it to come back to the app.",
) {
    val intercept = runCatching { CommonHeadersFingerprint.memberOrNull }.getOrNull()
    if (intercept == null) {
        Logger.printInfo { "NexAlloy Wikipedia: $INSTALL_ID_HEADER interceptor not found, skipping Don't send install ID" }
        return@patch
    }

    // okhttp3.Request.Builder.header(String, String) is the call the source patch removes;
    // Headers.Builder.header has the same shape and is covered as well.
    val headerCalls = listOf(
        findHeaderMethod("okhttp3.Request\$Builder"),
        findHeaderMethod("okhttp3.Headers\$Builder"),
    ).filterNotNull()
    if (headerCalls.isEmpty()) {
        Logger.printInfo { "NexAlloy Wikipedia: okhttp header(String, String) not found, skipping Don't send install ID" }
        return@patch
    }

    for (header in headerCalls) {
        intercept.hookMethod(
            scopedHook(header) {
                before { param ->
                    if (param.args[0] == INSTALL_ID_HEADER) {
                        param.result = param.thisObject
                    }
                }
            }
        )
    }
}
