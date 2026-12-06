package io.github.nexalloy.revanced.facebook.reels

import app.morphe.extension.shared.Logger
import io.github.nexalloy.FindMethodListFunc
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.atomic.AtomicInteger
import kotlin.reflect.KProperty0

// block()/guard() are copied from the ad module's HideAdsPatch.kt (same GPL-3.0 project).
private val errors = AtomicInteger()
private fun guard(block: () -> Unit) {
    runCatching(block).onFailure {
        if (errors.incrementAndGet() <= 5) Logger.printException({ "Facebook Reels filter: keeping original data" }, it)
    }
}

private fun PatchExecutor.block(
    finder: KProperty0<FindMethodListFunc>, predicate: ((Any?, Array<Any?>) -> Boolean)? = null,
): Int {
    var installed = 0
    for (dexMethod in finder.dexMethodList) {
        guard {
            val method = dexMethod.toMethod()
            // Never turn a Future, primitive or coroutine return into null.
            val result = when (method.returnType) {
                Void.TYPE -> null
                Boolean::class.javaPrimitiveType -> false
                Byte::class.javaPrimitiveType -> 0.toByte()
                Short::class.javaPrimitiveType -> 0.toShort()
                Char::class.javaPrimitiveType -> ' '
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                Float::class.javaPrimitiveType -> 0f
                Double::class.javaPrimitiveType -> 0.0
                else -> {
                    check(!method.returnType.isPrimitive)
                    check(!method.returnType.name.contains("Future"))
                    null
                }
            }
            method.hookMethod {
                before { param ->
                    if (predicate == null || predicate(param.thisObject, param.args)) param.result = result
                }
            }
            installed++
        }
    }
    return installed
}

/**
 * Reads an edge's stable story-category name, and (for a ShowcaseFeedUnit whose
 * category is not a Reels one) its showcase story type. Unknown objects are kept.
 */
private class ReelsFeedFilter(classLoader: ClassLoader) {
    private val edgeType = classLoader.loadClass(FEED_UNIT_EDGE)
    private val categoryType = classLoader.loadClass(FEED_CATEGORY)

    private fun noArgMethods(type: Class<*>): Sequence<Method> =
        generateSequence(type) { it.superclass }.flatMap { it.declaredMethods.asSequence() }
            .filter { it.parameterCount == 0 }

    private val categoryGetter: Method? by lazy {
        noArgMethods(edgeType).firstOrNull { it.returnType == categoryType }
            ?.apply { isAccessible = true }
    }

    // Hushfacebook's FeedFilter.REELS_SHOWCASE_TYPES, verified in classes4.dex's
    // LX/0683; <clinit>: the pre-EOF injector builds a SHOWCASE_SHORT_VIDEO unit.
    private val reelsShowcaseTypes = setOf(
        "SHOWCASE_SHORT_VIDEO", "SHOWCASE_FB_SHORTS_CFU", "SHOWCASE_FB_SHORTS_DYNAMIC_MIDCARD",
        "SHOWCASE_FB_SHORTS_MIDCARD", "SHOWCASE_FB_SHORTS_PROMO", "SHOWCASE_FB_SEARCH_REELS",
    )

    private val unitGetters: List<Method> by lazy {
        noArgMethods(edgeType).filter { method ->
            method.returnType.isInterface && method.returnType.methods.any {
                it.name == "getTypeName" && it.parameterCount == 0 && it.returnType == String::class.java
            }
        }.onEach { it.isAccessible = true }.toList()
    }

    private fun categoryOf(edge: Any): String? =
        runCatching { (categoryGetter?.invoke(edge) as? Enum<*>)?.name }.getOrNull()

    private fun showcaseReels(edge: Any): Boolean {
        for (getter in unitGetters) {
            val unit = runCatching { getter.invoke(edge) }.getOrNull() ?: continue
            val typeName = runCatching {
                unit.javaClass.methods.firstOrNull {
                    it.name == "getTypeName" && it.parameterCount == 0 && it.returnType == String::class.java
                }?.invoke(unit) as? String
            }.getOrNull()
            if (typeName != "ShowcaseFeedUnit") continue
            val reels = runCatching {
                unit.javaClass.methods.any { method ->
                    method.parameterCount == 0 && Enum::class.java.isAssignableFrom(method.returnType) &&
                        runCatching { (method.invoke(unit) as? Enum<*>)?.name }.getOrNull() in reelsShowcaseTypes
                }
            }.getOrDefault(false)
            if (reels) return true
        }
        return false
    }

    fun hides(value: Any?): Boolean {
        val edge = value ?: return false
        if (!edgeType.isInstance(edge)) return false
        return runCatching {
            categoryOf(edge) in REELS_CATEGORIES || showcaseReels(edge)
        }.getOrDefault(false)
    }
}

val HideReelsTab = patch(name = "Hide Reels tab",
    description = "Remove the Reels/Video tab from Facebook's bottom navigation bar.") {
    val copy = classLoader.loadClass(IMMUTABLE_LIST).getMethod("copyOf", Iterable::class.java)
    var count = 0
    for (dexMethod in ::shownTabBuilders.dexMethodList) {
        guard {
            dexMethod.toMethod().hookMethod {
                after { param ->
                    guard {
                        val state = param.args.getOrNull(0) ?: return@guard
                        // The tab state keeps its shown tabs in one ImmutableList field.
                        // Filter by the concrete WatchTab class, never by an obfuscated field name.
                        for (field in state.javaClass.declaredFields) {
                            if (Modifier.isStatic(field.modifiers) ||
                                !List::class.java.isAssignableFrom(field.type)) continue
                            field.isAccessible = true
                            val tabs = field.get(state) as? List<*> ?: continue
                            val kept = tabs.filterNot { it?.javaClass?.name == WATCH_TAB }
                            if (kept.size == tabs.size) continue
                            field.set(state, copy.invoke(null, kept))
                        }
                    }
                }
            }
            count++
        }
    }
    check(count > 0) { "No Facebook Reels tab hooks matched" }
    Logger.printInfo { "Facebook Reels tab: $count tab-bar hooks installed" }
}

val HideFeedReels = patch(name = "Hide Reels in feed",
    description = "Filter Reels showcase rows and end-of-feed Reels out of the home feed.") {
    val filter = ReelsFeedFilter(classLoader)
    val count = block(::feedTailAdders) { _, args -> filter.hides(args.getOrNull(0)) }
    check(count > 0) { "No Facebook feed Reels hooks matched" }
    Logger.printInfo { "Facebook feed Reels: $count tail-adder hooks installed" }
}

val HideReelsTabDot = patch(name = "Hide Reels tab dot",
    description = "Report a zero new-item count for the Reels/Video tab so its notification dot goes away.") {
    var count = 0
    for (dexMethod in ::jewelCounts.dexMethodList) {
        guard {
            dexMethod.toMethod().hookMethod {
                before { param ->
                    guard {
                        // The third argument is the TabTag; WatchTab extends TabTag.
                        if (param.args.getOrNull(2)?.javaClass?.name == WATCH_TAB) param.result = 0
                    }
                }
            }
            count++
        }
    }
    check(count > 0) { "No Facebook Reels tab dot hooks matched" }
    Logger.printInfo { "Facebook Reels tab dot: $count count hooks installed" }
}
