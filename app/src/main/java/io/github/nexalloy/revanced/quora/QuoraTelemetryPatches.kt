// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/privacy/TelemetryPatches.kt
// and extensions/quora/src/main/java/app/jofslash/extension/quora/BlockTelemetryPatch.java
package io.github.nexalloy.revanced.quora

import android.content.Context
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import org.json.JSONObject

/**
 * Logging actions without a "log_" prefix. Every "log_*" action is blocked too,
 * such as log_reading_time, log_experiment and log_device_charging_status_changed.
 */
private val QUORA_TELEMETRY_ACTIONS = setOf(
    "bottombar_tab_press",
    "switcher_tab_press",
    "deep_link_logging",
    "product_monitor_log",
    "share_extension_logging",
    "share_log_package",
    "share_log_facebook",
    "mobile_api_e2e_perf",
)

/** True if the API call only reports usage data, so it can be dropped. */
private fun isQuoraTelemetry(data: JSONObject): Boolean {
    val action = data.optString("action", "")
    return action.startsWith("log_") || action in QUORA_TELEMETRY_ACTIONS
}

/**
 * Every call to Quora's /api/do_action_POST goes through QNetworkCalls.callApi.
 * The callers of logging calls don't wait for an answer, so the call is dropped
 * without calling the callback. The upstream patch hooks the two-argument
 * overload; the three-argument overload receives the same calls through
 * callApi$default, so this port hooks both.
 * Verified against Quora 3.2.47: callApi(QJSONObject, QApiCallback) and
 * callApi(QJSONObject, QApiCallback, boolean), both returning void.
 */
val QuoraTelemetryBlockAppTelemetry = patch(
    name = "Block app telemetry",
    description = "Stops the app from sending usage logs to Quora, such as reading time, " +
        "tab presses, experiments, app speed and errors.",
) {
    val callsClass = runCatching {
        classLoader.loadClass("com.quora.android.networking.QNetworkCalls")
    }.getOrElse {
        Logger.printInfo { "Quora Block app telemetry: QNetworkCalls not found, skipping" }
        return@patch
    }
    val jsonObjectClass = runCatching {
        classLoader.loadClass("com.quora.android.util.QJSONObject")
    }.getOrElse {
        Logger.printInfo { "Quora Block app telemetry: QJSONObject not found, skipping" }
        return@patch
    }
    val callbackClass = runCatching {
        classLoader.loadClass("com.quora.android.networking.QNetworkCalls\$QApiCallback")
    }.getOrElse {
        Logger.printInfo { "Quora Block app telemetry: QApiCallback not found, skipping" }
        return@patch
    }
    val callApiMethods = listOfNotNull(
        XposedHelpers.findMethodExactIfExists(callsClass, "callApi", jsonObjectClass, callbackClass),
        XposedHelpers.findMethodExactIfExists(
            callsClass, "callApi", jsonObjectClass, callbackClass, Boolean::class.javaPrimitiveType
        ),
    )
    if (callApiMethods.isEmpty()) {
        Logger.printInfo { "Quora Block app telemetry: callApi not found, skipping" }
        return@patch
    }
    callApiMethods.forEach { method ->
        method.hookMethod {
            before { param ->
                val data = param.args.firstOrNull() as? JSONObject ?: return@before
                if (isQuoraTelemetry(data)) param.result = null
            }
        }
    }
}

/**
 * Instead of scheduling the WorkManager jobs, cancels their unique work, which
 * also covers a job an unpatched install already scheduled, and skips the job
 * bodies in case a job still runs once before it is cancelled.
 * Verified against Quora 3.2.47: QChargingStatusWorker$Companion.scheduleChargingStatusLog
 * (Context), QHeartbeatWorker$Companion.scheduleHeartbeat(Context)/performHeartbeat(),
 * QChargingStatusWorkerKt.logChargingStatusChanged(Context); the unique names are the
 * workers' TAG fields ("QChargingStatusWorker", "QHeartbeatWorker").
 */
val QuoraTelemetryDisableTrackingJobs = patch(
    name = "Disable tracking jobs",
    description = "Stops the background jobs that tell Quora every hour whether your phone is charging " +
        "and every day whether notifications are on.",
) {
    fun cancelTrackingWork(context: Context?, tag: String) {
        if (context == null) return
        runCatching {
            val workManagerClass = classLoader.loadClass("androidx.work.WorkManager")
            val instance = workManagerClass
                .getMethod("getInstance", Context::class.java).invoke(null, context)
            instance.javaClass.getMethod("cancelUniqueWork", String::class.java).invoke(instance, tag)
        }.onFailure {
            Logger.printException({ "Quora Disable tracking jobs: failed to cancel $tag" }, it)
        }
    }

    val chargingTag = runCatching {
        classLoader.loadClass("com.quora.android.logging.QChargingStatusWorkerKt")
            .getDeclaredField("TAG").get(null) as String
    }.getOrDefault("QChargingStatusWorker")
    val heartbeatTag = runCatching {
        classLoader.loadClass("com.quora.android.networking.QHeartbeatWorker")
            .getDeclaredField("TAG").get(null) as String
    }.getOrDefault("QHeartbeatWorker")

    var hooks = 0
    runCatching {
        val companion = classLoader.loadClass("com.quora.android.logging.QChargingStatusWorker\$Companion")
        XposedHelpers.findMethodExactIfExists(companion, "scheduleChargingStatusLog", Context::class.java)
    }.getOrNull()?.let { method ->
        method.hookMethod {
            before { param ->
                cancelTrackingWork(param.args[0] as? Context, chargingTag)
                param.result = null
            }
        }
        hooks++
    }
    runCatching {
        val companion = classLoader.loadClass("com.quora.android.networking.QHeartbeatWorker\$Companion")
        XposedHelpers.findMethodExactIfExists(companion, "scheduleHeartbeat", Context::class.java)
    }.getOrNull()?.let { method ->
        method.hookMethod {
            before { param ->
                cancelTrackingWork(param.args[0] as? Context, heartbeatTag)
                param.result = null
            }
        }
        hooks++
    }
    // In case a job still runs once before it is cancelled.
    runCatching {
        val workerKt = classLoader.loadClass("com.quora.android.logging.QChargingStatusWorkerKt")
        XposedHelpers.findMethodExactIfExists(workerKt, "logChargingStatusChanged", Context::class.java)
    }.getOrNull()?.let { method ->
        method.hookMethod {
            before { param -> param.result = null }
        }
        hooks++
    }
    runCatching {
        val companion = classLoader.loadClass("com.quora.android.networking.QHeartbeatWorker\$Companion")
        XposedHelpers.findMethodExactIfExists(companion, "performHeartbeat")
    }.getOrNull()?.let { method ->
        method.hookMethod {
            before { param -> param.result = null }
        }
        hooks++
    }
    if (hooks == 0) {
        Logger.printInfo { "Quora Disable tracking jobs: no hook points found, skipping" }
        return@patch
    }
}
