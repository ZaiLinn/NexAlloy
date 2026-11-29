package io.github.nexalloy.revanced.meta.filter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Ported from Threads Sieve (dev.threads.sieve.ScriptFilter).
 * Character evidence, not a claim to infer a writer's locale or identity.
 */
public final class ScriptFilter {
    private final Set<Integer> simplified = new HashSet<>();
    private final Set<Integer> traditional = new HashSet<>();

    public ScriptFilter(InputStream dictionary) throws IOException {
        try (BufferedReader reader =
                     new BufferedReader(new InputStreamReader(dictionary, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#") || !line.contains("\t")) continue;
                String[] parts = line.split("\t", 2);
                int key = parts[0].codePointAt(0);
                boolean different = false, shared = false;
                for (String value : parts[1].trim().split(" +")) {
                    int cp = value.codePointAt(0);
                    if (cp != key) {
                        traditional.add(cp);
                        different = true;
                    } else {
                        shared = true;
                    }
                }
                if (different && !shared) simplified.add(key);
            }
        }
        // Ambiguous characters that occur on both sides are not discriminators.
        Set<Integer> overlap = new HashSet<>(simplified);
        overlap.retainAll(traditional);
        simplified.removeAll(overlap);
        traditional.removeAll(overlap);
    }

    /**
     * Character evidence, not a claim to infer a writer's locale or identity.
     *
     * The OpenCC variant sets overlap heavily with Japanese kanji (shinjitai vs
     * traditional forms share thousands of code points), so a purely set-based
     * check would swallow almost any post that quotes Japanese names or lyrics.
     * Japanese writing always mixes kanji with kana, so a text containing kana
     * is treated as Japanese and never blocked by either script set.
     */
    /**
     * Character evidence, not a claim to infer a writer's locale or identity.
     *
     * Three signals, in order of strength:
     *  1. Kana: Japanese writing always mixes kanji with kana, so a text with kana
     *     is Japanese and never blocked (the OpenCC variant sets overlap heavily
     *     with Japanese kanji and would otherwise swallow any post quoting them).
     *  2. Script-only characters: text with simplified-only or traditional-only
     *     characters is classified by them.
     *  3. Ambiguity: text whose Han characters are all shared by both scripts
     *     (e.g. "打死我也不信") is literally identical in either script. Each
     *     filter claims it unless the OTHER script's characters are present, so
     *     with either filter enabled such posts are blocked, while clearly
     *     opposite-script text stays with its own filter.
     */
    public boolean blocks(CharSequence text, boolean blockSimplified, boolean blockTraditional) {
        if (text == null || (!blockSimplified && !blockTraditional)) return false;
        boolean han = false, simplifiedHit = false, traditionalHit = false;
        for (int i = 0; i < text.length(); ) {
            int cp = Character.codePointAt(text, i);
            i += Character.charCount(cp);
            if (isKana(cp)) return false;
            if (!han && isHan(cp)) han = true;
            if (!simplifiedHit && simplified.contains(cp)) simplifiedHit = true;
            if (!traditionalHit && traditional.contains(cp)) traditionalHit = true;
        }
        if (!han) return false;
        if (blockSimplified && blockTraditional) return true;
        if (blockSimplified) return simplifiedHit || !traditionalHit;
        return traditionalHit || !simplifiedHit;
    }

    private static boolean isKana(int cp) {
        return (cp >= 0x3041 && cp <= 0x30FF) || cp == 0x3005;
    }

    private static boolean isHan(int cp) {
        return Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN;
    }
}
