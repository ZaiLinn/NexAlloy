// Adapted from SysAdminDoc/HushPinterest (GPL-3.0):
// patches/src/main/kotlin/app/morphe/patches/pinterest/ads/FilterFeedPatch.kt and
// extensions/pinterest/src/main/java/app/hushpinterest/extension/pinterest/ads/VideoPins.java.
//
// Runtime port of the "Filter feed" video sub-feature only: pins that play a video leave the
// same feed/search batches PinterestHideAds works on, by what the pin itself says, never by
// looking at its media. A pin is a video when Pinterest marks it is_video, when its videos
// carry any entry in video_list (a stream-only pin has nothing else, and is_video can be left
// out), or when it's an idea pin whose story_pin_data gives a running time above zero, since an
// idea pin keeps its video in its pages. A GIF is an image to Pinterest, so it stays, and so do
// photos, idea pins of still pages and anything that isn't a pin. A Number running time (the
// search GraphQL -> legacy conversion) counts too, with the donor's digit rule kept for text.
//
// Cut, per NexAlloy's on/off patch rule (no settings UI): the donor's custom muted-words list
// has no fixed default a pure toggle could stand for, and the donor's saved-pins, seen-pins and
// home-suggestion sub-features are settings-driven switches outside this task's scope.
package io.github.nexalloy.revanced.pinterest

import io.github.nexalloy.patch

private const val IS_VIDEO = "is_video"
private const val VIDEOS = "videos"
private const val VIDEO_LIST = "video_list"
private const val STORY = "story_pin_data"
private const val STORY_DURATION = "total_video_duration"

/** [model]'s field named [json], or null when it has none or the model is null (donor VideoPins.nested). */
private fun nestedField(model: Any?, json: String): Any? =
    if (model == null) null
    else pinterestField(pinterestModelFields(model.javaClass), model, json)

/**
 * True for a running time above zero in whatever form it's written ("12.5", "0:13", or a
 * number), the rule PinMedia uses for downloads: for text, a digit from 1 to 9 anywhere. "0",
 * "0.0", blank, words and a negative time don't run (donor VideoPins.runs).
 */
private fun videoRuns(duration: Any?): Boolean {
    if (duration is Number) {
        val seconds = duration.toDouble()
        return seconds > 0.0 && !seconds.isInfinite() && !seconds.isNaN()
    }
    if (duration !is String) return false
    val time = duration.trim()
    if (time.length > 32 || time.startsWith("-")) return false
    return time.any { it in '1'..'9' }
}

val PinterestHideVideoPins = patch(
    name = "Hide video pins",
    description = "Remove pins that play a video from your home feed, search, related pins and boards. " +
        "Photos and GIFs stay. Adapted for Pinterest 14.45.0.",
) {
    val isVideoPin: (Any?) -> Boolean = { pin ->
        pin != null && pinterestModelFields(pin.javaClass).let { fields ->
            pinterestIsPin(fields) && (
                pinterestFieldIsTrue(fields, pin, IS_VIDEO) ||
                    (nestedField(pinterestField(fields, pin, VIDEOS), VIDEO_LIST) as? Map<*, *>)?.isNotEmpty() == true ||
                    videoRuns(nestedField(pinterestField(fields, pin, STORY), STORY_DURATION))
                )
        }
    }
    installPinterestFeedFilter("video") { pin, viewerId ->
        isVideoPin(pin) && !pinterestViewerOwnsPin(pin, viewerId)
    }
}
