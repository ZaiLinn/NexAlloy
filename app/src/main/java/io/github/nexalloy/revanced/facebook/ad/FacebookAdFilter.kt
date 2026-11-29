package io.github.nexalloy.revanced.facebook.ad

import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

/** Host models only. Unknown objects and failed reads are kept. No text matching on posts. */
internal class FacebookAdFilter(
    private val edgeType: Class<*>,
    private val categoryType: Class<*>,
    private val copyList: (List<Any?>) -> Any,
) {
    /**
     * The sponsored_data field-name hash of the generated GraphQL models. Reading the
     * constant forces the model class initializer to run, so it must never happen
     * during patch installation: the host initializes its models lazily, and an early
     * initializer failure poisons the class — plus the profilo/jni classes it touches —
     * for the whole process, which crashes Facebook at startup (VerifyError on
     * com.facebook.jni.HybridClassBase). Resolved on the first real feed data instead,
     * when the host has already initialized its model classes.
     */
    private val sponsoredHash: Int? by lazy {
        runCatching {
            edgeType.classLoader.loadClass("com.facebook.graphql.model.GraphQLPartialStory")
                .getDeclaredField("FIELD_NAME_HASH_CODE_sponsored_data")
                .apply { isAccessible = true }
                .getInt(null)
        }.getOrNull()
    }

    private val fields = ConcurrentHashMap<Class<*>, List<Field>>()
    private val methods = ConcurrentHashMap<Class<*>, List<Method>>()

    private fun fields(type: Class<*>): List<Field> = fields.getOrPut(type) {
        generateSequence(type) { it.superclass }.takeWhile { it != Any::class.java }
            .flatMap { it.declaredFields.asSequence() }
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic &&
                !it.type.isPrimitive && it.type != String::class.java && !it.type.isArray }
            .filter { runCatching { it.isAccessible = true }.isSuccess }.toList()
    }

    private fun methods(type: Class<*>): List<Method> = methods.getOrPut(type) {
        generateSequence(type) { it.superclass }.takeWhile { it != Any::class.java }
            .flatMap { it.declaredMethods.asSequence() }
            .filter { !Modifier.isStatic(it.modifiers) }
            .filter { runCatching { it.isAccessible = true }.isSuccess }.toList()
    }

    fun sponsored(value: Any?): Boolean {
        val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        return sponsored(value, 0, seen)
    }

    /** Feed-unit category of an edge, or null for non-edges and failed reads. */
    private fun categoryOf(value: Any): String? {
        if (!edgeType.isInstance(value)) return null
        val getter = methods(value.javaClass).singleOrNull {
            it.parameterCount == 0 && it.returnType == categoryType
        }
        return runCatching { getter?.invoke(value) as? Enum<*> }.getOrNull()?.name
    }

    private fun sponsored(value: Any?, depth: Int, seen: MutableSet<Any>): Boolean {
        if (value == null || depth > 2 || seen.size >= 24 || !seen.add(value)) return false
        val category = categoryOf(value)
        // Do not recurse through trays/shorts containers and discard their organic items.
        if (category in setOf("FB_SHORTS", "MULTI_FB_STORIES_TRAY")) return false
        if (category == "SPONSORED") return true
        if (value.javaClass.name in setOf(
                "com.facebook.graphql.model.GraphQLFBMultiAdsFeedUnit",
                "com.facebook.audience.snacks.model.AdBucket")) return true

        if (sponsoredHash != null && value.javaClass.name.startsWith("com.facebook.graphql.")) {
            val hasField = methods(value.javaClass).firstOrNull {
                it.name == "hasFieldValue" && it.parameterTypes.contentEquals(arrayOf(Int::class.javaPrimitiveType)) &&
                    it.returnType == Boolean::class.javaPrimitiveType
            }
            if (runCatching { hasField?.invoke(value, sponsoredHash) == true }.getOrDefault(false)) return true
        }
        val name = value.javaClass.name
        if (!(name.startsWith("X.") || name.startsWith("com.facebook."))) return false
        // CSR items expose an edge through an interface accessor in newer Facebook.
        for (method in methods(value.javaClass).filter {
            it.parameterCount == 0 && edgeType.isAssignableFrom(it.returnType)
        }) {
            if (sponsored(runCatching { method.invoke(value) }.getOrNull(), depth + 1, seen)) return true
        }
        return fields(value.javaClass).any { field ->
            val child = runCatching { field.get(value) }.getOrNull()
            child !is Iterable<*> && sponsored(child, depth + 1, seen)
        }
    }

    /** Preserve list identity when unchanged; rebuild changed immutable host lists. */
    fun filtered(value: Any?): Any? {
        val list = value as? List<*> ?: return value
        val kept = list.filterNot(::sponsored)
        return if (kept.size == list.size) value else copyList(kept)
    }

    /** Classic FUC Runnable -> holder -> immutable edge list (legacy and 588). */
    fun filterRunnable(runnable: Any) {
        for (holderField in fields(runnable.javaClass)) {
            val holder = runCatching { holderField.get(runnable) }.getOrNull() ?: continue
            for (listField in fields(holder.javaClass).filter { List::class.java.isAssignableFrom(it.type) }) {
                val original = runCatching { listField.get(holder) }.getOrNull()
                val replacement = filtered(original)
                if (replacement !== original && listField.type.isInstance(replacement)) {
                    listField.set(holder, replacement)
                }
            }
        }
    }
}
