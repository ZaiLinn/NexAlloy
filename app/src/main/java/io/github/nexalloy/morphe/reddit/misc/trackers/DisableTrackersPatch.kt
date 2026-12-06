/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5576
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.misc.trackers

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import app.morphe.extension.shared.Logger
import io.github.nexalloy.HookDsl
import io.github.nexalloy.IScopedHookCallback
import io.github.nexalloy.callMethod
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook

/**
 * Manifest flags that turn off Firebase data collection.
 */
private val firebaseManifestFlags = mapOf(
    // The app turns Analytics collection on at runtime, which overrides
    // firebase_analytics_collection_enabled but not this flag.
    "firebase_analytics_collection_deactivated" to true,
    "firebase_analytics_collection_enabled" to false,
    "google_analytics_adid_collection_enabled" to false,
    "firebase_crashlytics_collection_enabled" to false,
    "firebase_sessions_enabled" to false,
)

private fun applyFirebaseFlags(metaData: Bundle) {
    firebaseManifestFlags.forEach { (name, value) ->
        metaData.putBoolean(name, value)
    }
}

internal val DisableTrackers = patch(
    name = "Disable trackers",
    description = "Disables the AppsFlyer attribution SDK and Firebase Analytics, Crashlytics and Sessions data collection.",
) {
    // Stop the AppsFlyer SDK instead of initializing it, as the app does for users that
    // opt out of tracking. A stopped SDK sends nothing, even when the app starts it later.
    runCatching {
        val initCaller = AppsFlyerInitFingerprint.method
        // The call site references the abstract AppsFlyerLib.init, which Xposed cannot hook.
        val initMethods = ::appsFlyerInitMethods.dexMethodList.map { it.toMethod() }
        if (initMethods.isEmpty()) error("No concrete AppsFlyerLib.init implementation found")
        val block: HookDsl<IScopedHookCallback>.() -> Unit = {
            before {
                if (innerDepth != 0) return@before
                val context = it.args.firstOrNull { arg -> arg is Context } as? Context
                val instance = it.thisObject
                if (instance != null && context != null) {
                    runCatching { instance.callMethod("stop", true, context) }
                        .onFailure { ex -> Logger.printException({ "AppsFlyer stop failure" }, ex) }
                }
                it.result = instance
            }
        }
        initCaller.hookMethod(scopedHook(*initMethods.map { it to block }.toTypedArray()))
    }.onFailure { ex ->
        Logger.printException({ "AppsFlyer hook not installed" }, ex)
    }

    // Override Firebase manifest meta-data flags at runtime.
    val targetPackage = appContext.packageName
    appContext.applicationInfo.metaData?.let(::applyFirebaseFlags)

    val pmClass = appContext.packageManager.javaClass
    runCatching {
        pmClass.getMethod("getApplicationInfo", String::class.java, Int::class.javaPrimitiveType).hookMethod {
            after {
                if (it.hasThrowable() || it.args[0] != targetPackage) return@after
                val flags = it.args[1] as? Int ?: return@after
                if ((flags and PackageManager.GET_META_DATA) == 0) return@after
                val info = it.result as? ApplicationInfo ?: return@after
                val metaData = info.metaData ?: Bundle().also { bundle -> info.metaData = bundle }
                applyFirebaseFlags(metaData)
            }
        }
    }.onFailure { ex ->
        Logger.printException({ "PackageManager.getApplicationInfo(String, int) hook failure" }, ex)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching {
            pmClass.getMethod(
                "getApplicationInfo",
                String::class.java,
                PackageManager.ApplicationInfoFlags::class.java,
            ).hookMethod {
                after {
                    if (it.hasThrowable() || it.args[0] != targetPackage) return@after
                    val flagsObj = it.args[1] as? PackageManager.ApplicationInfoFlags ?: return@after
                    if ((flagsObj.value and PackageManager.GET_META_DATA.toLong()) == 0L) return@after
                    val info = it.result as? ApplicationInfo ?: return@after
                    val metaData = info.metaData ?: Bundle().also { bundle -> info.metaData = bundle }
                    applyFirebaseFlags(metaData)
                }
            }
        }.onFailure { ex ->
            Logger.printException({ "PackageManager.getApplicationInfo(String, ApplicationInfoFlags) hook failure" }, ex)
        }
    }
}
