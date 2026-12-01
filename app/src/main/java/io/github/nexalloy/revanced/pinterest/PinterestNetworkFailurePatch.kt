package io.github.nexalloy.revanced.pinterest

import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Cronet legitimately has no UrlResponseInfo when TLS/connect fails before headers.
 * The shipped reCAPTCHA callback dereferences it for an unused URL before it can
 * resume its coroutine with the original failure. Preserve that failure completion.
 */
val PinterestNetworkFailureFix = patch(
    name = "Fix network failure callback",
    description = "Avoids a null-response exception while completing failed network requests.",
) {
    val failed = ::pinterestRecaptchaFailure.method
    val failureResult = ::pinterestRecaptchaFailureResult.method.apply { isAccessible = true }
    val callbackClass = failed.declaringClass
    val continuationType = callbackClass.declaredConstructors.single { it.parameterCount == 1 }
        .parameterTypes.single()
    val continuationField = callbackClass.declaredFields.single { it.type == continuationType }
        .apply { isAccessible = true }
    val resume = continuationType.getMethod("resumeWith", Any::class.java).apply { isAccessible = true }
    val reportedRecovery = AtomicBoolean(false)

    failed.hookMethod {
        before { param ->
            if (completePinterestMissingResponseFailure(param.args[1], param.args[2] as? Throwable) { error ->
                    val continuation = checkNotNull(continuationField.get(param.thisObject))
                    val originalFailure = checkNotNull(failureResult.invoke(null, error))
                    resume.invoke(continuation, originalFailure)
                }) {
                param.result = null
                if (reportedRecovery.compareAndSet(false, true)) {
                    XposedBridge.log("NexAlloy Pinterest: null-response callback completed with original network failure")
                }
            }
        }
    }
    XposedBridge.log("NexAlloy Pinterest: null-response network failure recovery installed")
}

internal fun completePinterestMissingResponseFailure(
    response: Any?,
    failure: Throwable?,
    completeFailure: (Throwable) -> Unit,
): Boolean {
    if (response != null || failure == null) return false
    completeFailure(failure)
    return true
}
