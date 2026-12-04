// Adapted from SysAdminDoc/HushPinterest (GPL-3.0): privacy/DisableAnalyticsPatch.kt
// + extensions/pinterest/.../privacy/Analytics.java.
// HushPinterest wraps each annotated telemetry upload at its call site, skips
// tagged analytics startup tasks, silences AppsFlyer's and Bugsnag's URL
// transports and refuses Google Engage calls. Runtime translation:
//  - the tagged startup scheduler is skipped by tag name (Analytics.TASKS);
//  - AppsFlyer/Bugsnag still call URL.openConnection, which answers a quiet local response;
//  - the Engage client's service read is nulled before its own null test refuses;
//  - Pinterest's own telemetry uploads (v3/callback/event etc.) leave through
//    Cronet's newUrlRequestBuilder, whose URL is rewritten to a loopback refusal.
package io.github.nexalloy.revanced.pinterest

import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.opcodeEnum
import org.luckypray.dexkit.DexAccessFlags
import org.luckypray.dexkit.query.enums.StringMatchType
import org.luckypray.dexkit.query.enums.UsingType
import org.luckypray.dexkit.query.matchers.FieldMatcher
import org.luckypray.dexkit.result.InstructionData

/** Startup tasks that only feed analytics or ad tracking. From Analytics.java's TASKS. */
internal val PINTEREST_ANALYTICS_TASKS = setOf(
    "TAG_APPSFLYER_INIT", "TAG_FIREBASE_ANALYTICS_INIT", "TAG_RUM_REPORTING",
    "TAG_LOG_LOCATION_PERMISSIONS", "TAG_LOG_DEVICE_PROFILE", "TAG_LOG_ENTRY_POINT",
    "TAG_SCHEDULE_SUBMIT_NETWORK_METRICS", "TAG_LANDING_SIGNALS_UPLOAD", "TAG_ADS_APP_INSTALL_LOG",
    "TAG_ADS_OPEN_MEASUREMENT_SDK_INIT",
)

/**
 * The unique tagged startup scheduler: the 0-param void method that reads its
 * tag enum field and fills a map of startup tasks. Verified in 14.45.0: q40.x4.c,
 * tag enum q40.v (TAG_APPSFLYER_INIT / TAG_FIREBASE_ANALYTICS_INIT fields).
 */
internal val pinterestAnalyticsTaskScheduler = findMethodDirect {
    val tagEnum = findField { matcher { name("TAG_APPSFLYER_INIT") } }
        .single().declaredClass
    findMethod { matcher {
        paramCount(0)
        returnType("void")
        addUsingField(FieldMatcher().apply { type(tagEnum.name, StringMatchType.Equals, false) }, UsingType.Read)
    } }.filter { scheduler ->
        // The scheduler owns a Runnable field and fills its task map; the tag
        // enum field it reads is the task it would schedule.
        scheduler.declaredClass!!.fields.any {
            it.typeName == "java.lang.Runnable" && (it.accessFlags and DexAccessFlags.STATIC) == 0
        } && (scheduler.instructions ?: emptyList()).any {
            it.methodRef?.declaredClassName == "java.util.Map" && it.methodRef?.name == "put"
        }
    }.single()
}

/** The Engage gateway refusal shape: a service field read, its null test, then Engage's unavailable exception. */
private fun analyticsEngageRefusal(ins: List<InstructionData>): Boolean {
    if (ins.size < 3) return false
    for (i in 0..ins.size - 3) {
        if (ins[i].opcodeEnum == Opcode.IGET_OBJECT && ins[i].fieldRef != null &&
            ins[i + 1].opcodeEnum == Opcode.IF_NEZ &&
            ins[i + 2].opcodeEnum == Opcode.NEW_INSTANCE &&
            ins[i + 2].classRef?.descriptor == "Lcom/google/android/engage/service/AppEngageException;") {
            return true
        }
    }
    return false
}

/**
 * The unique Google Engage service client's gateway: the client method that reads
 * the bound service and refuses with Engage's own exception when it is missing.
 * Verified in 14.45.0: ki.c.b(ki.b), service field ki.c.d.
 */
internal val pinterestAnalyticsEngageGateway = findMethodDirect {
    val client = findMethod { matcher {
        name("<clinit>")
        usingStrings("com.google.android.engage.BIND_APP_ENGAGE_SERVICE")
    } }.single().declaredClass!!
    findMethod { matcher {
        declaredClass(client.name)
        returnType("com.google.android.gms.tasks.Task")
    } }.filter { analyticsEngageRefusal(it.instructions ?: emptyList()) }.single()
}

/** The Engage service field read by [pinterestAnalyticsEngageGateway] before its null test. */
internal val pinterestAnalyticsEngageServiceField = findFieldDirect {
    val client = findMethod { matcher {
        name("<clinit>")
        usingStrings("com.google.android.engage.BIND_APP_ENGAGE_SERVICE")
    } }.single().declaredClass!!
    val gateway = findMethod { matcher {
        declaredClass(client.name)
        returnType("com.google.android.gms.tasks.Task")
    } }.filter { analyticsEngageRefusal(it.instructions ?: emptyList()) }.single()
    val ins = gateway.instructions ?: throw NoSuchElementException("Engage gateway has no code")
    for (i in 0..ins.size - 3) {
        val read = ins[i]
        val field = read.fieldRef
        if (read.opcodeEnum == Opcode.IGET_OBJECT && field != null &&
            ins[i + 1].opcodeEnum == Opcode.IF_NEZ &&
            ins[i + 2].opcodeEnum == Opcode.NEW_INSTANCE &&
            ins[i + 2].classRef?.descriptor == "Lcom/google/android/engage/service/AppEngageException;") {
            return@findFieldDirect field
        }
    }
    throw NoSuchElementException("Engage gateway reads no service field")
}

/**
 * Every non-abstract Cronet request-builder entry point for
 * newUrlRequestBuilder(String, Callback, Executor). All of Pinterest's first-party
 * API traffic, telemetry included, leaves through one of these. Verified in 14.45.0:
 * the abstract CronetEngine/ExperimentalCronetEngine declarations plus the engine
 * implementations CronetUrlRequestContext, pl3.g, pl3.x0 and pl3.x.
 */
internal val pinterestAnalyticsCronetBuilders = findMethodListDirect {
    findMethod { matcher {
        name("newUrlRequestBuilder")
        paramTypes("java.lang.String", "org.chromium.net.UrlRequest\$Callback", "java.util.concurrent.Executor")
    } }.filter { (it.accessFlags and DexAccessFlags.ABSTRACT) == 0 }
}
