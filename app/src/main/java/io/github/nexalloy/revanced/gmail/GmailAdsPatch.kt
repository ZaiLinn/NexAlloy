package io.github.nexalloy.revanced.gmail

import de.robv.android.xposed.XC_MethodReplacement.returnConstant
import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

val GmailHideAds = patch(
    name = "Hide Sponsored ads",
    description = "Disable Promotions tab Sponsored ads and prevent loading stored or fetched ads.",
) {
    val getAllAds = ::gmailGetAllAds.method
    val immediateFuture = ::gmailImmediateFutureConstructor.constructor
    val statusMethods = ::gmailAdsStatusMethods.dexMethodList.map { it.toMethod() }

    for (statusMethod in statusMethods) {
        val disabledState = statusMethod.returnType.enumConstants?.firstOrNull {
            (it as? Enum<*>)?.name == "ADS_DISABLED_BY_SERVER"
        } ?: statusMethod.returnType.enumConstants?.firstOrNull()
            ?: error("Missing ad status enum constant on ${statusMethod.returnType.name}")

        statusMethod.hookMethod(returnConstant(disabledState))
    }

    getAllAds.hookMethod {
        before { param ->
            param.result = immediateFuture.newInstance(emptyList<Any>())
        }
    }

    XposedBridge.log("NexAlloy Gmail: Sponsored ad hooks installed (${statusMethods.size} status)")
}
