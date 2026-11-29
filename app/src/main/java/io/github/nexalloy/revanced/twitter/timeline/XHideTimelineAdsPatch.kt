package io.github.nexalloy.revanced.twitter.timeline

import io.github.nexalloy.patch

val XHideTimelineAds = patch(
    name = "Hide promoted posts",
    description = "Filters promoted, RTB and Jetfuel ads out of the home timeline and " +
        "post conversations, including ad modules and carousels.",
) {
    XTimelineFilter.filterPromoted = true
    installXTimelineFilter()
}
