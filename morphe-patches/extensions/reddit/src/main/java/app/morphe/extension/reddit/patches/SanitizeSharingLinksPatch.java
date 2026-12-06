/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.reddit.patches;

import android.net.Uri;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.morphe.extension.reddit.settings.Settings;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.settings.Setting;

@SuppressWarnings("unused")
public final class SanitizeSharingLinksPatch {

    public enum ShareLinkDomain {
        REDDIT(null),
        VXREDDIT("vxreddit.com"),
        REDDITEZ("redditez.com"),
        CUSTOM(null);

        @Nullable
        final String domain;

        ShareLinkDomain(@Nullable String domain) {
            this.domain = domain;
        }
    }

    public static final class CustomShareLinkDomainAvailability implements Setting.Availability {
        @Override
        public boolean isAvailable() {
            return Settings.SHARE_LINK_DOMAIN.get() == ShareLinkDomain.CUSTOM;
        }

        @Override
        public List<Setting<?>> getParentSettings() {
            return List.of(Settings.SHARE_LINK_DOMAIN);
        }
    }

    /**
     * Lowercase domain with at least two labels, such as "example.com".
     */
    private static final Pattern DOMAIN_PATTERN = Pattern.compile(
            "[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+");

    /**
     * Tracking query parameters removed from Reddit links by {@link #cleanShareText(String)}.
     * Unlike the formatter hook, which strips the whole query, this fallback only removes
     * these known tracking parameters and leaves every other parameter byte-identical.
     */
    private static final Set<String> REMOVED_QUERY_KEYS = new HashSet<>(Arrays.asList(
            "share_id", "p", "ref", "ref_source", "ref_campaign", "correlation_id",
            "_branch_match_id", "_branch_referrer", "$deep_link", "$3p"));

    /**
     * Links in prose pick up trailing punctuation, which is not part of the link and must
     * stay in the text.
     */
    private static final String TRAILING_PUNCTUATION = ".,;:!?)]}\"'";

    /**
     * An http(s) link ends at the first whitespace or angle bracket or quote.
     */
    private static final Pattern URL_PATTERN = Pattern.compile("https?://[^\\s<>\"']+");

    /**
     * @return If this patch was included during patching.
     */
    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false;  // Modified during patching.
    }

    /**
     * Injection point.
     *
     * @return The link with its Reddit host replaced by the selected share link domain.
     */
    public static String changeShareDomain(String url) {
        return changeShareDomain(url, getShareDomain());
    }

    private static String changeShareDomain(String url, @Nullable String domain) {
        try {
            if (domain == null) {
                return url;
            }

            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            if (host != null && isRedditHost(host.toLowerCase(Locale.ROOT))) {
                List<String> path = uri.getPathSegments();
                if (path.size() >= 4 && "r".equals(path.get(0)) && "s".equals(path.get(2))) {
                    return url; // The redirect belongs to Reddit and cannot be mirrored.
                }
                return uri.buildUpon().authority(domain).build().toString();
            }
        } catch (Exception ex) {
            Logger.printException(() -> "changeShareDomain failure", ex);
        }

        return url;
    }

    /**
     * Injection point.
     */
    public static boolean stripQueryParameters() {
        return Settings.SANITIZE_SHARING_LINKS.get();
    }

    /**
     * Injection point.
     * Short links (/r/subreddit/s/id) redirect to the full link with a unique share_id.
     */
    public static boolean disableShortLinks() {
        return Settings.SANITIZE_SHARING_LINKS.get() || getShareDomain() != null;
    }

    /**
     * @return The domain shared links use, or null to keep the Reddit domain.
     */
    @Nullable
    private static String getShareDomain() {
        ShareLinkDomain selected = Settings.SHARE_LINK_DOMAIN.get();
        if (selected == ShareLinkDomain.CUSTOM) {
            return parseCustomDomain(Settings.SHARE_LINK_CUSTOM_DOMAIN.get());
        }
        return selected.domain;
    }

    /**
     * @param text A domain such as "example.com". A scheme and a path are allowed and ignored.
     * @return The lowercase domain, or null if the text is not a domain or is a Reddit domain.
     */
    @Nullable
    private static String parseCustomDomain(String text) {
        String value = text.trim();
        if (!value.contains("://")) {
            value = "https://" + value;
        }

        String host = Uri.parse(value).getHost();
        if (host != null) {
            host = host.toLowerCase(Locale.ROOT);
            if (DOMAIN_PATTERN.matcher(host).matches() && !isRedditHost(host)) {
                return host;
            }
        }

        Logger.printDebug(() -> "Ignoring invalid custom share link domain: " + text);
        return null;
    }

    private static boolean isRedditHost(String host) {
        return "reddit.com".equals(host) || host.endsWith(".reddit.com");
    }

    /**
     * Injection point.
     * Fallback for share paths that bypass the link formatter (clipboard, ACTION_SEND
     * extras): applies the selected domain and removes known tracking query parameters
     * from Reddit links inside {@code text}.
     *
     * @return The updated text, or the original object if no link was changed.
     */
    public static String cleanShareText(String text) {
        boolean stripQuery = stripQueryParameters();
        String domain = getShareDomain();
        if (text == null || (!stripQuery && domain == null)) {
            return text;
        }

        Matcher matcher = URL_PATTERN.matcher(text);
        StringBuilder result = null;
        int copiedUpTo = 0;
        while (matcher.find()) {
            int linkEnd = matcher.end();
            while (linkEnd > matcher.start()
                    && TRAILING_PUNCTUATION.indexOf(text.charAt(linkEnd - 1)) >= 0) {
                linkEnd--;
            }
            String originalLink = text.substring(matcher.start(), linkEnd);
            String withoutTracking = stripQuery ? cleanRedditUrl(originalLink) : null;
            String cleanedLink = changeShareDomain(
                    withoutTracking == null ? originalLink : withoutTracking, domain);
            if (cleanedLink.equals(originalLink)) {
                continue;
            }

            if (result == null) {
                result = new StringBuilder(text.length());
            }
            result.append(text, copiedUpTo, matcher.start()).append(cleanedLink);
            copiedUpTo = linkEnd;
        }
        if (result == null) {
            return text;
        }

        result.append(text, copiedUpTo, text.length());
        return result.toString();
    }

    /**
     * @return The link without its tracking query parameters, or {@code null} if it is
     *         not a Reddit link or holds no parameter to remove.
     */
    private static String cleanRedditUrl(String url) {
        int hostStart = url.indexOf("://") + 3;
        int hostEnd = hostStart;
        while (hostEnd < url.length()) {
            char c = url.charAt(hostEnd);
            if (c == '/' || c == '?' || c == '#' || c == ':') {
                break;
            }
            hostEnd++;
        }

        String host = url.substring(hostStart, hostEnd).toLowerCase(Locale.ROOT);
        if (!host.equals("reddit.com") && !host.equals("redd.it")
                && !host.endsWith(".reddit.com") && !host.endsWith(".redd.it")) {
            return null;
        }

        int queryStart = url.indexOf('?', hostEnd);
        int fragmentStart = url.indexOf('#', hostEnd);
        if (queryStart < 0 || (fragmentStart >= 0 && fragmentStart < queryStart)) {
            return null; // No query, or the '?' belongs to the fragment.
        }
        int queryEnd = fragmentStart >= 0 ? fragmentStart : url.length();

        String[] parameters = url.substring(queryStart + 1, queryEnd).split("&", -1);
        StringBuilder kept = new StringBuilder(queryEnd - queryStart);
        boolean changed = false;
        boolean firstKept = true;
        for (String parameter : parameters) {
            int valueStart = parameter.indexOf('=');
            String key = percentDecode(valueStart >= 0 ? parameter.substring(0, valueStart) : parameter);
            if (REMOVED_QUERY_KEYS.contains(key) || key.startsWith("utm_")) {
                changed = true;
                continue;
            }
            // The separator comes before every kept parameter but the first, so an
            // empty parameter ("a&&b") keeps its place.
            if (!firstKept) {
                kept.append('&');
            }
            kept.append(parameter);
            firstKept = false;
        }
        if (!changed) {
            return null;
        }

        return url.substring(0, queryStart)
                + (kept.length() > 0 ? "?" + kept : "")
                + url.substring(queryEnd);
    }

    /**
     * @return The key with its percent escapes decoded, so an encoded key like
     *         {@code %24deep_link} is recognized too.
     */
    private static String percentDecode(String key) {
        if (key.indexOf('%') < 0) {
            return key;
        }

        StringBuilder decoded = new StringBuilder(key.length());
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (c == '%' && i + 2 < key.length()) {
                int high = Character.digit(key.charAt(i + 1), 16);
                int low = Character.digit(key.charAt(i + 2), 16);
                if (high >= 0 && low >= 0) {
                    decoded.append((char) ((high << 4) | low));
                    i += 2;
                    continue;
                }
            }
            decoded.append(c);
        }
        return decoded.toString();
    }
}
