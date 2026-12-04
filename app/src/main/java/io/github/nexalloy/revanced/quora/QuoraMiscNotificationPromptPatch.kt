// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/quora/notifications/DisableNotificationPromptPatch.kt
// and extensions/quora/src/main/java/app/jofslash/extension/quora/NativeTweaksPatch.java
package io.github.nexalloy.revanced.quora

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XposedHelpers
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.StringComparisonType
import io.github.nexalloy.morphe.string
import io.github.nexalloy.patch
import org.json.JSONObject

/**
 * The handler Quora's pages call to ask for the notification permission. On
 * Quora 3.2.47 this is QWebViewMessageHandler.registerCallbacks$lambda$31, the
 * REGISTER_FOR_PUSH_NOTIFICATIONS handler; the lambda number is build-specific,
 * so it is resolved by its POST_NOTIFICATIONS string instead.
 */
internal object QuoraMiscRequestNotificationPermissionFingerprint : Fingerprint(
    definingClass = "Lcom/quora/android/messages/QWebViewMessageHandler;",
    returnType = "V",
    parameters = listOf(
        "Lorg/json/JSONObject;",
        "Lcom/quora/android/fragments/qwvf/QWebViewController;",
    ),
    strings = listOf(string("android.permission.POST_NOTIFICATIONS", StringComparisonType.CONTAINS)),
)

/**
 * Drops the page's own "Let Quora send you notifications?" alert (a SHOW_ALERT
 * message whose title mentions notifications) and, when the Android 13+ system
 * permission is not granted yet, skips the system prompt and answers the page's
 * callback with { success: false }, as if the user declined.
 * Verified against Quora 3.2.47: QMessageBroadcaster.handle(MessageDict, JSONObject,
 * QWebViewController) and the permission handler above, which calls
 * QWebViewController.invokeJavaScriptCallback(String, JSONObject).
 */
val QuoraMiscDisableNotificationPrompt = patch(
    name = "Disable notification prompt",
    description = "Stops the app from asking to show notifications, both its own prompt and Android's. " +
        "You can still turn notifications on in Android's settings.",
) {
    var hooks = 0

    // The page's own alert comes before the system permission prompt.
    runCatching {
        val broadcasterClass = classLoader.loadClass("com.quora.android.messages.QMessageBroadcaster")
        val messageDictClass = classLoader.loadClass("com.quora.android.messages.MessageDict")
        val controllerClass = classLoader.loadClass("com.quora.android.fragments.qwvf.QWebViewController")
        XposedHelpers.findMethodExactIfExists(
            broadcasterClass, "handle", messageDictClass, JSONObject::class.java, controllerClass
        )
    }.getOrNull()?.let { handle ->
        handle.hookMethod {
            before { param ->
                val message = param.args[0]
                val data = param.args[1] as? JSONObject ?: return@before
                if (message is Enum<*> && message.name == "SHOW_ALERT" &&
                    (data.optString("title", "") + " " + data.optString("message", ""))
                        .lowercase().contains("notification")
                ) {
                    param.result = null
                }
            }
        }
        hooks++
    }

    // Android's own permission prompt.
    val requestPermission = QuoraMiscRequestNotificationPermissionFingerprint.memberOrNull
    if (requestPermission != null) {
        requestPermission.hookMethod {
            before { param ->
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@before
                val data = param.args[0] as? JSONObject ?: return@before
                val controller = param.args[1] ?: return@before
                val context = runCatching {
                    XposedHelpers.callMethod(controller, "getActivity") as? Context
                }.getOrNull() ?: return@before
                if (context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    return@before
                }
                val callbackId = data.optString("callbackId")
                val result = JSONObject().put("success", false)
                runCatching {
                    XposedHelpers.callMethod(controller, "invokeJavaScriptCallback", callbackId, result)
                }.onFailure {
                    Logger.printException(
                        { "Quora Disable notification prompt: failed to answer the callback" }, it
                    )
                }
                param.result = null
            }
        }
        hooks++
    } else {
        Logger.printInfo { "Quora Disable notification prompt: permission handler not found" }
    }

    if (hooks == 0) {
        Logger.printInfo { "Quora Disable notification prompt: no hook points found, skipping" }
        return@patch
    }
}
