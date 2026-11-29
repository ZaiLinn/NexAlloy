package io.github.nexalloy.revanced.twitter.upsell

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.string

/**
 * The Home upgrade-button producer (12.46.1: com.x.home.tabbed.s.q), the suspend function
 * that starts the discounted Premium offer coroutine and emits the nullable Home upgrade
 * action. Its body is the only one reading the home nav offer feature switch.
 */
internal object XUpgradeProducerFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = { listOf("Lkotlin/coroutines/") },
    filters = listOf(string("subscriptions_upsells_premium_home_nav_offer_enabled")),
)
