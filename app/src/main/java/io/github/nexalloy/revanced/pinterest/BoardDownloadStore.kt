/*
 * Runtime port of the board download capture and queue of browzomje-patches
 * (GPL-3.0, extensions/.../BoardDownloadHandler.java and BoardDownloadQueue.java)
 * and HushPinterest (GPL-3.0-only, extensions/.../actions/BoardDownloads.java),
 * reusing the MediaStore save, redirect validation and toast pattern of
 * NexAlloy's own PinterestDownloads.kt (which itself cannot serve batches:
 * it keeps at most eight transfers in flight and reports no completion).
 *
 * Downgrades against the sources, noted in the port report:
 *  - only the pins Pinterest has already loaded for a board are saved; the
 *    native API paging of browzomje's NativeBoardPager is not ported;
 *  - the persistent Download history ledger of HushPinterest is replaced by
 *    a session-level set of already saved pin ids;
 *  - a board saves into its own Pictures|Movies/Pinterest/<board>/ album.
 */
package io.github.nexalloy.revanced.pinterest

import android.app.Activity
import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XposedBridge
import java.io.IOException
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicBoolean

internal object BoardDownloadStore {
    /** How many boards keep their loaded pins; the least recently used one goes first. */
    private const val BOARDS = 16

    /** How many loaded pins one board keeps, in the order Pinterest loaded them. */
    private const val PINS = 500

    private class Board(val name: String?) {
        val pins = LinkedHashMap<String, WeakReference<Any>>()
    }

    private val boards = object : LinkedHashMap<String, Board>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Board>?): Boolean = size > BOARDS
    }
    private val lock = Any()
    private val savedIds = HashSet<String>()
    private val running = AtomicBoolean(false)
    private val tracking = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activityRef: WeakReference<Activity>? = null
    private var appContext: Context? = null

    /** Binds the application context and starts tracking the foreground activity. */
    fun bind(context: Context) {
        if (appContext == null) appContext = context.applicationContext
        if (!tracking.compareAndSet(false, true)) return
        runCatching {
            (context as? Application)?.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    activityRef = WeakReference(activity)
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

                override fun onActivityStarted(activity: Activity) {}

                override fun onActivityPaused(activity: Activity) {}

                override fun onActivityStopped(activity: Activity) {}

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

                override fun onActivityDestroyed(activity: Activity) {}
            })
        }.onFailure { XposedBridge.log("NexAlloy Pinterest: board download activity tracking unavailable") }
    }

    /**
     * Keeps the pins of a batch the feed installed, grouped by the board each pin names. Called
     * with every batch, exactly the lists HushPinterest's feed filter saw; never changes the list.
     */
    fun record(items: List<*>) {
        if (items.isEmpty()) return
        runCatching {
            for (item in items) {
                if (!PinGridModels.isPin(item)) continue
                val pin = item as Any
                val board = PinGridModels.boardOf(pin) ?: continue
                val id = PinGridModels.pinId(pin) ?: continue
                synchronized(lock) {
                    val slot = boards.getOrPut(board.first) { Board(board.second) }
                    if (slot.pins.containsKey(id) || slot.pins.size < PINS) slot.pins[id] = WeakReference(pin)
                }
            }
        }.onFailure {
            XposedBridge.log("NexAlloy Pinterest: board capture kept the original batch (${it.javaClass.simpleName})")
        }
    }

    /**
     * Saves every kept pin of [boardId], one at a time on a worker thread, and toasts the result.
     * The sheet the menu opened is closed first, through the foreground activity's back button.
     */
    fun start(boardId: String) {
        val context = appContext ?: return
        if (!running.compareAndSet(false, true)) {
            toast(context, "画板下载正在进行中", "A board download is already running")
            return
        }
        val batch = synchronized(lock) {
            boards[boardId]?.pins?.entries?.map { it.key to it.value.get() } ?: ArrayList()
        }
        val loaded = batch.count { it.second != null }
        if (loaded == 0) {
            running.set(false)
            toast(context, "画板还没有加载过 pin,先滚动画板再试", "No pins of this board have loaded yet. Scroll the board and try again")
            return
        }
        mainHandler.post { runCatching { activityRef?.get()?.onBackPressed() } }
        toast(context, "正在下载画板已加载的 $loaded 个 pin", "Downloading $loaded loaded pins of the board")
        Thread({
            var savedCount = 0
            var failedCount = 0
            var skippedCount = 0
            for ((id, pin) in batch) {
                val model = pin ?: continue
                val known = synchronized(lock) { id in savedIds }
                if (known) {
                    skippedCount++
                    continue
                }
                val media = runCatching { PinGridModels.resolve(model) }.getOrNull()
                if (media == null) {
                    skippedCount++
                    continue
                }
                try {
                    save(context, media, id, boardId)
                    synchronized(lock) { savedIds.add(id) }
                    savedCount++
                } catch (error: Exception) {
                    failedCount++
                    XposedBridge.log("NexAlloy Pinterest: board pin $id download failed (${error.javaClass.simpleName})")
                }
            }
            running.set(false)
            val chinese = "已保存 $savedCount 个" +
                (if (skippedCount > 0) ",跳过 $skippedCount 个" else "") +
                (if (failedCount > 0) ",失败 $failedCount 个" else "")
            val english = "Saved $savedCount pins" +
                (if (skippedCount > 0) ", skipped $skippedCount" else "") +
                (if (failedCount > 0) ", failed $failedCount" else "")
            mainHandler.post {
                runCatching { Utils.showToastLong(if (isChinese(context)) chinese else english) }
            }
        }, "NexAlloy-BoardDownload").apply { isDaemon = true }.start()
    }

    private fun isChinese(context: Context) =
        context.resources.configuration.locales[0].language == "zh"

    private fun toast(context: Context, chinese: String, english: String) {
        Utils.showToastShort(if (isChinese(context)) chinese else english)
    }

    /** PinterestDownloads.save, writing each board into its own album subfolder. */
    private fun save(context: Context, media: PinGridMedia, pinId: String, boardId: String) {
        val connection = open(media.source, media.video)
        val resolver = context.contentResolver
        var destination: Uri? = null
        try {
            val mime = connection.contentType.substringBefore(';').trim().lowercase()
            val extension = if (media.video) "mp4" else when (mime) {
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/gif" -> "gif"
                "image/avif" -> "avif"
                else -> throw IOException("Unsupported media type")
            }
            val board = synchronized(lock) { boards[boardId]?.name }
            val folder = (board?.takeIf { it.isNotBlank() } ?: boardId)
                .replace(Regex("[^a-zA-Z0-9._-]"), "_").take(60)
            val id = pinId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "Pinterest_${id}_${System.currentTimeMillis()}.$extension")
                put(MediaStore.MediaColumns.MIME_TYPE, if (media.video) "video/mp4" else mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, (if (media.video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/Pinterest/$folder/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = if (media.video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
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

    /** PinterestDownloads.open: manual redirects onto the media host with response validation. */
    private fun open(initial: java.net.URI, video: Boolean): HttpURLConnection {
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
                    source = pinterestCdnUri(
                        source.resolve(connection.getHeaderField("Location") ?: throw IOException("No redirect location")).toString()
                    ) ?: throw IOException("Unexpected media redirect")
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
}
