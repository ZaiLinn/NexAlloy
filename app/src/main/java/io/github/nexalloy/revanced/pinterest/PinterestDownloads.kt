package io.github.nexalloy.revanced.pinterest

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XposedBridge
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

internal class PinterestDownloads(private val context: Context) {
    private val pending = HashSet<URI>()

    fun enqueue(source: URI, pinId: String?, video: Boolean) {
        synchronized(pending) {
            if (source in pending) { toast("已在下载队列中", "Already downloading"); return }
            if (pending.size >= 8) { toast("下载队列已满", "Download queue is full"); return }
            pending.add(source)
        }
        toast("正在下载到 Pinterest 相册", "Downloading to Pinterest album")
        try {
            Utils.runOnBackgroundThread {
                try {
                    save(source, pinId, video)
                    toast("已保存到 Pinterest 相册", "Saved to Pinterest album")
                } catch (error: Exception) {
                    XposedBridge.log("NexAlloy Pinterest: download failed (${error.javaClass.simpleName})")
                    toast("下载失败，请重试", "Download failed. Please retry.")
                } finally { synchronized(pending) { pending.remove(source) } }
            }
        } catch (error: Exception) {
            synchronized(pending) { pending.remove(source) }
            toast("无法开始下载", "Couldn't start download")
        }
    }

    private fun save(source: URI, pinId: String?, video: Boolean) {
        val connection = open(source, video)
        val resolver = context.contentResolver
        var destination: Uri? = null
        try {
            val mime = connection.contentType.substringBefore(';').trim().lowercase()
            val extension = if (video) "mp4" else when (mime) {
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/gif" -> "gif"
                "image/avif" -> "avif"
                else -> throw IOException("Unsupported image type")
            }
            val id = pinId.orEmpty().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80).ifEmpty { "pin" }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "Pinterest_${id}_${System.currentTimeMillis()}.$extension")
                put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/Pinterest/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore unavailable")
            destination = uri
            connection.inputStream.use { input ->
                (resolver.openOutputStream(uri, "w") ?: throw IOException("Output unavailable")).use { output ->
                    copyPinterestMedia(input, output, connection.contentLengthLong)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            if (resolver.update(uri, values, null, null) != 1) throw IOException("Publish failed")
            destination = null
        } finally {
            connection.disconnect()
            destination?.let { runCatching { resolver.delete(it, null, null) } }
        }
    }

    private fun open(initial: URI, video: Boolean): HttpURLConnection {
        var source = initial
        repeat(5) {
            val connection = source.toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept-Encoding", "identity")
            var accepted = false
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    source = pinterestCdnUri(source.resolve(connection.getHeaderField("Location") ?: throw IOException("No redirect location")).toString())
                        ?: throw IOException("Unexpected media redirect")
                    if (!video && !source.path.startsWith("/originals/")) throw IOException("Original redirected to a preview")
                    return@repeat
                }
                val mime = connection.contentType?.substringBefore(';')?.trim()?.lowercase()
                val valid = if (video) mime == "video/mp4" || mime == "application/octet-stream"
                    else mime in setOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/avif")
                if (status != 200 || !valid) throw IOException("Unexpected media response")
                accepted = true
                return connection
            } finally { if (!accepted) connection.disconnect() }
        }
        throw IOException("Too many redirects")
    }

    private fun toast(chinese: String, english: String) = Utils.showToastShort(
        if (context.resources.configuration.locales[0].language == "zh") chinese else english)
}
