/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/6098
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.reddit.patches;

import android.app.DownloadManager;
import android.net.Uri;
import android.os.Environment;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import app.morphe.extension.reddit.settings.Settings;
import app.morphe.extension.reddit.utils.DownloadPathPattern;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.Utils;

/**
 * Reddit shows Download for a video only if the server gives the video a download url,
 * which it does not for the videos of some subreddits.
 * The packaged mp4 of the video, which has its audio, is downloaded instead.
 * <p>
 * The viewer of videos in comments has no Download at all, so a Download item is added to its menu.
 * The item sends a video click event with the video url, which is handled here instead.
 * The url is in the media id of the event, because the event is parcelable and may not be the same instance.
 */
@SuppressWarnings("unused")
public final class AllowVideoDownloadsPatch {

    /**
     * Prefix of the media id of the click event of the Download item, followed by the video url.
     */
    public static final String DOWNLOAD_EVENT_PREFIX = "morphe-download:";

    private static final String VIDEO_EXTENSION = ".mp4";

    /**
     * Download is added before these items.
     */
    private static final String[] ITEMS_AFTER_DOWNLOAD = {
            "$OnBlockCommentAuthorClicked",
            "$OnReportCommentClicked"
    };

    /**
     * Url of the comment video whose menu is being created.
     */
    @Nullable
    private static volatile String menuVideoUrl;

    /**
     * @return If this patch was included during patching.
     */
    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false; // Modified during patching.
    }

    /**
     * Replaces the result of {@code RedditVideo.getDownloadUrl()}.
     *
     * @param original    The download url of the video, which is empty or null if it has none.
     * @param packagedUrl The packaged MP4 url of the video.
     */
    @Nullable
    public static String getDownloadUrl(@Nullable String original, @Nullable String packagedUrl) {
        try {
            if (!Settings.ALLOW_VIDEO_DOWNLOADS.get() || !TextUtils.isEmpty(original)) return original;
            return TextUtils.isEmpty(packagedUrl) ? original : packagedUrl;
        } catch (Exception ex) {
            Logger.printException(() -> "getDownloadUrl failure", ex);
        }

        return original;
    }

    /**
     * Called when the menu of the comment video viewer opens, before its items are created.
     *
     * @param legacyUrl The legacy video url of the page, or null for non-video pages.
     */
    public static void setMenuVideoUrl(@Nullable String legacyUrl) {
        try {
            menuVideoUrl = null;
            if (!Settings.ALLOW_VIDEO_DOWNLOADS.get()) return;

            if (isVideoFile(legacyUrl)) {
                menuVideoUrl = legacyUrl;
            }
        } catch (Exception ex) {
            Logger.printException(() -> "setMenuVideoUrl failure", ex);
        }
    }

    /**
     * Consumes the pending comment video url for menu item creation, or null if none.
     */
    @Nullable
    public static String consumeMenuVideoUrl() {
        String url = menuVideoUrl;
        menuVideoUrl = null;
        return url;
    }

    /**
     * @return The localized label for the Download menu item.
     */
    public static String getDownloadActionLabel() {
        return ResourceUtils.getString("action_download");
    }

    /**
     * @return The index before Block and Report, or the end of the menu.
     */
    public static int getDownloadItemIndex(List<?> items, EventClassNameReader eventClassNameReader) {
        for (int i = 0, size = items.size(); i < size; i++) {
            String eventClass = eventClassNameReader.getEventClassName(items.get(i));
            if (eventClass != null) {
                for (String suffix : ITEMS_AFTER_DOWNLOAD) {
                    if (eventClass.endsWith(suffix)) return i;
                }
            }
        }
        return items.size();
    }

    public interface EventClassNameReader {
        @Nullable
        String getEventClassName(@Nullable Object item);
    }

    /**
     * Called with the media id of a video click event of the comment video viewer.
     *
     * @return If the event is a click of the Download item, which is then handled here.
     */
    public static boolean handleEvent(@Nullable String mediaId) {
        try {
            if (mediaId == null || !mediaId.startsWith(DOWNLOAD_EVENT_PREFIX)) return false;

            try {
                downloadVideo(mediaId.substring(DOWNLOAD_EVENT_PREFIX.length()));
                Utils.showToastShort(ResourceUtils.getString("download_media_start"));
            } catch (Exception ex) {
                Logger.printException(() -> "downloadVideo failure", ex);
                Utils.showToastLong(ResourceUtils.getString("error_unable_download_media"));
            }
            return true;
        } catch (Exception ex) {
            Logger.printException(() -> "handleEvent failure", ex);
        }

        return false;
    }

    /**
     * Downloads a video like Reddit does, which applies the chosen download location.
     */
    private static void downloadVideo(String url) {
        Uri uri = Uri.parse(url);
        DownloadManager downloadManager = Utils.getContext().getSystemService(DownloadManager.class);
        DownloadManager.Request request = new DownloadManager.Request(uri)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);

        DownloadLocationPatch.onVideoDownload(uri);
        request = DownloadLocationPatch.setDestinationInExternalPublicDir(
                request,
                Environment.DIRECTORY_DOWNLOADS,
                DownloadPathPattern.getRedditFileName(LocalDateTime.now()) + VIDEO_EXTENSION
        );
        DownloadLocationPatch.enqueue(downloadManager, request);
    }

    public static boolean isVideoFile(@Nullable String url) {
        if (url == null) return false;
        try {
            String path = URI.create(url).getPath();
            return path != null && path.toLowerCase(Locale.ROOT).endsWith(VIDEO_EXTENSION);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }
}
