package io.github.nexalloy.revanced.twitter.timeline

import io.github.nexalloy.patch

/**
 * Hides timeline posts whose text contains Han characters, including traditional
 * Chinese and Japanese kanji. The post that owns an opened conversation is always kept,
 * so a thread opened deliberately never collapses to nothing.
 */
val XFilterChineseTimelinePosts = patch(
    name = "Filter Chinese posts",
    description = "Hides timeline posts that contain Han characters, including " +
        "traditional Chinese and Japanese kanji.",
) {
    XTimelineFilter.filterChinese = true
    installXTimelineFilter()
}
