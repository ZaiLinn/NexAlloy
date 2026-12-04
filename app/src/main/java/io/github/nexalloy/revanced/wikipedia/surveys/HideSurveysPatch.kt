// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/wikipedia/surveys/HideSurveysPatch.kt
package io.github.nexalloy.revanced.wikipedia.surveys

import io.github.nexalloy.patch
import io.github.nexalloy.revanced.wikipedia.shared.setPrefsTrueAtStart

/**
 * Once its "shown" flag is true, the app doesn't show that survey again. R8 inlined the
 * checks and SurveyDialog into their callers, so the flags are set instead. Feedback you
 * send yourself still works.
 */
val HideSurveys = patch(
    name = "Hide surveys",
    description = "Stops the feedback surveys that pop up by themselves: the one about the home feed and " +
        "the one after using Read aloud. Feedback you send yourself still works.",
) {
    setPrefsTrueAtStart(
        listOf(
            "homeFeedSurveyShown",
            "readAloudLeadSectionSurveyShown",
        )
    )
}
