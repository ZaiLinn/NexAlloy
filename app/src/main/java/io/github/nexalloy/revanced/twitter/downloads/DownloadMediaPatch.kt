package io.github.nexalloy.revanced.twitter.downloads

import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger

private class HostMediaSource(
    val video: Class<*>, val gif: Class<*>,
    private val videoVariants: Method, private val gifVariants: Method,
    private val url: Field, private val bitrate: Field, private val mime: Field,
) {
    fun supports(value: Any?) = value != null && (video.isInstance(value) || gif.isInstance(value))

    fun source(value: Any): URI? {
        val variants = (if (gif.isInstance(value)) gifVariants else videoVariants).invoke(value) as? Iterable<*>
            ?: return null
        return bestMp4(variants.filterNotNull().filter { url.declaringClass.isInstance(it) }.map {
            MediaVariant(url.get(it) as? String, bitrate.get(it) as? Int, mime.get(it) as? String)
        })
    }
}

/** Both native gallery Save and immersive player Download use the same source selector. */
val XDownloadMedia = patch(
    name = "Download videos and GIFs",
    description = "Adds the native gallery download menu for videos/GIFs and saves MP4 files to Movies/X.",
) {
    // Resolve all required bindings before installing a hook, so failed discovery
    // cannot expose a new menu item without a working download handler.
    val source = HostMediaSource(XVideoMediaFingerprint.declaredClass, XGifMediaFingerprint.declaredClass,
        XVideoVariantsFingerprint.method, XGifVariantsFingerprint.method,
        ::xVariantUrl.field, ::xVariantBitrate.field, ::xVariantMime.field)
    val gallerySave = XGallerySaveFingerprint.method
    val playerAction = XVideoActionDispatcherFingerprint.method
    val downloadAction = XVideoDownloadActionFingerprint.declaredClass
    val playerProgress = ::xPlayerProgress.field
    val progressEvent = ::xProgressEvent.field
    val progressMedia = ::xProgressMedia.field
    val closeMenu = XVideoCloseMenuFingerprint.method
    val downloads = MediaDownloads(appContext)
    val failures = AtomicInteger()
    fun report(error: Throwable) {
        if (failures.incrementAndGet() <= 5) XposedBridge.log(error)
    }
    fun save(value: Any): Boolean {
        if (!source.supports(value)) return false
        val uri = source.source(value)
        if (uri == null) {
            Utils.showToastShort("No downloadable MP4 for this media")
            return true
        }
        downloads.enqueue(uri, null, source.gif.isInstance(value))
        return true
    }

    gallerySave.hookMethod {
        before { param ->
            runCatching { if (param.args[0]?.let(::save) == true) param.result = null }.onFailure(::report)
        }
    }
    playerAction.hookMethod {
        before { param ->
            if (!downloadAction.isInstance(param.args[0])) return@before
            runCatching {
                val progress = playerProgress.get(param.thisObject)
                val event = progress?.let(progressEvent::get)
                val media = event?.let(progressMedia::get)
                if (media != null && save(media)) {
                    closeMenu.invoke(param.thisObject)
                    param.result = null
                }
            }.onFailure(::report)
        }
    }

    // Gallery builds its native Download menu from this semantic property. GIFs
    // with a playable MP4 can now use that existing menu even when it was absent.
    for (method in listOf(XVideoDownloadableFingerprint.method, XGifDownloadableFingerprint.method)) {
        method.hookMethod {
            before { param ->
                runCatching { if (source.source(param.thisObject) != null) param.result = true }.onFailure(::report)
            }
        }
    }
    XposedBridge.log("NexAlloy X: media downloads installed (gallery, GIF menu, immersive player)")
}
