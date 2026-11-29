package io.github.nexalloy.revanced.twitter.downloads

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

/** Stream directly to MediaStore; no dependency on the system Downloads provider. */
internal class MediaDownloads(private val context: Context) {
    private val pending = HashSet<URI>()

    fun enqueue(source: URI, mediaId: String?, gif: Boolean) {
        synchronized(pending) {
            if (source in pending) {
                toast("已在下载队列中", "Already queued for download")
                return
            }
            if (pending.size >= 8) {
                toast("下载队列已满", "Download queue is full")
                return
            }
            pending.add(source)
        }
        toast("正在下载，保存到 Movies/X", "Downloading to Movies/X")
        try {
            Utils.runOnBackgroundThread {
                try {
                    save(source, downloadFileName(mediaId, System.currentTimeMillis()))
                    XposedBridge.log("NexAlloy X: saved ${if (gif) "GIF" else "video"} to Movies/X")
                    toast("已保存到 Movies/X", "Saved to Movies/X")
                } catch (error: Exception) {
                    XposedBridge.log("NexAlloy X: media save failed: ${error.javaClass.simpleName}")
                    XposedBridge.log(error)
                    toast("保存失败，请重试", "Save failed. Please retry.")
                } finally {
                    synchronized(pending) { pending.remove(source) }
                }
            }
        } catch (error: Exception) {
            synchronized(pending) { pending.remove(source) }
            toast("无法开始下载，请重试", "Couldn't start download. Please retry.")
        }
    }

    private fun save(source: URI, name: String) {
        val connection = open(source)
        val resolver = context.contentResolver
        var destination: Uri? = null
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/X/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                ?: throw IOException("MediaStore insert failed")
            destination = uri
            connection.inputStream.use { input ->
                val stream = resolver.openOutputStream(uri, "w") ?: throw IOException("MediaStore output unavailable")
                stream.use { output -> copyMedia(input, output, connection.contentLengthLong) }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            if (resolver.update(uri, values, null, null) != 1) throw IOException("MediaStore publish failed")
            destination = null
        } finally {
            connection.disconnect()
            destination?.let { runCatching { resolver.delete(it, null, null) } }
        }
    }

    private fun open(initial: URI): HttpURLConnection {
        var source = initial
        repeat(5) {
            val connection = source.toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept", "video/mp4")
            connection.setRequestProperty("Accept-Encoding", "identity")
            var accepted = false
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    val location = connection.getHeaderField("Location") ?: throw IOException("Missing media redirect")
                    source = videoCdnUri(source.resolve(location).toString()) ?: throw IOException("Unexpected media redirect")
                    return@repeat
                }
                val mime = connection.contentType?.substringBefore(';')?.trim()
                if (status != 200 || !(mime.equals("video/mp4", true) || mime.equals("application/octet-stream", true))) {
                    throw IOException("Unexpected media response (HTTP $status)")
                }
                accepted = true
                return connection
            } finally {
                if (!accepted) connection.disconnect()
            }
        }
        throw IOException("Too many media redirects")
    }

    private fun toast(chinese: String, english: String) {
        val language = context.resources.configuration.locales[0].language
        Utils.showToastShort(if (language == "zh") chinese else english)
    }
}
