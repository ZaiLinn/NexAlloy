package io.github.nexalloy.revanced.gmail

import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect

private const val LISTENABLE_FUTURE = "com.google.common.util.concurrent.ListenableFuture"

internal val gmailGetAllAds = findMethodDirect {
    findMethod {
        matcher {
            returnType(LISTENABLE_FUTURE)
            paramCount(0)
            usingStrings("AdsManagerImpl.getAllAds")
        }
    }.single()
}

internal val gmailFetchAdsSection = findMethodDirect {
    findMethod {
        matcher {
            returnType(LISTENABLE_FUTURE)
            paramCount(0)
            usingStrings("fetchAdsSection")
        }
    }.single()
}

internal val gmailImmediateFutureConstructor = findMethodDirect {
    gmailFetchAdsSection().invokes.filter {
        it.name == "<init>" && it.paramTypeNames == listOf("java.lang.Object")
    }.distinctBy { it.descriptor }.single()
}

internal val gmailAdsStatusMethods = findMethodListDirect {
    findMethod {
        matcher {
            paramCount(0)
            usingStrings(
                "btd/ads_enabled_by_user.count",
                "btd/ads_disabled_by_user.count",
                "btd/ads_enabled_unconditionally.count",
            )
        }
    }
}

/** Clearcut batch enable flag; Gmail 66177385: Lcswa;->f(Context)Z. */
internal val gmailTelemetryBatchingEnabled = findMethodDirect {
    findMethod {
        matcher {
            returnType("boolean")
            paramTypes("android.content.Context")
            usingStrings("45871118")
        }
    }.single()
}
