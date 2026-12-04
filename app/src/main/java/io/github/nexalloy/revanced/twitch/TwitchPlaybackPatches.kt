package io.github.nexalloy.revanced.twitch

import android.content.Context
import android.net.Uri
import android.view.View
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.text.NumberFormat

// Runtime ports of Lurk's Twitch 32.2.0 patches.
// https://github.com/jordanwoodson/lurk-morphe-patches/tree/3f41bdeabba5e86fbe285578bdfa2a077a08f546/patches/src/main/kotlin/io/github/jordanwoodson/patches/twitch
internal const val TWITCH_PACKAGE = "tv.twitch.android.app"

internal fun Context.isTwitch322(): Boolean =
    packageManager.getPackageInfo(packageName, 0).versionName == "32.2.0"

internal fun twitch322Patch(
    name: String,
    description: String,
    install: PatchExecutor.() -> Unit,
) = patch(name, description, use = false, prewarmDexKit = false) {
    if (appContext.isTwitch322()) install()
}

internal val TwitchBackgroundAudio = twitch322Patch(
    "Background audio", "Default to continuing audio in the background until a playback preference is saved.",
) {
    val preferences = classLoader.loadClass("nd1")
    classLoader.loadClass("kqz").getDeclaredMethod("f", String::class.java, String::class.java).hookMethod {
        before { param ->
            if (preferences.isInstance(param.thisObject) && param.args[0] == "background_audio_setting") {
                param.args[1] = "always"
            }
        }
        after { param ->
            if (!param.hasThrowable() && param.result == null && preferences.isInstance(param.thisObject) &&
                param.args[0] == "background_audio_setting"
            ) param.result = "always"
        }
    }
}

internal val TwitchDisableLowLatency = twitch322Patch(
    "Disable low latency", "Use standard latency for Twitch's IVS player.",
) {
    val ivs = classLoader.loadClass("com.amazonaws.ivs.player.CorePlayerImpl")
    val lowLatency = ivs.getDeclaredMethod("setLiveLowLatencyEnabled", Boolean::class.javaPrimitiveType)
    val loads = listOf(
        ivs.getDeclaredMethod("load", Uri::class.java, String::class.java),
        ivs.getDeclaredMethod("load", classLoader.loadClass("com.amazonaws.ivs.player.MediaPlayer\$LoadOptions")),
    )
    lowLatency.hookMethod {
        before { param -> param.args[0] = false }
    }
    for (load in loads) {
        load.hookMethod {
            before { param -> lowLatency.invoke(param.thisObject, false) }
        }
    }
}

internal val TwitchShowExactCounts = twitch322Patch(
    "Show exact counts", "Show full viewer and follower counts on native screens.",
) {
    classLoader.loadClass("tv.twitch.android.util.NumberFormatUtil")
        .getDeclaredMethod("a", Long::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).hookMethod {
            before { param -> param.result = NumberFormat.getIntegerInstance().format(param.args[0] as Long) }
        }
}

internal val TwitchHideMatureWarning = twitch322Patch(
    "Hide mature content warning", "Dismiss Twitch's native content-label prompt.",
) {
    classLoader.loadClass("kqo").getDeclaredMethod("p", String::class.java).hookMethod {
        before { param -> param.result = true }
    }
}

internal val TwitchDisableAutoplay = twitch322Patch(
    "Disable autoplay", "Default feed previews to Never and stop automatic recommendations in the native player.",
) {
    val preferences = classLoader.loadClass("nd1")
    val readPreference = classLoader.loadClass("kqz").getDeclaredMethod("f", String::class.java, String::class.java)
    val recommendation = classLoader.loadClass("cmw").getDeclaredMethod("invoke", Any::class.java)
    val pair = classLoader.loadClass("kotlin.Pair")
    val first = pair.getDeclaredField("a").apply { isAccessible = true }
    val automatic = classLoader.loadClass("ra2").getDeclaredField("c").get(null)
    val unit = classLoader.loadClass("mx50").getDeclaredField("a").get(null)
    val recommendationCard = classLoader.loadClass("sa2")
    val countdown = recommendationCard.getDeclaredMethod("w", classLoader.loadClass("mmw"))
    val cardModel = classLoader.loadClass("kmw")
    val cardView = recommendationCard.getDeclaredField("f").apply { isAccessible = true }
    val timer = recommendationCard.getDeclaredField("l").apply { isAccessible = true }
    val disposeTimer = timer.type.getMethod("dispose")
    val controls = listOf("autoplay_progress", "autoplay_time_remaining", "cancel_autoplay").map {
        appContext.resources.getIdentifier(it, "id", TWITCH_PACKAGE)
    }.filter { it != 0 }

    readPreference.hookMethod {
        before { param ->
            if (preferences.isInstance(param.thisObject) && param.args[0] == "autoplay_enabled") {
                param.args[1] = "never"
            }
        }
    }
    recommendation.hookMethod {
        before { param ->
            val event = param.args[0]
            if (pair.isInstance(event) && first.get(event) === automatic) param.result = unit
        }
    }
    countdown.hookMethod {
        after { param ->
            if (param.hasThrowable() || !cardModel.isInstance(param.args[0])) return@after
            timer.get(param.thisObject)?.let { disposeTimer.invoke(it) }
            val view = cardView.get(param.thisObject) as View
            for (id in controls) view.findViewById<View>(id)?.visibility = View.GONE
        }
    }
}
