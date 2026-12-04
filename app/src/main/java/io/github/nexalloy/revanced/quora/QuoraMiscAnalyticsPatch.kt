// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/analytics/DisableAnalyticsPatch.kt
package io.github.nexalloy.revanced.quora

import android.content.Context
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

/**
 * The upstream patch rewrites the manifest meta-data flags that the Firebase and
 * Facebook SDKs read while their startup ContentProviders initialize them. A
 * runtime hook runs after those providers, so instead this port flips the SDKs'
 * own collection switches as soon as the app hands out their instances, and turns
 * the Facebook event logging flags off directly.
 *
 * Verified against Quora 3.2.47: FirebaseAnalytics.getInstance(Context) +
 * setAnalyticsCollectionEnabled(boolean), FirebaseCrashlytics.getInstance() +
 * setCrashlyticsCollectionEnabled(Boolean/boolean), the Firebase Performance
 * Kotlin extensions getPerformance(Firebase) + setPerformanceCollectionEnabled,
 * and FacebookSdk.setAutoLogAppEventsEnabled/setAdvertiserIDCollectionEnabled(boolean).
 */
val QuoraMiscDisableAnalytics = patch(
    name = "Disable analytics",
    description = "Turns off Firebase Analytics, Crashlytics, Firebase Performance and Facebook app events, " +
        "and their advertising ID collection.",
) {
    var hooks = 0

    // Firebase Analytics.
    runCatching {
        val analyticsClass = classLoader.loadClass("com.google.firebase.analytics.FirebaseAnalytics")
        XposedHelpers.findMethodExactIfExists(analyticsClass, "getInstance", Context::class.java)
    }.getOrNull()?.let { getInstance ->
        getInstance.hookMethod {
            after { param ->
                runCatching {
                    XposedHelpers.callMethod(param.result, "setAnalyticsCollectionEnabled", false)
                }.onFailure {
                    Logger.printException({ "Quora Disable analytics: failed to disable analytics collection" }, it)
                }
            }
        }
        hooks++
    }

    // Crashlytics.
    runCatching {
        val crashlyticsClass = classLoader.loadClass("com.google.firebase.crashlytics.FirebaseCrashlytics")
        XposedHelpers.findMethodExactIfExists(crashlyticsClass, "getInstance")
    }.getOrNull()?.let { getInstance ->
        getInstance.hookMethod {
            after { param ->
                runCatching {
                    XposedHelpers.callMethod(param.result, "setCrashlyticsCollectionEnabled", false)
                }.onFailure {
                    Logger.printException({ "Quora Disable analytics: failed to disable crashlytics collection" }, it)
                }
            }
        }
        hooks++
    }

    // Firebase Performance: the app reaches it through the Kotlin extension property.
    listOf(
        "com.google.firebase.perf.ktx.PerformanceKt" to "com.google.firebase.ktx.Firebase",
        "com.google.firebase.perf.PerformanceKt" to "com.google.firebase.Firebase",
    ).forEach { (kotlinClass, receiverClass) ->
        runCatching {
            XposedHelpers.findMethodExactIfExists(
                classLoader.loadClass(kotlinClass),
                "getPerformance",
                classLoader.loadClass(receiverClass),
            )
        }.getOrNull()?.let { getPerformance ->
            getPerformance.hookMethod {
                after { param ->
                    runCatching {
                        XposedHelpers.callMethod(param.result, "setPerformanceCollectionEnabled", false)
                    }.onFailure {
                        Logger.printException(
                            { "Quora Disable analytics: failed to disable performance collection" }, it
                        )
                    }
                }
            }
            hooks++
        }
    }

    // Facebook app events. The upstream manifest flags AutoLogAppEventsEnabled and
    // AdvertiserIDCollectionEnabled map to these two switches, which the SDK keeps
    // in its own preferences and reads when it logs events.
    runCatching {
        val facebookSdk = classLoader.loadClass("com.facebook.FacebookSdk")
        facebookSdk.getMethod("setAutoLogAppEventsEnabled", Boolean::class.javaPrimitiveType).invoke(null, false)
        facebookSdk.getMethod("setAdvertiserIDCollectionEnabled", Boolean::class.javaPrimitiveType).invoke(null, false)
        hooks++
    }.onFailure {
        Logger.printException({ "Quora Disable analytics: failed to disable Facebook app events" }, it)
    }

    if (hooks == 0) {
        Logger.printInfo { "Quora Disable analytics: no hook points found, skipping" }
        return@patch
    }
}
