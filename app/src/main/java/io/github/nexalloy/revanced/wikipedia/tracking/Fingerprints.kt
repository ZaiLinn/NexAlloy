// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/wikipedia/tracking/RemoveInstallIdPatch.kt and BlockTrackingPatch.kt
package io.github.nexalloy.revanced.wikipedia.tracking

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.findMethodListDirect

/** The header name that carries the app's permanent install ID. */
internal const val INSTALL_ID_HEADER = "X-WMF-UUID"

/**
 * CommonHeaderRequestInterceptor.intercept adds the User-Agent and the install ID header to
 * every request the app makes, the article pages in the WebView included. R8 merged the
 * interceptor into another class, so its method is found by the header name — the same
 * anchor the source patch uses.
 */
internal object CommonHeadersFingerprint : Fingerprint(
    strings = listOf(INSTALL_ID_HEADER),
)

private val requestHeaderSignatures = setOf(
    "Lretrofit2/Retrofit;->header(Ljava/lang/String;Ljava/lang/String;)V",
    "Lokhttp3/Request\$Builder;->header(Ljava/lang/String;Ljava/lang/String;)Lokhttp3/Request\$Builder;",
    "Lokhttp3/Headers\$Builder;->header(Ljava/lang/String;Ljava/lang/String;)Lokhttp3/Headers\$Builder;",
)

/** R8 merged the request builder into Retrofit on 50619. Check what the interceptor calls. */
internal val wikipediaHeaderCalls = findMethodListDirect {
    CommonHeadersFingerprint.run().invokes
        .filter { it.descriptor in requestHeaderSignatures }
        .distinctBy { it.descriptor }
}

/**
 * Test Kitchen (Wikimedia's metrics client) builds every interaction event in one method,
 * which drops the event with this log line when there is no stream config. R8 merges the
 * Test Kitchen classes into unrelated ones, so the method is found by the string.
 */
internal object TestKitchenSubmitInteractionFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("No stream config exists for this stream, the event is ignored and dropped."),
)
