// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/wikipedia/
package io.github.nexalloy.revanced.wikipedia

import io.github.nexalloy.revanced.wikipedia.donations.HideDonateButtons
import io.github.nexalloy.revanced.wikipedia.donations.HideDonationRequests
import io.github.nexalloy.revanced.wikipedia.experiments.LeaveExperiments
import io.github.nexalloy.revanced.wikipedia.games.HideGames
import io.github.nexalloy.revanced.wikipedia.prompts.HideFeaturePrompts
import io.github.nexalloy.revanced.wikipedia.reading.KeepScreenOn
import io.github.nexalloy.revanced.wikipedia.surveys.HideSurveys
import io.github.nexalloy.revanced.wikipedia.tracking.BlockTracking
import io.github.nexalloy.revanced.wikipedia.tracking.RemoveInstallId

val WikipediaPatches = arrayOf(
    KeepScreenOn,
    HideDonationRequests,
    HideDonateButtons,
    LeaveExperiments,
    HideGames,
    HideFeaturePrompts,
    HideSurveys,
    RemoveInstallId,
    BlockTracking,
)
