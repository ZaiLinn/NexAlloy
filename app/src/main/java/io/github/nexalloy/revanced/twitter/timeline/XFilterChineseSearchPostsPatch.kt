package io.github.nexalloy.revanced.twitter.timeline

import io.github.nexalloy.patch

val XFilterChineseSearchPosts = patch(
    name = "Filter Chinese search results",
    description = "Hides posts containing Han characters in Top, Latest and Media search results. " +
        "Controlled separately from the home and conversation filter. Includes traditional Chinese and Japanese kanji.",
) {
    XTimelineFilter.filterSearchChinese = true
    installXTimelineFilter()
}
