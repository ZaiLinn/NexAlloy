package io.github.nexalloy.revanced.pinterest

import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect

internal const val PINTEREST_FEED = "com.pinterest.legacy.feeds.Feed"
internal const val PINTEREST_DYNAMIC_FEED = "com.pinterest.legacy.feeds.DynamicFeed"

// Follow the readable presenter's promoted-pin diagnostic to the model getter.
// Never use rx.I0 or a parsed-bitset index: neither identifies is_promoted.
internal val pinterestIsPromoted = findMethodDirect {
    val diagnostic = findMethod { matcher {
        declaredClass("com.pinterest.feature.pin.closeup.presenter.OrganicPinCloseupPresenter")
        usingStrings("pin_is_promoted")
        paramCount(1)
        returnType("void")
    } }.single()
    val pin = diagnostic.paramTypeNames.single()
    diagnostic.invokes.filter {
        it.className == pin && it.paramTypeNames.isEmpty() && it.returnTypeName == "java.lang.Boolean"
    }.distinctBy { it.descriptor }.single()
}

internal val pinterestFeedSetter = findMethodDirect {
    findMethod { matcher {
        declaredClass(PINTEREST_FEED)
        paramTypes("java.util.List")
        returnType("void")
    } }.single()
}

internal val pinterestFeedRebuilds = findMethodListDirect {
    val rebuild = pinterestFeedSetter().invokes.single {
        it.className == PINTEREST_FEED && it.paramTypeNames.isEmpty() && it.returnTypeName == "void"
    }
    listOf(PINTEREST_FEED, "com.pinterest.legacy.feeds.PinFeed").map { owner ->
        findMethod { matcher {
            declaredClass(owner); name(rebuild.name); paramCount(0); returnType("void")
        } }.single()
    }
}

internal val pinterestDynamicFeedConstructor = findMethodDirect {
    findMethod { matcher {
        declaredClass(PINTEREST_DYNAMIC_FEED)
        name("<init>")
        paramTypes("java.lang.String", "java.lang.String", "java.util.List", "java.util.List")
    } }.single()
}

// The callback is obfuscated, so bind the failure signature, package and its
// unused URL read followed by the original coroutine failure completion.
internal val pinterestRecaptchaFailure = findMethodDirect {
    findMethod { matcher {
        declaredClass {
            className("com.google.android.recaptcha.internal.", org.luckypray.dexkit.query.enums.StringMatchType.StartsWith)
        }
        name("onFailed")
        paramTypes("org.chromium.net.UrlRequest", "org.chromium.net.UrlResponseInfo", "org.chromium.net.CronetException")
        returnType("void")
    } }.filter { method ->
        method.invokes.any {
            it.className == "org.chromium.net.UrlResponseInfo" && it.name == "getUrl" && it.paramTypeNames.isEmpty()
        } && method.invokes.any {
            it.name == "resumeWith" && it.paramTypeNames == listOf("java.lang.Object")
        } && method.invokes.count { it.paramTypeNames == listOf("java.lang.Throwable") } == 1
    }.single()
}

internal val pinterestRecaptchaFailureResult = findMethodDirect {
    pinterestRecaptchaFailure().invokes.single {
        it.paramTypeNames == listOf("java.lang.Throwable")
    }
}
