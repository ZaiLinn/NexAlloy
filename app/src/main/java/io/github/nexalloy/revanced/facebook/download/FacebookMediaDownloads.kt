package io.github.nexalloy.revanced.facebook.download

import android.annotation.TargetApi
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.morphe.extension.shared.Utils
import java.io.IOException
import java.net.URI
import java.util.UUID

private const val MAX_VIDEO_BYTES = 2L * 1024 * 1024 * 1024

/**
 * Video counterpart of [FacebookPhotoDownloads]. It deliberately shares that
 * class's URL validation, redirect handling and toast helper; only the
 * MediaStore collection and MIME whitelist differ.
 */
@TargetApi(29)
internal class FacebookMediaDownloads(private val context: Context) {
    private val transport = FacebookPhotoDownloads(context)
    private val pending = HashSet<URI>()

    /** Returns false if the caller should fall back to Facebook's own action. */
    fun enqueue(sources: List<URI>): Boolean {
        val batch = synchronized(pending) {
            val available = sources.distinct().filterNot(pending::contains)
            if (available.isEmpty()) {
                toast("视频已在下载中", "These videos are already downloading")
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
                    saved == 0 -> toast("视频下载失败", "Video download failed")
                    saved == batch.size && saved == 1 -> toast("视频已保存", "Video saved")
                    else -> toast("已保存 ${saved}/${batch.size} 个视频", "Saved ${saved} of ${batch.size} videos")
                }
            }
            true
        } catch (_: RuntimeException) {
            synchronized(pending) { pending.removeAll(batch.toSet()) }
            false
        }
    }

    private fun save(source: URI) {
        val connection = transport.open(source)
        val resolver = context.contentResolver
        var destination: Uri? = null
        try {
            val mime = connection.contentType?.substringBefore(';')?.trim()?.lowercase()
            val extension = when (mime) {
                "video/mp4" -> "mp4"
                "video/webm" -> "webm"
                "video/3gpp" -> "3gp"
                "video/quicktime" -> "mov"
                "video/mpeg" -> "mpeg"
                else -> throw IOException("Unsupported video type: $mime")
            }
            val length = connection.contentLengthLong
            if (length == 0L || length > MAX_VIDEO_BYTES) throw IOException("Invalid video length")

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "Facebook_${UUID.randomUUID()}.$extension")
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Facebook")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val row = resolver.insert(collection, values) ?: throw IOException("MediaStore unavailable")
            destination = row
            connection.inputStream.use { input ->
                (resolver.openOutputStream(row, "w") ?: throw IOException("Video output unavailable")).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        written += count
                        if (written > MAX_VIDEO_BYTES) throw IOException("Video too large")
                        output.write(buffer, 0, count)
                    }
                    if (written == 0L || (length >= 0 && length != written)) {
                        throw IOException("Incomplete video")
                    }
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            if (resolver.update(row, values, null, null) != 1) throw IOException("Video publish failed")
            destination = null
        } finally {
            connection.disconnect()
            destination?.let { runCatching { resolver.delete(it, null, null) } }
        }
    }

    private fun toast(chinese: String, english: String) =
        Utils.showToastShort(context.facebookPhotoText(chinese, english))
}
