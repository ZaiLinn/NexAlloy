package io.github.nexalloy.revanced.facebook.download

import android.annotation.TargetApi
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.morphe.extension.shared.Utils
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID

private const val MAX_IMAGE_BYTES = 100L * 1024 * 1024
internal const val MAX_FACEBOOK_PHOTOS = 50

internal fun facebookPhotoUri(address: String?): URI? {
    val uri = address?.let { runCatching { URI(it) }.getOrNull() } ?: return null
    val host = uri.host?.lowercase() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.rawUserInfo != null ||
        (uri.port != -1 && uri.port != 443) || uri.rawFragment != null || uri.rawPath.isNullOrEmpty()
    ) return null
    return uri.takeIf {
        host == "fbcdn.net" || host.endsWith(".fbcdn.net") ||
            host == "fbsbx.com" || host.endsWith(".fbsbx.com")
    }
}

internal data class FacebookPhotoImage(val uri: URI, val width: Int, val height: Int) {
    val pixels: Long
        get() = width.coerceAtLeast(0).toLong() * height.coerceAtLeast(0)
}

internal fun largestFacebookPhoto(images: Iterable<FacebookPhotoImage>): URI? =
    images.maxByOrNull { it.pixels }?.uri

internal fun Context.facebookPhotoText(chinese: String, english: String): String =
    if (resources.configuration.locales[0].language == "zh") chinese else english

@TargetApi(29)
internal class FacebookPhotoDownloads(private val context: Context) {
    private val pending = HashSet<URI>()

    /** Returns false if the viewer should use its original save action. */
    fun enqueue(sources: List<URI>): Boolean {
        val batch = synchronized(pending) {
            val available = sources.distinct().filterNot(pending::contains)
            if (available.isEmpty()) {
                toast("图片已在下载中", "These photos are already downloading")
                return true
            }
            if (pending.size + available.size > MAX_FACEBOOK_PHOTOS) {
                toast("下载队列已满", "The download queue is full")
                return true
            }
            pending.addAll(available)
            available
        }

        return try {
            Utils.runOnBackgroundThread {
                var saved = 0
                try {
                    for (source in batch) {
                        if (runCatching { save(source) }.isSuccess) saved++
                    }
                } finally {
                    synchronized(pending) { pending.removeAll(batch.toSet()) }
                }
                when {
                    saved == 0 -> toast("图片下载失败", "Photo download failed")
                    saved == batch.size && saved == 1 -> toast("图片已保存", "Photo saved")
                    else -> toast("已保存 ${saved}/${batch.size} 张图片", "Saved ${saved} of ${batch.size} photos")
                }
            }
            true
        } catch (_: RuntimeException) {
            synchronized(pending) { pending.removeAll(batch.toSet()) }
            false
        }
    }

    private fun save(source: URI) {
        val connection = open(source)
        val resolver = context.contentResolver
        var destination: Uri? = null
        try {
            val mime = connection.contentType?.substringBefore(';')?.trim()?.lowercase()
            val extension = when (mime) {
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/gif" -> "gif"
                "image/avif" -> "avif"
                "image/heic" -> "heic"
                "image/heif" -> "heif"
                else -> throw IOException("Unsupported photo type")
            }
            val length = connection.contentLengthLong
            if (length == 0L || length > MAX_IMAGE_BYTES) throw IOException("Invalid photo length")

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "Facebook_${UUID.randomUUID()}.$extension")
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Facebook")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val row = resolver.insert(collection, values) ?: throw IOException("MediaStore unavailable")
            destination = row
            connection.inputStream.use { input ->
                (resolver.openOutputStream(row, "w") ?: throw IOException("Photo output unavailable")).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        written += count
                        if (written > MAX_IMAGE_BYTES) throw IOException("Photo too large")
                        output.write(buffer, 0, count)
                    }
                    if (written == 0L || (length >= 0 && length != written)) {
                        throw IOException("Incomplete photo")
                    }
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            if (resolver.update(row, values, null, null) != 1) throw IOException("Photo publish failed")
            destination = null
        } finally {
            connection.disconnect()
            destination?.let { runCatching { resolver.delete(it, null, null) } }
        }
    }

    internal fun open(initial: URI): HttpURLConnection {
        var source = initial
        repeat(5) {
            val connection = source.toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept-Encoding", "identity")
            var connected = false
            try {
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> {
                        connected = true
                        return connection
                    }
                    301, 302, 303, 307, 308 -> {
                        val location = connection.getHeaderField("Location") ?: throw IOException("Missing photo redirect")
                        source = facebookPhotoUri(source.resolve(location).toString())
                            ?: throw IOException("Invalid photo redirect")
                    }
                    else -> throw IOException("Photo server rejected download")
                }
            } finally {
                if (!connected) connection.disconnect()
            }
        }
        throw IOException("Too many photo redirects")
    }

    private fun toast(chinese: String, english: String) =
        Utils.showToastShort(context.facebookPhotoText(chinese, english))
}
