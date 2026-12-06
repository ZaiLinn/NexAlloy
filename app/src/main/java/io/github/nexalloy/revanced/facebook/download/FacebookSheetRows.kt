package io.github.nexalloy.revanced.facebook.download

import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap

/*
 * Facebook's reel and story "More" sheets are ImmutableList<Row>, not an
 * android.view.Menu, so a MenuItem cannot be injected there. The row class name
 * changes every build; this clones a row Facebook just built, substituting our
 * click handler, title and id. Inspired by Hushfacebook's ReelMoreSheet.kt and
 * DownloadStoryPatch.kt (GPL-3.0), adapted to runtime reflection.
 */
private val injectedRows = Collections.newSetFromMap(WeakHashMap<Any, Boolean>())

internal fun addSheetRow(list: Any?, title: String, rowId: String, onClick: () -> Unit) {
    val target = list ?: return
    synchronized(injectedRows) {
        if (!injectedRows.add(target)) return
    }
    val template = elementsOf(target).firstOrNull { it != null } ?: return

    var wrapper: Any? = null
    var row: Any = template
    val wrappers = fieldsOf(template).filter { !Modifier.isStatic(it.modifiers) && it.type == Any::class.java }.toList()
    if (wrappers.size == 1) {
        val inner = read(wrappers[0], template)
        if (inner != null && rowConstructor(inner.javaClass) != null) {
            wrapper = template
            row = inner
        }
    }

    val constructor = rowConstructor(row.javaClass) ?: return
    val types = constructor.parameterTypes
    val sourceFields = fieldsOf(row).toList()
    val arguments = types.mapIndexed { index, type ->
        when {
            index == 0 && type.isInterface -> clickProxy(type, rowId, onClick)
            CharSequence::class.java.isAssignableFrom(type) -> title
            type == String::class.java && index == types.lastIndexOf(String::class.java) -> rowId
            else -> sourceFields.firstOrNull { it.type == type }?.let { read(it, row) }
        }
    }.toTypedArray()

    val newRow = runCatching { constructor.newInstance(*arguments) }.getOrNull() ?: return
    val inserted = wrapper?.let { wrap(it, newRow) } ?: newRow
    if (target is MutableList<*>) {
        runCatching { @Suppress("UNCHECKED_CAST") (target as MutableList<Any?>).add(inserted) }
    } else {
        val add = target.javaClass.methods.firstOrNull {
            it.name == "add" && it.parameterTypes.size == 1 && it.parameterTypes[0] == Any::class.java
        }
        runCatching { add?.invoke(target, inserted) }
    }
}

/** ImmutableList.Builder keeps its rows in an Object[] plus a count, not a List. */
private fun elementsOf(target: Any): List<Any?> {
    if (target is List<*>) return target.toList()
    val arrayField = fieldsOf(target).firstOrNull { it.type == Array<Any>::class.java }
    val countField = fieldsOf(target).firstOrNull { it.type == Int::class.javaPrimitiveType }
    val array = arrayField?.let { read(it, target) as? Array<*> } ?: return emptyList()
    val count = countField?.let { read(it, target) as? Int } ?: array.size
    return array.take(count.coerceIn(0, array.size)).toList()
}

private fun wrap(wrapper: Any, row: Any): Any {
    val constructor = wrapper.javaClass.declaredConstructors.firstOrNull {
        it.parameterTypes.size == 2 && it.parameterTypes[0] == Any::class.java &&
            it.parameterTypes[1] == Int::class.javaPrimitiveType
    } ?: return row
    val slot = fieldsOf(wrapper).firstOrNull { it.type == Int::class.javaPrimitiveType }
        ?.let { runCatching { it.apply { isAccessible = true }.get(wrapper) as? Int }.getOrNull() }
        ?: 0
    return runCatching { constructor.newInstance(row, slot) }.getOrNull() ?: row
}

private fun rowConstructor(type: Class<*>): Constructor<*>? =
    type.declaredConstructors.firstOrNull { constructor ->
        val types = constructor.parameterTypes
        types.size >= 5 && types[0].isInterface &&
            types.any { CharSequence::class.java.isAssignableFrom(it) }
    }

private fun clickProxy(type: Class<*>, id: String, onClick: () -> Unit): Any =
    Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
        when (method.name) {
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.get(0)
            "toString" -> id
            else -> {
                runCatching(onClick)
                null
            }
        }
    }

private fun read(field: Field, host: Any): Any? =
    runCatching { field.apply { isAccessible = true }.get(host) }.getOrNull()

private fun fieldsOf(host: Any): Sequence<Field> =
    generateSequence(host.javaClass) { it.superclass }
        .takeWhile { it != null && it != Any::class.java }
        .flatMap { it.declaredFields.asSequence() }
