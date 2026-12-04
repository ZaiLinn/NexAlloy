// Adapted from SysAdminDoc/HushPinterest (GPL-3.0):
// extensions/pinterest/src/main/java/app/hushpinterest/extension/pinterest/ads/ModelFields.java,
// ads/FeedFilter.java, ads/PinWords.java (isPin) and ads/YourPins.java.
//
// Shared runtime support for the three ported feed patches (AI-labeled pins, shopping pins,
// video pins). The donor injects FeedFilter.filter into its list holders at build time and
// judges each model by the JSON names its Gson annotations carry; the annotation's own class
// is obfuscated every build, so it is recognized by shape (one String value()). NexAlloy runs
// the same judgement at its own feed boundaries, in the exact shape of PinterestAdsPatch.kt
// (PinterestHideAds): Feed's list setter, DynamicFeed's constructor and the Feed/PinFeed
// rebuilds, reusing filterPinterestRows/filterPinterestPins and the existing fingerprints.
// A pin the viewer owns keeps its place for every non-ad family (donor YourPins, #49).
package io.github.nexalloy.revanced.pinterest

import android.content.Context
import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Model class -> its fields by JSON name, computed once per class (donor ModelFields.of). */
private val modelFieldCache = ConcurrentHashMap<Class<*>, Map<String, Field>>()

/** Annotation class -> its String value() reader, cached across model scans. */
private val annotationValueCache = ConcurrentHashMap<Class<*>, Method>()

/**
 * Every non-static field of [type] and its superclasses by the JSON name its Gson annotation
 * carries; empty when none has one. Subclasses win over superclasses. Never throws: a field the
 * runtime won't open is one this reader can't use, and the rest still work.
 */
internal fun pinterestModelFields(type: Class<*>): Map<String, Field> = modelFieldCache.getOrPut(type) {
    val found = HashMap<String, Field>()
    var at: Class<*>? = type
    while (at != null && at != Any::class.java) {
        val current = at
        for (field in current.declaredFields) {
            if (Modifier.isStatic(field.modifiers)) continue
            val name = pinterestJsonName(field) ?: continue
            if (name in found) continue
            if (runCatching { field.isAccessible = true }.isFailure) continue
            found[name] = field
        }
        at = current.superclass
    }
    Collections.unmodifiableMap(found)
}

/** The JSON name on [field]'s Gson annotation, or null when it has none (donor ModelFields.jsonName). */
private fun pinterestJsonName(field: Field): String? {
    for (annotation in field.declaredAnnotations) {
        val kind = annotation.javaClass
        val reader = annotationValueCache[kind]
            ?: runCatching { kind.getDeclaredMethod("value") }.getOrNull()
                ?.takeIf { it.returnType == String::class.java }
                ?.also { annotationValueCache[kind] = it }
            ?: continue
        val name = runCatching { reader.invoke(annotation) }.getOrNull() as? String ?: continue
        if (name.isNotEmpty()) return name
    }
    return null
}

/** [model]'s field named [json], or null when it has none. Never throws. */
internal fun pinterestField(fields: Map<String, Field>, model: Any?, json: String): Any? =
    runCatching { fields[json]?.get(model) }.getOrNull()

/** True when [model]'s field named [json] holds Boolean true. */
internal fun pinterestFieldIsTrue(fields: Map<String, Field>, model: Any?, json: String): Boolean =
    pinterestField(fields, model, json) == true

/** True when [model]'s field named [json] holds a string with any text in it. */
internal fun pinterestFieldHasText(fields: Map<String, Field>, model: Any?, json: String): Boolean =
    (pinterestField(fields, model, json) as? String)?.let { it.trim().isNotEmpty() } == true

/** True when [model]'s field named [json] holds anything at all. */
internal fun pinterestFieldIsSet(fields: Map<String, Field>, model: Any?, json: String): Boolean =
    pinterestField(fields, model, json) != null

/** True when [model]'s field named [json] holds a list with at least one entry. */
internal fun pinterestFieldHasEntries(fields: Map<String, Field>, model: Any?, json: String): Boolean =
    (pinterestField(fields, model, json) as? List<*>)?.isNotEmpty() == true

/** Only the pin model carries a grid title (donor PinWords.isPin). */
internal fun pinterestIsPin(fields: Map<String, Field>) = "grid_title" in fields

/**
 * The signed-in account's id Pinterest keeps, or null when there's none or it can't be read;
 * never throws. Read again for each filtered batch, so a switch to another account is followed
 * (donor YourPins.viewer).
 */
internal fun pinterestViewerId(context: Context): String? = runCatching {
    context.getSharedPreferences("pinterest", Context.MODE_PRIVATE).all["PREF_MY_ID"] as? String
}.getOrNull()?.takeIf { it.isNotBlank() }

/** The id of [user]'s model, or null when it has none (donor YourPins.isViewer). */
private fun pinterestModelId(user: Any?): String? =
    if (user == null) null
    else pinterestField(pinterestModelFields(user.javaClass), user, "id") as? String

/**
 * True when [pin] is one of the viewer's own pins, which every ported non-ad family keeps in
 * place (donor YourPins.why): Pinterest says the viewer owns it, or the viewer saved it, or it
 * sits on a board the viewer owns or collaborates on. Never throws; false when nothing says so
 * or the viewer is unknown.
 */
internal fun pinterestViewerOwnsPin(pin: Any?, viewerId: String?): Boolean {
    if (pin == null) return false
    return runCatching {
        val fields = pinterestModelFields(pin.javaClass)
        if (!pinterestIsPin(fields)) return@runCatching false
        if (pinterestFieldIsTrue(fields, pin, "is_owned_by_viewer")) return@runCatching true
        if (viewerId != null && pinterestModelId(pinterestField(fields, pin, "pinner")) == viewerId) {
            return@runCatching true
        }
        val board = pinterestField(fields, pin, "board") ?: return@runCatching false
        val boardFields = pinterestModelFields(board.javaClass)
        if (viewerId != null &&
            pinterestModelId(pinterestField(boardFields, board, "owner")) == viewerId
        ) {
            return@runCatching true
        }
        pinterestFieldIsTrue(boardFields, board, "collaborated_by_me")
    }.getOrDefault(false)
}

/**
 * Filters feed batches at the same three boundaries as PinterestHideAds — the Feed list setter,
 * the DynamicFeed constructor and the Feed/PinFeed rebuilds — replacing the promoted-pin
 * judgement with [shouldHide]. Rows and their ids stay in lockstep via filterPinterestRows, the
 * rebuild path rebuilds from the same filtered models, and [what] names the family in the logs.
 * The viewer's own pins are [shouldHide]'s business; the ported families pass them to
 * pinterestViewerOwnsPin so they keep their place. Any failure keeps the original batch.
 */
internal fun PatchExecutor.installPinterestFeedFilter(
    what: String,
    shouldHide: (item: Any?, viewerId: String?) -> Boolean,
) {
    // Resolve all required boundaries before installing any hooks.
    val setter = ::pinterestFeedSetter.method
    val rebuilds = ::pinterestFeedRebuilds.dexMethodList.map { it.toMethod() }
    val constructor = ::pinterestDynamicFeedConstructor.constructor
    val models = setter.declaringClass.declaredFields.single { it.type == List::class.java }
        .apply { isAccessible = true }
    val changes = AtomicInteger()
    val errors = AtomicInteger()
    fun guard(action: () -> Unit) {
        runCatching(action).onFailure {
            if (errors.incrementAndGet() <= 3) {
                XposedBridge.log("NexAlloy Pinterest: $what filter kept original batch (${it.javaClass.simpleName})")
            }
        }
    }
    fun removed(count: Int) {
        if (count > 0 && changes.incrementAndGet() <= 5) {
            XposedBridge.log("NexAlloy Pinterest: removed $count $what rows")
        }
    }
    fun judge(): (Any?) -> Boolean {
        val viewerId = pinterestViewerId(appContext)
        return { item -> shouldHide(item, viewerId) }
    }
    constructor.hookMethod {
        before { param -> guard {
            val rows = param.args[2] as? List<*> ?: return@guard
            val ids = param.args[3] as? List<*> ?: return@guard
            val (keptRows, keptIds) = filterPinterestRows(rows, ids, judge())
            param.args[2] = keptRows
            param.args[3] = keptIds
            removed(rows.size - keptRows.size)
        } }
    }
    setter.hookMethod {
        before { param -> guard {
            val rows = param.args[0] as? List<*> ?: return@guard
            val kept = filterPinterestPins(rows, judge())
            param.args[0] = kept
            removed(rows.size - kept.size)
        } }
    }
    // Rebuild the host's ID list and PinFeed deduplication set from the filtered models,
    // including direct edits and merges that bypass the list setter.
    for (method in rebuilds) method.hookMethod {
        before { param -> guard {
            val rows = models.get(param.thisObject) as? List<*> ?: return@guard
            val kept = filterPinterestPins(rows, judge())
            if (kept !== rows) models.set(param.thisObject, kept)
            removed(rows.size - kept.size)
        } }
    }
    XposedBridge.log("NexAlloy Pinterest: $what feed hooks installed")
}
