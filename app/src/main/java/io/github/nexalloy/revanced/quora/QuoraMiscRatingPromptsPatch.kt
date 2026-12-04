// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/review/DisableRatingPromptsPatch.kt
package io.github.nexalloy.revanced.quora

import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.patch

/**
 * The handler for the web page's "request review" message, which launches the
 * Google Play review dialog. On Quora 3.2.47 this is RequestReviewFlow.setup$lambda$3;
 * the R8 synthetic wrapper with the same signature only forwards to it and does
 * not carry the string, so the fingerprint stays unique.
 */
internal object QuoraMiscLaunchReviewFlowFingerprint : Fingerprint(
    definingClass = "Lcom/quora/android/util/RequestReviewFlow;",
    returnType = "V",
    strings = listOf("ReviewInfo object is null when requesting review flow"),
)

/**
 * The upstream patch prepends return-void to the matched method; skipping the
 * handler means the page's REQUEST_REVIEW message launches nothing.
 */
val QuoraMiscDisableRatingPrompts = patch(
    name = "Disable rating prompts",
    description = "Stops the app from asking you to rate it on Google Play.",
) {
    val launchReviewFlow = QuoraMiscLaunchReviewFlowFingerprint.memberOrNull
    if (launchReviewFlow == null) {
        Logger.printInfo { "Quora Disable rating prompts: review flow handler not found, skipping" }
        return@patch
    }
    launchReviewFlow.hookMethod {
        before { param -> param.result = null }
    }
}
