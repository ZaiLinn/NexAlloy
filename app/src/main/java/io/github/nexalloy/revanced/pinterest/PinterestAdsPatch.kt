package io.github.nexalloy.revanced.pinterest

import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.util.concurrent.atomic.AtomicInteger

val PinterestHideAds = patch(
    name = "Hide feed and search ads",
    description = "Remove promoted Pin rows from feed and search batches while preserving pagination. Adapted for Pinterest 14.45.0.",
) {
    // Resolve all required boundaries before installing any hooks.
    val promoted = ::pinterestIsPromoted.method.apply { isAccessible = true }
    val pinType = promoted.declaringClass
    val setter = ::pinterestFeedSetter.method
    val rebuilds = ::pinterestFeedRebuilds.dexMethodList.map { it.toMethod() }
    val constructor = ::pinterestDynamicFeedConstructor.constructor
    val models = setter.declaringClass.declaredFields.single { it.type == List::class.java }
        .apply { isAccessible = true }
    val changes = AtomicInteger()
    val errors = AtomicInteger()
    val isAd: (Any?) -> Boolean = { pin ->
        pinType.isInstance(pin) && promoted.invoke(pin) == true
    }
    fun guard(action: () -> Unit) {
        runCatching(action).onFailure {
            if (errors.incrementAndGet() <= 3) XposedBridge.log("NexAlloy Pinterest: ad filter kept original batch (${it.javaClass.simpleName})")
        }
    }
    fun removed(count: Int) {
        if (count > 0 && changes.incrementAndGet() <= 5) {
            XposedBridge.log("NexAlloy Pinterest: removed $count promoted rows")
        }
    }
    constructor.hookMethod {
        before { param -> guard {
            val rows = param.args[2] as? List<*> ?: return@guard
            val ids = param.args[3] as? List<*> ?: return@guard
            val (keptRows, keptIds) = filterPinterestRows(rows, ids, isAd)
            param.args[2] = keptRows
            param.args[3] = keptIds
            removed(rows.size - keptRows.size)
        } }
    }
    setter.hookMethod {
        before { param -> guard {
            val rows = param.args[0] as? List<*> ?: return@guard
            val kept = filterPinterestPins(rows, isAd)
            param.args[0] = kept
            removed(rows.size - kept.size)
        } }
    }
    // Rebuild the host's ID list and PinFeed deduplication set from the filtered
    // models, including direct edits and merges that bypass the list setter.
    for (method in rebuilds) method.hookMethod {
        before { param -> guard {
            val rows = models.get(param.thisObject) as? List<*> ?: return@guard
            val kept = filterPinterestPins(rows, isAd)
            if (kept !== rows) models.set(param.thisObject, kept)
            removed(rows.size - kept.size)
        } }
    }
    XposedBridge.log("NexAlloy Pinterest: feed/search ad hooks installed")
}
