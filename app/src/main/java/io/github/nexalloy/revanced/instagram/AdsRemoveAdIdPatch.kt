// Adapted from SysAdminDoc/HushGram (GPL-3.0):
// patches/src/main/kotlin/app/morphe/patches/instagram/misc/adid/RemoveAdIdPatch.kt.
//
// Runtime-hook port for NexAlloy. The build-time patch edited AndroidManifest.xml, taking out the
// AD_ID, ACCESS_ADSERVICES_AD_ID and ACCESS_ADSERVICES_ATTRIBUTION permission requests, so Google
// Play services answered Instagram's advertising-ID reads with a string of zeros and Android's ad
// services refused its one attribution registration. A runtime hook cannot change an installed
// app's manifest, so this port gets the same two effects at the sources Instagram reads them:
//
//  - the one ad-id reader Instagram runs (the method that reflectively asks
//    com.google.android.gms.ads.identifier.AdvertisingIdClient for getAdvertisingIdInfo, falls back
//    to talking to the GMS service itself, and also reads the Facebook app's attribution provider)
//    has its answer rewritten: the advertising-id string becomes the zeros GMS answers without the
//    permission, and limit tracking turns on. That covers every path the reader takes, not only the
//    reflection one the manifest change touched;
//  - Android's own MeasurementManager never registers a source or trigger while the patch is on,
//    which is what the attribution refusal amounted to.
package io.github.nexalloy.revanced.instagram

import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findFieldListDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.strings
import io.github.nexalloy.patch
import java.lang.reflect.Method
import org.luckypray.dexkit.DexAccessFlags
import org.luckypray.dexkit.result.FieldData

/**
 * Stops Instagram from reading your phone's advertising ID, which ad companies use to follow you
 * between apps, and from registering ad attribution with Android's ad services. Instagram reads
 * a string of zeros instead, and limit tracking is on.
 *
 * The build-time original worked by removing the manifest's permission requests and shipped in the
 * default selection with no switch; this port is a pure switch with no UI, on when the patch is
 * (fixed default). Its zeros answer and limit tracking are the fixed defaults GMS gives an app
 * without the AD_ID permission.
 */
val InstagramRemoveAdvertisingId = patch(
    name = "Remove the advertising ID",
    description = "Stops Instagram from reading your phone's advertising ID, which ad companies use to " +
        "follow you between apps. Instagram gets a string of zeros instead, and Android's ad " +
        "attribution registrations never run.",
    use = false,
) {
    // 1. The ad-id reader: rewrite whatever it answered.
    runCatching {
        val reader = ::removeAdIdReader.memberOrNull as? Method
        val fields = ::removeAdIdReaderFields.fieldList
        val idField = fields.firstOrNull { it.type == String::class.java }
        val limitField = fields.firstOrNull { it.type == Boolean::class.javaPrimitiveType }
        if (reader == null || idField == null || limitField == null) {
            Logger.printException { "NexAlloy IG remove ad id: reader or its fields not found, the id is read as before" }
            return@runCatching
        }
        idField.isAccessible = true
        limitField.isAccessible = true
        reader.hookMethod {
            after { param ->
                try {
                    val info = param.result ?: return@after
                    idField.set(info, AD_ID_ZEROS)
                    limitField.setBoolean(info, true)
                } catch (e: Exception) {
                    Logger.printException({ "NexAlloy IG remove ad id: rewriting the id failed" }, e)
                }
            }
        }
        Logger.printInfo { "NexAlloy IG remove ad id: the reader answers zeros with limit tracking on" }
    }.onFailure { Logger.printException { "NexAlloy IG remove ad id: reader half not installed" } }

    // 2. Android's own attribution: registrations never run. The framework class only exists from
    //    Android 12 on; without it there was nothing to register with anyway.
    runCatching {
        val manager = Class.forName(AD_ATTRIBUTION_MANAGER, false, classLoader)
        var hooked = 0
        for (method in manager.declaredMethods) {
            if (!method.name.startsWith("register")) continue
            method.isAccessible = true
            method.hookMethod { before { param -> param.result = null } }
            hooked++
        }
        if (hooked == 0) {
            Logger.printInfo { "NexAlloy IG remove ad id: ad services register nothing to hold back" }
        } else {
            Logger.printInfo { "NexAlloy IG remove ad id: holding back $hooked ad attribution registration(s)" }
        }
    }.onFailure {
        Logger.printInfo { "NexAlloy IG remove ad id: no ad services MeasurementManager on this Android, attribution half skipped" }
    }
}

/**
 * The zeros Google Play services answers an app that targets Android 13 or later without the AD_ID
 * permission — the fixed default this patch answers with. Limit tracking on is the other half of
 * that answer.
 */
private const val AD_ID_ZEROS = "00000000-0000-0000-0000-000000000000"

/** Android's own attribution manager, the framework class the manifest's removal refused. */
private const val AD_ATTRIBUTION_MANAGER = "android.adservices.measurement.MeasurementManager"

/**
 * Instagram's one ad-id reader: the only method that loads both the GMS advertising ID class's
 * name and the getter it asks for, taking a Context (X.C0pdN.A00 on 457.0.0.55.73). Every path it
 * takes — the reflective GMS call, its direct service fallback, the Facebook app's attribution
 * provider — ends in the one answer it hands back, which the hook rewrites.
 */
private val removeAdIdReader = findMethodDirect {
    findMethod {
        matcher {
            strings("com.google.android.gms.ads.identifier.AdvertisingIdClient", "getAdvertisingIdInfo")
        }
    }.filter { method ->
        method.paramTypes.size == 1 && method.paramTypes[0].descriptor == "Landroid/content/Context;" &&
            (method.accessFlags and DexAccessFlags.STATIC) != 0
    }.singleOrNull()
        ?: error("expected one ad id reader asking AdvertisingIdClient for getAdvertisingIdInfo")
}

/**
 * The reader's answer's own fields: the advertising-id string, stored right after the reader
 * reflectively looks up getId, and the limit-tracking flag, stored right after it looks up
 * isLimitAdTrackingEnabled (A01 and A03 of the answer on 457).
 */
private val removeAdIdReaderFields = findFieldListDirect {
    val reader = removeAdIdReader()
    val code = reader.instructions

    fun storedAfter(marker: String, want: String): FieldData? {
        val at = code.indexOfFirst { it.string == marker }
        if (at < 0) return null
        for (index in at + 1 until minOf(at + FIELD_WALK_LIMIT, code.size)) {
            val field = code[index].fieldRef ?: continue
            if (field.declaredClassName != reader.className) continue
            if (field.type.descriptor == want) return field
        }
        return null
    }

    val id = storedAfter("getId", "Ljava/lang/String;")
        ?: error("the ad id reader never keeps a string after looking up getId")
    val limit = storedAfter("isLimitAdTrackingEnabled", "Z")
        ?: error("the ad id reader never keeps a flag after looking up isLimitAdTrackingEnabled")
    listOf(id, limit)
}

/** How far past a reflected lookup the hook walks for the field the reader keeps it in. */
private const val FIELD_WALK_LIMIT = 120
