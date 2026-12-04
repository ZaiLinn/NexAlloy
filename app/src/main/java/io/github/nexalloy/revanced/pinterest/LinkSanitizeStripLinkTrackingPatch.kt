// Adapted from SysAdminDoc/HushPinterest (GPL-3.0): privacy/StripLinkTrackingPatch.kt
// + extensions/pinterest/.../privacy/LinkTracking.java.
// Only outgoing shared or copied text is cleaned; navigation and sign-in URLs stay
// untouched. HushPinterest replaced the framework call sites at build time; at
// runtime the same boundaries are the framework methods themselves, so every
// share flow present or future goes through them.
// Plain pin links (resolving pin.it short links, off by default upstream) is not
// ported: it needs background network resolution and a clipboard swap, and the
// port keeps patches as pure on/off switches.
package io.github.nexalloy.revanced.pinterest

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.util.ArrayList
import java.util.Locale
import java.util.regex.Matcher
import java.util.regex.Pattern

internal object LinkSanitizeText {
    private const val LONGEST_LINK = 4096

    private val URL = Pattern.compile("https?://[^\\s<>\"\\u0000-\\u001f]+", Pattern.CASE_INSENSITIVE)
    private val START = Pattern.compile("https?://", Pattern.CASE_INSENSITIVE)
    private val RUN = Pattern.compile("[^\\s<>\"\\u0000-\\u001f]*")
    private val QUERY_SPLIT = Pattern.compile("&")

    private val TRACKING = setOf(
        "fbclid", "gclid", "dclid", "msclkid", "gbraid", "wbraid", "igshid",
        "mc_cid", "mc_eid", "_ga", "_gl", "epik", "srsltid",
    )
    private val PINTEREST_TRACKING = setOf("sender", "sender_id", "tracking_id", "share_uid")
    private val SIGNED = setOf(
        "signature", "sig", "token", "access_token", "auth", "authorization", "code",
        "x-amz-signature", "x-goog-signature", "oauth_signature",
    )

    /**
     * [text] itself when no URL changes, else the rewritten string. Preserves
     * labels, non-link text, nulls and styled text when no URL changes.
     */
    fun cleanText(text: CharSequence?): CharSequence? {
        if (text == null) return null
        return try {
            val links = Links(text)
            var result: StringBuilder? = null
            var copied = 0
            while (links.next()) {
                val link = links.link
                val cleaned = cleanUrl(link)
                if (cleaned != link) {
                    val out = result ?: StringBuilder(text.length).also { result = it }
                    out.append(text, copied, links.start).append(cleaned)
                    copied = links.start + link.length
                }
            }
            result?.append(text, copied, text.length)?.toString() ?: text
        } catch (failure: Throwable) {
            text
        }
    }

    /** Keeps raw parameter spelling and order. Signed links are preserved in full. */
    fun cleanUrl(original: String): String {
        val question = original.indexOf('?')
        val hash = original.indexOf('#')
        if (question < 0 || (hash >= 0 && hash < question)) return original
        val uri = Uri.parse(original)
        val scheme = uri.scheme ?: return original
        var host = uri.host ?: return original
        if (!scheme.equals("https", ignoreCase = true) && !scheme.equals("http", ignoreCase = true)) return original
        host = host.lowercase(Locale.ROOT)
        // A short-link token itself isn't a removable query parameter.
        val pinterest = host.endsWith(".pinterest.com") || host == "pin.it"
        val queryEnd = if (hash < 0) original.length else hash
        val parts = QUERY_SPLIT.split(original.substring(question + 1, queryEnd), -1)
        for (part in parts) {
            val name = name(part)
            if (SIGNED.contains(name) || name.startsWith("x-amz-") || name.startsWith("x-goog-")) return original
        }
        val kept = ArrayList<String>()
        var changed = false
        for (part in parts) {
            val name = name(part)
            if (name.startsWith("utm_") || TRACKING.contains(name) || (pinterest && PINTEREST_TRACKING.contains(name))) {
                changed = true
            } else {
                kept.add(part)
            }
        }
        if (!changed) return original
        return original.substring(0, question) +
            (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) +
            original.substring(queryEnd)
    }

    private fun name(part: String): String {
        val equals = part.indexOf('=')
        return Uri.decode(if (equals < 0) part else part.substring(0, equals)).lowercase(Locale.ROOT)
    }

    /**
     * Walks the links in a text in order. Each search starts where the last link
     * ended, and a match is read no further than [LONGEST_LINK], so each link costs
     * at most that much however long the run it sits in. A match cut there is still
     * a link when text glued onto it starts inside the cut; otherwise the whole run
     * is passed over. Ported from LinkTracking.Links.
     */
    private class Links(val text: CharSequence) {
        private val scheme: Matcher = START.matcher(text)
        private val whole: Matcher = URL.matcher(text)
        private val rest: Matcher = RUN.matcher(text)
        private var from = 0

        /** Where the current link starts in the text. */
        var start = 0
            private set
        var link = ""
            private set

        fun next(): Boolean {
            while (from < text.length && scheme.find(from)) {
                val at = scheme.start()
                whole.region(at, minOf(text.length, at + LONGEST_LINK + 1))
                if (!whole.lookingAt()) {
                    from = at + 1
                    continue
                }
                val match = text.subSequence(at, whole.end()).toString()
                val glued = gluedAt(match)
                if (whole.end() - at > LONGEST_LINK && glued < 0) {
                    // Too long to be a link anyone shares: passed over whole.
                    rest.region(whole.end(), text.length)
                    from = if (rest.lookingAt()) rest.end() else whole.end()
                    continue
                }
                start = at
                link = match.substring(0, withoutPunctuation(match, if (glued >= 0) glued else match.length))
                from = maxOf(at + link.length, at + 1)
                return true
            }
            return false
        }
    }

    /**
     * Where text glued onto the link in a match starts, or -1 when the link runs to
     * the end of the match. Past the host, a run of characters outside ASCII stays
     * in the link when it's Latin, Greek or Cyrillic letters, when it starts a value
     * right after an =, or when the link carries on after it. Plain char checks,
     * since ICU and the JVM read \s differently. Ported from LinkTracking.gluedAt.
     */
    private fun gluedAt(url: String): Int {
        val end = withoutPunctuation(url, url.length)
        var at = url.indexOf("://") + 3
        while (at < end && "/?#".indexOf(url[at]) < 0) at++
        val query = url.indexOf('?', at)
        while (at < end) {
            if (url[at].code < 0x80) {
                at++
                continue
            }
            val glued = at
            var letters = true
            while (at < end && url[at].code >= 0x80) {
                letters = letters && wordLetter(url[at])
                at++
            }
            if (linkStarts(url, at) && insideQuery(url, at, end, query)) continue
            if (letters || url[glued - 1] == '=' || carriesOn(url, at, end, query)) continue
            return glued
        }
        return -1
    }

    /**
     * Whether the link starting at [at] is a value in the query at [query] rather
     * than a link of its own: the query began before it, and an & comes before any
     * ? or # in it.
     */
    private fun insideQuery(url: String, at: Int, end: Int, query: Int): Boolean {
        if (query < 0 || query > at) return false
        var next = at
        while (next < end) {
            val c = url[next]
            if (c == '&') return true
            if (c == '?' || c == '#') return false
            next++
        }
        return false
    }

    /**
     * Whether the link goes on after a run outside ASCII that ends at [from]: a +
     * or a percent escape straight after it, a separator in the ASCII before the
     * next run, or a / ? # or & after later runs in the path. Ported from
     * LinkTracking.carriesOn.
     */
    private fun carriesOn(url: String, from: Int, end: Int, query: Int): Boolean {
        if (from < end && "+%".indexOf(url[from]) >= 0) return true
        var separators = "/?#&="
        var next = from
        while (next < end) {
            val c = url[next]
            if (c.code >= 0x80) {
                separators = if (query >= 0 && next > query) "&" else "/?#&"
            } else if (linkStarts(url, next)) {
                return insideQuery(url, next, end, query)
            } else if (separators.indexOf(c) >= 0 && (c != '?' || next == query)
                && (c != '#' || next + 1 >= end || url[next + 1].code < 0x80)) {
                return true
            }
            next++
        }
        return false
    }

    /** True when an http or https link starts at [at]. */
    private fun linkStarts(url: String, at: Int): Boolean =
        url.regionMatches(at, "http://", 0, 7, ignoreCase = true) ||
            url.regionMatches(at, "https://", 0, 8, ignoreCase = true)

    /**
     * A Latin, Greek or Cyrillic letter or accent. Those scripts put spaces
     * between words, so a run of them is part of the link it sits in, never text
     * glued onto it.
     */
    private fun wordLetter(c: Char): Boolean {
        val block = (c.code in 0xC0..0x24F) || (c.code in 0x300..0x52F) || (c.code in 0x1E00..0x1FFF)
        if (!block) return false
        val type = Character.getType(c)
        return Character.isLetter(c) || type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() || type == Character.ENCLOSING_MARK.toInt()
    }

    private fun withoutPunctuation(url: String, end: Int): Int {
        var stop = end
        while (stop > 0 && ".,!?;:)]}\"".indexOf(url[stop - 1]) >= 0) stop--
        return stop
    }
}

val PinterestStripLinkTracking = patch(
    name = "Strip link tracking",
    description = "Removes tracking tags from links you copy or share from Pinterest. " +
        "The link still goes to the same place.",
) {
    // The boundaries are framework methods, not obfuscated Pinterest members, so
    // nothing here is bound to 14.45.0 and no version guard applies.
    runCatching {
        Intent::class.java.getDeclaredMethod("putExtra", String::class.java, String::class.java).hookMethod {
            before { param ->
                if (param.args[0] != Intent.EXTRA_TEXT) return@before
                val value = param.args[1] as? String ?: return@before
                val cleaned = LinkSanitizeText.cleanText(value)
                if (cleaned != null && cleaned !== value) param.args[1] = cleaned.toString()
            }
        }
        Intent::class.java.getDeclaredMethod("putExtra", String::class.java, CharSequence::class.java).hookMethod {
            before { param ->
                if (param.args[0] != Intent.EXTRA_TEXT) return@before
                val value = param.args[1] as? CharSequence ?: return@before
                val cleaned = LinkSanitizeText.cleanText(value)
                if (cleaned != null && cleaned !== value) param.args[1] = cleaned
            }
        }
        ClipData::class.java.getDeclaredMethod("newPlainText", CharSequence::class.java, CharSequence::class.java)
            .hookMethod {
                before { param ->
                    val text = param.args[1] as? CharSequence ?: return@before
                    val cleaned = LinkSanitizeText.cleanText(text) ?: return@before
                    if (cleaned === text) return@before
                    param.args[1] = cleaned
                    val label = param.args[0]
                    if (label is CharSequence && label.toString() == text.toString()) param.args[0] = cleaned
                }
            }
        XposedBridge.log("NexAlloy Pinterest: link tracking stripping hooks installed")
    }.onFailure {
        XposedBridge.log("NexAlloy Pinterest: link tracking stripping skipped: ${it.javaClass.simpleName} ${it.message}")
    }
}
