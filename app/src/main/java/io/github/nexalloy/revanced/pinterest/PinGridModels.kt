/*
 * Runtime port of the Pinterest pin model readers of HushPinterest
 * (GPL-3.0-only, https://github.com/SysAdminDoc/HushPinterest,
 * extensions/pinterest/.../actions/PinMedia.java and ads/ModelFields.java)
 * and of the serializedName field access of browzomje-patches
 * (GPL-3.0, AdDetector.java). The obfuscated 14.45.0 bindings below
 * (uu.c/A5/R7, el.j, pv0.g, tv0.s/t/n/k, board model x4) were verified
 * against the shipped Pinterest 14.45.0 base APK and match the bindings
 * already used by PinterestDownloadPatch.kt.
 */
package io.github.nexalloy.revanced.pinterest

import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.net.URI
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

internal class PinGridMedia(val source: URI, val video: Boolean)

internal object PinGridModels {
    private var ready = false
    private lateinit var pinType: Class<*>
    private lateinit var boardType: Class<*>
    private lateinit var imageType: Class<*>
    private lateinit var variantType: Class<*>
    private lateinit var pinIdGetter: Method
    private lateinit var pinImagesGetter: Method
    private lateinit var pinVideosGetter: Method
    private lateinit var videoVariantsGetter: Method
    private lateinit var imageUrlGetter: Method
    private lateinit var variantUrlGetter: Method
    private lateinit var variantWidthGetter: Method
    private lateinit var variantHeightGetter: Method
    private lateinit var variantBitrateGetter: Method

    fun ensure(loader: ClassLoader): Boolean {
        if (ready) return true
        return runCatching {
            pinType = loader.loadClass("com.pinterest.api.model.uu")
            boardType = loader.loadClass("com.pinterest.api.model.x4")
            imageType = loader.loadClass("com.pinterest.api.model.el")
            val videoType = loader.loadClass("com.pinterest.api.model.pv0")
            variantType = loader.loadClass("com.pinterest.api.model.tv0")
            fun getter(type: Class<*>, name: String, result: Class<*>): Method =
                type.getDeclaredMethod(name).apply {
                    isAccessible = true
                    check(returnType == result) { "Unexpected return type for ${type.name}.$name" }
                }
            pinIdGetter = getter(pinType, "c", String::class.java)
            pinImagesGetter = getter(pinType, "A5", Map::class.java)
            pinVideosGetter = getter(pinType, "R7", videoType)
            videoVariantsGetter = getter(videoType, "g", Map::class.java)
            imageUrlGetter = getter(imageType, "j", String::class.java)
            variantUrlGetter = getter(variantType, "s", String::class.java)
            variantWidthGetter = getter(variantType, "t", java.lang.Double::class.java)
            variantHeightGetter = getter(variantType, "n", java.lang.Double::class.java)
            variantBitrateGetter = getter(variantType, "k", java.lang.Double::class.java)
            ready = true
        }.onFailure {
            XposedBridge.log("NexAlloy Pinterest: pin model bindings unavailable (${it.javaClass.simpleName})")
        }.isSuccess
    }

    fun isPin(model: Any?) = ready && pinType.isInstance(model)

    fun isBoard(model: Any?) = ready && boardType.isInstance(model)

    fun pinId(pin: Any): String? = runCatching { pinIdGetter.invoke(pin) as? String }.getOrNull()
        ?.takeIf { it.matches(Regex("[0-9]{1,30}")) }

    /** The id and the display name of the board a pin names, or null when it names none. */
    fun boardOf(pin: Any): Pair<String, String?>? {
        val board = jsonField(pin, "board") ?: return null
        if (!isBoard(board)) return null
        val id = boardId(board) ?: return null
        return id to (jsonField(board, "name") as? String)
    }

    fun boardId(board: Any): String? =
        (jsonField(board, "id") as? String)?.takeIf { it.matches(Regex("[0-9]{1,30}")) }

    // ---------------------------------------------------------------- model fields

    /**
     * Every field's JSON name, from the Gson naming annotation each field keeps at runtime. The
     * annotation's own class is obfuscated, so it is recognized by its shape: one String value().
     * Ported from HushPinterest's ModelFields and browzomje's AdDetector.
     */
    private val jsonNames = ConcurrentHashMap<Class<*>, Map<String, Field>>()

    private fun fieldsOf(type: Class<*>): Map<String, Field> =
        jsonNames.computeIfAbsent(type) { owner ->
            val found = HashMap<String, Field>()
            var at: Class<*>? = owner
            while (at != null && at != Any::class.java) {
                for (field in at.declaredFields) {
                    if (Modifier.isStatic(field.modifiers)) continue
                    val name = jsonName(field) ?: continue
                    if (found.containsKey(name)) continue
                    if (runCatching { field.isAccessible = true }.isFailure) continue
                    found[name] = field
                }
                at = at.superclass
            }
            Collections.unmodifiableMap(found)
        }

    private fun jsonName(field: Field): String? {
        for (annotation in field.declaredAnnotations) {
            // kotlin.Annotation is the mapped type of java.lang.annotation.Annotation and hides
            // annotationType(), so the annotation is read back through the Java type.
            val name = runCatching {
                val value = (annotation as java.lang.annotation.Annotation)
                    .annotationType().getDeclaredMethod("value")
                if (value.returnType != String::class.java) null
                else value.invoke(annotation) as? String
            }.getOrNull() ?: continue
            if (name.isNotEmpty()) return name
        }
        return null
    }

    fun jsonField(model: Any?, name: String): Any? {
        if (model == null) return null
        val field = fieldsOf(model.javaClass)[name] ?: return null
        return runCatching { field.get(model) }.getOrNull()
    }

    // ---------------------------------------------------------------- board search

    /**
     * The nearest unique board model (x4) reachable from [root]'s object graph, or null when none
     * or several are equally near. The board menu's row handler captures the board screen, whose
     * board model field holds the board shown. Ported from browzomje's BoardSelection.
     */
    fun findBoardModel(root: Any?, maxDepth: Int = 4, maxSeen: Int = 400): Any? {
        if (root == null) return null
        val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        var frontier = ArrayList<Any>()
        frontier.add(root)
        var depth = 0
        while (frontier.isNotEmpty() && depth < maxDepth && seen.size < maxSeen) {
            var found: Any? = null
            val next = ArrayList<Any>()
            for (value in frontier) {
                if (seen.size >= maxSeen) break
                if (!seen.add(value)) continue
                if (isBoard(value)) {
                    if (found != null) return null
                    found = value
                    continue
                }
                childrenOf(value, next)
            }
            if (found != null) return found
            frontier = next
            depth++
        }
        return null
    }

    private fun childrenOf(value: Any, out: MutableList<Any>) {
        val name = value.javaClass.name
        if (name.startsWith("java.") || name.startsWith("android.") ||
            name.startsWith("kotlin.") || name.startsWith("androidx.")
        ) {
            if (value is Iterable<*>) value.forEach { if (it != null) out.add(it) }
            return
        }
        var type: Class<*>? = value.javaClass
        while (type != null && type != Any::class.java) {
            for (field in type.declaredFields) {
                if (Modifier.isStatic(field.modifiers) || field.type.isPrimitive) continue
                val child = runCatching { field.isAccessible = true; field.get(value) }.getOrNull() ?: continue
                if (child is Iterable<*>) child.forEach { if (it != null) out.add(it) } else out.add(child)
            }
            type = type.superclass
        }
    }

    // ---------------------------------------------------------------- media

    /** The best MP4 of the pin's top-level videos map, the binding PinterestDownloadMedia uses. */
    fun videoSource(pin: Any): URI? = runCatching {
        val videos = pinVideosGetter.invoke(pin) ?: return@runCatching null
        val variants = videoVariantsGetter.invoke(videos) as? Map<*, *> ?: return@runCatching null
        val list = variants.values.filterNotNull().filter(variantType::isInstance).map {
            PinterestVideo(
                variantUrlGetter.invoke(it) as? String,
                (variantWidthGetter.invoke(it) as? Number)?.toDouble() ?: 0.0,
                (variantHeightGetter.invoke(it) as? Number)?.toDouble() ?: 0.0,
                (variantBitrateGetter.invoke(it) as? Number)?.toDouble() ?: 0.0,
            )
        }
        pinterestBestVideo(list)
    }.getOrNull()

    /** The original image behind the pin's supplied sizes, via the shared helper. */
    fun imageSource(pin: Any): URI? = runCatching {
        val map = pinImagesGetter.invoke(pin) as? Map<*, *> ?: return@runCatching null
        val images = map.entries.mapNotNull { (key, value) ->
            if (key is String && imageType.isInstance(value)) {
                key to (imageUrlGetter.invoke(value) as? String)
            } else null
        }.toMap()
        pinterestOriginal(images, null)
    }.getOrNull()

    /**
     * The first video of the pin's story pin pages: the pages and their blocks carry the video
     * behind a video_list of mp4 variants. Simplified port of HushPinterest's PinMedia.pageVideo:
     * instead of naming the page/block models, any object of the story graph holding a video_list
     * map is read, which covers the page video and every block video alike.
     */
    fun storyVideo(pin: Any): URI? {
        val story = jsonField(pin, "story_pin_data") ?: return null
        val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        var frontier = ArrayList<Any>()
        frontier.add(story)
        var depth = 0
        while (frontier.isNotEmpty() && depth < 4 && seen.size < 200) {
            val next = ArrayList<Any>()
            for (value in frontier) {
                if (!seen.add(value)) continue
                (jsonField(value, "video_list") as? Map<*, *>)?.let { list ->
                    bestStoryVariant(list)?.let { return it }
                }
                childrenOf(value, next)
            }
            frontier = next
            depth++
        }
        return null
    }

    private fun bestStoryVariant(list: Map<*, *>): URI? {
        val variants = list.values.mapNotNull { value ->
            if (value == null) return@mapNotNull null
            val url = jsonField(value, "url") as? String ?: return@mapNotNull null
            PinterestVideo(
                url,
                (jsonField(value, "width") as? Number)?.toDouble() ?: 0.0,
                (jsonField(value, "height") as? Number)?.toDouble() ?: 0.0,
                (jsonField(value, "bitrate") as? Number)?.toDouble() ?: 0.0,
            )
        }
        return pinterestBestVideo(variants)
    }

    /** Video first, story pin video second, original image last. Null when nothing can be saved. */
    fun resolve(pin: Any): PinGridMedia? {
        videoSource(pin)?.let { return PinGridMedia(it, true) }
        storyVideo(pin)?.let { return PinGridMedia(it, true) }
        imageSource(pin)?.let { return PinGridMedia(it, false) }
        return null
    }
}
