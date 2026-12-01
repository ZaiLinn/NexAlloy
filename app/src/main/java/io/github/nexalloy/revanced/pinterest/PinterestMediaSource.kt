package io.github.nexalloy.revanced.pinterest

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI

internal data class PinterestVideo(val url: String?, val width: Double, val height: Double, val bitrate: Double)

internal fun pinterestCdnUri(value: String?): URI? = runCatching {
    val uri = URI(value ?: return null)
    uri.takeIf {
        it.scheme.equals("https", true) && it.userInfo == null && it.fragment == null &&
            (it.port == -1 || it.port == 443) &&
            (it.host.equals("i.pinimg.com", true) || it.host.equals("v1.pinimg.com", true) ||
                it.host?.lowercase()?.matches(Regex("v\\d+\\.pinimg\\.com")) == true) &&
            !it.path.isNullOrBlank() && it.path.length > 1
    }
}.getOrNull()

internal fun pinterestBestVideo(variants: Iterable<PinterestVideo>): URI? = variants
    .mapNotNull { v -> pinterestCdnUri(v.url)?.takeIf { it.path.endsWith(".mp4", true) }?.let { it to v } }
    .maxWithOrNull(compareBy<Pair<URI, PinterestVideo>> { it.second.width * it.second.height }
        .thenBy { it.second.bitrate })?.first

private val pinterestResizedImage = Regex(
    "^/[0-9]+x(?:[0-9]+)?(?:_[a-zA-Z0-9]+)?/([a-fA-F0-9]{2})/([a-fA-F0-9]{2})/([a-fA-F0-9]{2})/([a-fA-F0-9]{32}\\.(?:jpg|jpeg|png|webp|gif|avif))$"
)

/** Resolve the immutable image signature to the CDN originals path, not its preview. */
internal fun pinterestOriginal(images: Map<String, String?>, fallback: String?): URI? {
    val candidates = (listOf(images["orig"], images["originals"], images["original"], fallback) + images.values)
        .mapNotNull(::pinterestCdnUri)
        .filter { it.host.equals("i.pinimg.com", true) }
    candidates.firstOrNull { it.path.startsWith("/originals/") }?.let { return it }
    for (candidate in candidates) {
        val match = pinterestResizedImage.matchEntire(candidate.path) ?: continue
        val (first, second, third, file) = match.destructured
        if (!file.startsWith(first + second + third, ignoreCase = true)) continue
        // Only the fixed public image-signature layout is rewritten. The worker
        // must receive HTTP 200 and an image response before saving anything.
        return URI("https://i.pinimg.com/originals/$first/$second/$third/$file")
    }
    return null
}

internal fun copyPinterestMedia(input: InputStream, output: OutputStream, expected: Long): Long {
    val buffer = ByteArray(64 * 1024)
    var written = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        output.write(buffer, 0, count)
        written += count
    }
    if (written == 0L || (expected >= 0 && expected != written)) throw IOException("Incomplete media response")
    return written
}
