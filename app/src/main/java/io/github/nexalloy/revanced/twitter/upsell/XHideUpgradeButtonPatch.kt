package io.github.nexalloy.revanced.twitter.upsell

import io.github.nexalloy.patch

/**
 * Suppresses the blue Upgrade button at the top of the Home timeline by completing the
 * producer with null, which is the value the Home action pipeline already treats as
 * "no action". The discount offer coroutine never starts.
 */
val XHideUpgradeButton = patch(
    name = "Hide upgrade button",
    description = "Removes the Premium upgrade button from the Home timeline header.",
) {
    XUpgradeProducerFingerprint.hookMethod {
        before {
            // The producer returns a nullable Home action; null means no upgrade action.
            it.result = null
        }
    }
}
