package io.github.nexalloy

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.ClassData
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import kotlin.io.path.Path

/**
 * Guards the hardcoded class and member names that patch code resolves by reflection.
 *
 * Patches routinely do `classLoader.loadClass("com.foo.Bar").getMethod("baz")`. R8 renames,
 * merges or removes those names on every host release, and the failure mode is silent: the
 * lookup throws inside a `runCatching`, the patch stops working, and nothing reports it.
 * This test reads the patch sources, extracts every name that is statically knowable, and
 * asserts it still resolves in the host dex.
 *
 * What is checked:
 * - Class names from `loadClass` / `Class.forName` / `findClass` literals.
 * - Member names from `getMethod` / `getDeclaredMethod` / `getField` / `getDeclaredField`
 *   literals, but only when the receiver's class is itself a literal, either inline
 *   (`loadClass("X").getMethod("m")`) or through a local `val x = loadClass("X")`.
 *   `getMethod` walks superclasses and interfaces, `getDeclaredMethod` does not, mirroring
 *   the reflection semantics the patch relies on.
 *
 * What is not checked, by construction:
 * - Owners derived from a fingerprint (`fingerprint.declaringClass.getMethod(...)`). Those
 *   cannot be known without running the patch, so they stay covered only by the on-device
 *   log.
 * - Classes that live only in a split's dex. Split bundles are read through their `base.apk`,
 *   which holds the app code for every host here except Instagram, whose `split_pytorch` /
 *   `split_heliumcore` / `split_spm` carry dex of their own. A class that moves into one of
 *   those would be reported as missing; treat an Instagram-only failure with that in mind.
 * - Platform classes (`android.*`, `java.*`, ...), which are not in the app dex by design.
 * - Hosts with no APK in `binaries/` at all. [reportUncovered] prints those so the gap stays
 *   visible.
 */
class ReflectionNameAuditTest {

    private val sourceRoot = Path("src/main/java/io/github/nexalloy")

    /**
     * A host app and where its patch code lives.
     *
     * @param apkPrefixes filename prefixes identifying this host's archive in `binaries/`.
     *   Bundles are named after the app rather than the package, so a host may need more than
     *   one prefix.
     */
    private data class Host(
        val packageName: String,
        val sources: List<String>,
        val apkPrefixes: List<String>,
    )

    private val hosts = listOf(
        Host(
            "com.google.android.youtube",
            listOf("morphe/youtube", "morphe/shared"),
            listOf("com.google.android.youtube"),
        ),
        Host(
            "com.google.android.apps.youtube.music",
            listOf("morphe/music", "morphe/shared"),
            listOf("com.google.android.apps.youtube.music"),
        ),
        Host(
            "com.reddit.frontpage",
            listOf("morphe/reddit", "morphe/shared"),
            listOf("com.reddit.frontpage"),
        ),
        Host("com.twitter.android", listOf("revanced/twitter"), listOf("com.twitter.android")),
        Host("tv.twitch.android.app", listOf("revanced/twitch"), listOf("tv.twitch.android.app")),
        Host("com.quora.android", listOf("revanced/quora"), listOf("com.quora.android")),
        Host("com.tumblr", listOf("revanced/tumblr"), listOf("com.tumblr")),
        Host("pixiv", listOf("revanced/pixiv"), listOf("pixiv")),
        // revanced/meta is shared with Instagram and refers to Instagram classes that happen to
        // collide with Facebook's obfuscated names, so it is not verified against the Facebook
        // dex. Instagram is where those names actually live.
        Host("com.facebook.katana", listOf("revanced/facebook"), listOf("com.facebook.katana")),
        Host("com.pinterest", listOf("revanced/pinterest"), listOf("com.pinterest", "Pinterest_")),
        Host("com.linkedin.android", listOf("revanced/linkedin"), listOf("com.linkedin", "LinkedIn_")),
        Host(
            "com.instagram.android",
            listOf("revanced/meta", "revanced/instagram"),
            listOf("com.instagram", "Instagram_"),
        ),
        Host(
            "com.instagram.barcelona",
            listOf("revanced/threads"),
            listOf("com.instagram.barcelona", "Threads_"),
        ),
        Host(
            "ca.vsong.scpreader",
            listOf("revanced/scpreader"),
            listOf("ca.vsong.scpreader", "Reader for SCP Wiki_"),
        ),
    )

    /** Package prefixes that only ever come from the Android platform, never the app dex. */
    private val platformPrefixes = listOf("android.", "java.", "javax.", "dalvik.")

    @Test
    fun reflectionNamesResolveAgainstHostDex() {
        val archives = Files.walk(Path("binaries")).use { stream ->
            stream.filter { Files.isRegularFile(it) }
                .filter { path -> ARCHIVE_EXTENSIONS.any { path.fileName.toString().endsWith(it) } }
                .toList()
        }
        assertTrue(archives.isNotEmpty(), "No host APKs found in binaries/")

        val problems = mutableListOf<String>()
        var classesChecked = 0
        var membersChecked = 0
        var membersSkipped = 0

        for (host in hosts) {
            // Scan first: hosts without reflection literals need no APK and no bundle extraction.
            val refs = host.sources
                .map { sourceRoot.resolve(it) }
                .filter { Files.isDirectory(it) }
                .flatMap { dir -> Files.walk(dir).use { it.toList() } }
                .filter { it.fileName.toString().endsWith(".kt") }
                .flatMap { scanFile(it.toFile()) }
                .toList()
            if (refs.isEmpty()) continue

            val archive = archives.firstOrNull { path ->
                host.apkPrefixes.any { path.fileName.toString().startsWith(it) }
            }
            if (archive == null) {
                println("audit: ${host.packageName} — no APK in binaries/, not verified")
                continue
            }

            val (apk, temporary) = extractBaseApk(archive)
            val started = System.nanoTime()
            try {
                openDexKit(apk).use { dexkit ->
                    for (ref in refs) {
                        when (ref) {
                            is ClassLiteral -> {
                                if (ref.name.isPlatform()) continue
                                classesChecked++
                                if (dexkit.classDataOrNull(ref.name) == null) {
                                    problems += "${ref.origin}: class ${ref.name} " +
                                        "not in ${host.packageName}"
                                }
                            }

                            is MemberLiteral -> {
                                val owner = dexkit.classDataOrNull(ref.owner)
                                if (owner == null) {
                                    // The owning class is checked (and reported) as a ClassLiteral.
                                    membersSkipped++
                                    continue
                                }
                                membersChecked++
                                val found = owner.findMembers(ref.kind, ref.name)
                                val matched = found.any { (_, params) ->
                                    params == null || ref.arity == null || params == ref.arity
                                }
                                if (!matched) {
                                    val detail = if (found.isEmpty()) {
                                        "no member with that name"
                                    } else {
                                        "found " + found.joinToString { it.first }
                                    }
                                    problems += "${ref.origin}: ${ref.kind}(\"${ref.name}\") " +
                                        "on ${ref.owner} in ${host.packageName} — $detail"
                                }
                            }

                            is UnresolvedMember -> membersSkipped++
                        }
                    }
                }
            } finally {
                if (temporary) apk.delete()
            }
            println(
                "audit: ${host.packageName} — ${archive.fileName} done " +
                    "in ${(System.nanoTime() - started) / 1_000_000}ms"
            )
        }

        println(
            "audit: checked $classesChecked class names, $membersChecked member names, " +
                "skipped $membersSkipped member names whose owner is not a literal"
        )
        reportUncovered()

        assertTrue(
            problems.isEmpty(),
            buildString {
                appendLine("${problems.size} hardcoded reflection name(s) no longer resolve:")
                problems.sorted().forEach { appendLine("  $it") }
            },
        )
    }

    /**
     * The APK to query for [archive], plus whether the caller must delete it.
     *
     * Split bundles keep the app code in `base.apk`, so that entry is copied out; DexKit needs a
     * real file on disk. Config splits hold no dex, and the only host here with dex-bearing
     * feature splits is Instagram (see the class docs).
     */
    private fun extractBaseApk(archive: java.nio.file.Path): Pair<File, Boolean> {
        if (archive.fileName.toString().endsWith(".apk")) {
            return archive.toFile() to false
        }
        val temp = Files.createTempFile("nexalloy-audit", ".apk").toFile()
        try {
            ZipFile(archive.toFile()).use { zip ->
                val entry = zip.getEntry("base.apk")
                    ?: error("${archive.fileName} has no base.apk entry")
                zip.getInputStream(entry).use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
            }
        } catch (error: Throwable) {
            temp.delete()
            throw error
        }
        return temp to true
    }

    /** Prints hosts that have patch sources but no APK, so the blind spot is explicit. */
    private fun reportUncovered() {
        val revanced = sourceRoot.resolve("revanced")
        if (!Files.isDirectory(revanced)) return
        val covered = hosts.flatMap { it.sources }.map { it.substringAfterLast('/') }.toSet()
        val uncovered = Files.list(revanced).use { stream ->
            stream.map { it.fileName.toString() }.toList()
        }.filter { it !in covered && !it.startsWith(".") }
        if (uncovered.isNotEmpty()) {
            println(
                "audit: not verified (no APK in binaries/): ${uncovered.sorted().joinToString(", ")}"
            )
        }
    }

    // region Extraction

    private sealed interface Ref

    private data class ClassLiteral(val name: String, val origin: String) : Ref

    private data class MemberLiteral(
        val owner: String,
        val kind: String,
        val name: String,
        val arity: Int?,
        val origin: String,
    ) : Ref

    private data class UnresolvedMember(val name: String) : Ref

    private fun scanFile(file: File): List<Ref> {
        val raw = file.readText()
        // Blank out block comments but keep their newlines, so line numbers stay accurate.
        val text = BLOCK_COMMENT.replace(raw) { m -> "\n".repeat(m.value.count { it == '\n' }) }
        val relative = file.path.substringAfter("src/main/java/")

        val refs = mutableListOf<Ref>()
        val locals = mutableMapOf<String, String>()

        // val cls = classLoader.loadClass("com.foo.Bar")
        for (m in LOCAL_BINDING.findAll(text)) {
            literal(m.groupValues[2])?.let { locals[m.groupValues[1]] = it }
        }

        for (m in CLASS_CALL.findAll(text)) {
            val name = literal(m.groupValues[1]) ?: continue
            // A presence probe is not a requirement: the patch already copes with the class
            // being absent, so a missing class there is not a defect.
            if (isOptionalProbe(text, m.range.last + 1)) continue
            refs += ClassLiteral(name, origin(relative, text, m.range.first))
        }

        for (m in INLINE_MEMBER.findAll(text)) {
            val owner = literal(m.groupValues[1]) ?: continue
            val args = parseCallArgs(text, m.range.last) ?: continue
            val name = literal(args.first) ?: continue
            refs += MemberLiteral(
                owner = owner,
                kind = m.groupValues[2],
                name = name,
                arity = args.second,
                origin = origin(relative, text, m.range.first),
            )
        }

        for (m in LOCAL_MEMBER.findAll(text)) {
            val receiver = m.groupValues[1]
            // Skip the inline form already handled above.
            if (receiver in setOf("loadClass", "forName", "findClass")) continue
            val args = parseCallArgs(text, m.range.last) ?: continue
            val memberName = literal(args.first) ?: continue
            val owner = locals[receiver]
            refs += if (owner == null) {
                UnresolvedMember(memberName)
            } else {
                MemberLiteral(
                    owner = owner,
                    kind = m.groupValues[2],
                    name = memberName,
                    arity = args.second,
                    origin = origin(relative, text, m.range.first),
                )
            }
        }

        return refs
    }

    /**
     * True when the call ending at [index] is wrapped as `runCatching { … }.getOrNull()`.
     *
     * That shape means "try to find this, and carry on if it is not there" — the class is
     * optional by design (a tracker SDK the host may or may not bundle), so its absence is not a
     * broken name.
     */
    private fun isOptionalProbe(text: String, index: Int): Boolean {
        var i = index
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length || text[i] != '}') return false
        i++
        while (i < text.length && text[i].isWhitespace()) i++
        return text.startsWith(".getOrNull()", i)
    }

    /**
     * Reads the argument list starting at [openParen] and returns the first argument (the member
     * name literal) plus the argument count.
     *
     * A regex cannot do this: arguments contain nested calls, so the first `)` usually closes an
     * inner `loadClass("...")` rather than the list. Scanning with a depth counter also lets the
     * count survive Kotlin's trailing comma and a spread (`*signature`), which makes the arity
     * unknown.
     */
    private fun parseCallArgs(text: String, openParen: Int): Pair<String, Int?>? {
        var i = openParen + 1
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length || text[i] != '"') return null

        val rawName = StringBuilder()
        i++
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                rawName.append(c).append(text[i + 1])
                i += 2
                continue
            }
            if (c == '"') {
                i++
                break
            }
            rawName.append(c)
            i++
        }

        var depth = 1
        var commas = 0
        var lastNonSpace = ' '
        var sawSpread = false
        while (i < text.length) {
            val c = text[i]
            if (c == '"') {
                i++
                while (i < text.length) {
                    if (text[i] == '\\') {
                        i += 2
                        continue
                    }
                    if (text[i] == '"') {
                        i++
                        break
                    }
                    i++
                }
                lastNonSpace = '"'
                continue
            }
            when (c) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> {
                    depth--
                    if (depth == 0) {
                        val arity = when {
                            sawSpread -> null
                            lastNonSpace == ',' -> commas - 1
                            else -> commas
                        }
                        return rawName.toString() to arity
                    }
                }

                ',' -> if (depth == 1) commas++
                '*' -> if (depth == 1) sawSpread = true
            }
            if (!c.isWhitespace()) lastNonSpace = c
            i++
        }
        return null
    }

    /**
     * Turns a captured Kotlin string literal into the runtime name, or null when it cannot be
     * known statically.
     *
     * Two things bite here. A `\$` in the source is a literal dollar sign, so
     * `"...SharingNavigator\$ShareTrigger"` really is `...SharingNavigator$ShareTrigger` and must
     * be unescaped. A `$` that is *not* escaped starts a template (`"X.$it"`), which has no fixed
     * value; those are dropped rather than reported, because a template is not a broken name.
     */
    private fun literal(raw: String): String? =
        if (TEMPLATE.containsMatchIn(raw)) null else raw.unescape()

    private fun String.unescape(): String {
        // Inside buildString, `length` is the builder's, so keep the source in a local.
        val source = this
        return buildString {
            var i = 0
            while (i < source.length) {
                val c = source[i]
                if (c != '\\' || i == source.length - 1) {
                    append(c)
                    i++
                    continue
                }
                when (val escaped = source[i + 1]) {
                    '$', '\\', '"', '\'' -> {
                        append(escaped)
                        i += 2
                    }

                    'n' -> {
                        append('\n')
                        i += 2
                    }

                    't' -> {
                        append('\t')
                        i += 2
                    }

                    'r' -> {
                        append('\r')
                        i += 2
                    }

                    'u' -> if (i + 5 < source.length) {
                        append(source.substring(i + 2, i + 6).toInt(16).toChar())
                        i += 6
                    } else {
                        append(c)
                        i++
                    }

                    else -> {
                        append(c)
                        i++
                    }
                }
            }
        }
    }

    private fun origin(file: String, text: String, index: Int): String =
        "$file:${text.take(index).count { it == '\n' } + 1}"

    private fun String.isPlatform() = platformPrefixes.any { startsWith(it) }

    // endregion

    // region Dex queries

    private fun openDexKit(apk: File): DexKitBridge {
        try {
            System.loadLibrary("dexkit")
        } catch (_: UnsatisfiedLinkError) {
            System.loadLibrary("libdexkit")
        }
        return DexKitBridge.create(apk.absolutePath)
    }

    private fun DexKitBridge.classDataOrNull(name: String): ClassData? =
        runCatching { findClass { matcher { className(name) } }.firstOrNull() }.getOrNull()

    /**
     * The class plus everything `Class.getMethod` would also search. DexKit's `superClass` and
     * `interfaces` resolve to null/empty for types outside the dex, which is fine: a member
     * declared on a platform superclass cannot be looked up by these patches anyway.
     */
    private fun ClassData.selfAndAncestors(): List<ClassData> {
        val out = ArrayList<ClassData>()
        val seen = HashSet<String>()
        val queue = ArrayDeque<ClassData>()
        queue += this
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (!seen.add(current.descriptor)) continue
            out += current
            runCatching { current.superClass }.getOrNull()?.let { queue += it }
            runCatching { current.interfaces }.getOrDefault(emptyList()).forEach { queue += it }
        }
        return out
    }

    /**
     * Every member with the requested name, as `descriptor to parameterCount` (null for fields).
     * `getDeclared*` searches only the class itself; `get*` also walks supertypes, which is what
     * `Class.getMethod`/`getField` do. Returning the candidates rather than a bare boolean keeps
     * the failure message actionable.
     */
    private fun ClassData.findMembers(kind: String, name: String): List<Pair<String, Int?>> {
        val scope = if (kind.startsWith("getDeclared")) listOf(this) else selfAndAncestors()
        val found = mutableListOf<Pair<String, Int?>>()
        for (cls in scope) {
            if (kind.endsWith("Field")) {
                runCatching { cls.fields }.getOrDefault(emptyList())
                    .filter { it.name == name }
                    .forEach { found += it.descriptor to null }
            } else {
                runCatching { cls.methods }.getOrDefault(emptyList())
                    .filter { it.name == name }
                    .forEach { found += it.descriptor to it.paramTypes.size }
            }
        }
        return found
    }

    // endregion

    private companion object {
        /** Single APKs are queried directly; bundles are read through their `base.apk`. */
        val ARCHIVE_EXTENSIONS = listOf(".apk", ".apks", ".apkm")

        val BLOCK_COMMENT = Regex("""/\*[\s\S]*?\*/""")

        /** An unescaped `$` that starts a Kotlin string template, e.g. `"X.$it"`. */
        val TEMPLATE = Regex("""(?<!\\)\$[A-Za-z_{]""")
        val CLASS_CALL = Regex("""\b(?:loadClass|forName|findClass)\s*\(\s*"([^"]+)"\s*\)""")

        // Both member patterns stop at the opening paren of the argument list; the arguments are
        // then read by parseCallArgs, which can see through nested calls.
        val INLINE_MEMBER = Regex(
            """\b(?:loadClass|forName|findClass)\s*\(\s*"([^"]+)"\s*\)\s*\.\s*""" +
                """(getMethod|getDeclaredMethod|getField|getDeclaredField)\s*\("""
        )
        val LOCAL_BINDING = Regex(
            """\bval\s+(\w+)\s*=\s*[^\n]*?\b(?:loadClass|forName|findClass)\s*\(\s*"([^"]+)""""
        )
        val LOCAL_MEMBER = Regex(
            """\b(\w+)\s*\.\s*(getMethod|getDeclaredMethod|getField|getDeclaredField)\s*\("""
        )
    }
}
