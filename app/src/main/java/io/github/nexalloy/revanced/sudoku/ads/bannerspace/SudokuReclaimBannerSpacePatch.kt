// Adapted from browzomje/browzomje-patches (GPL-3.0):
// patches/src/main/kotlin/app/browzomje/patches/easysudoku/ads/banner_space/ReclaimBannerSpacePatch.kt
package io.github.nexalloy.revanced.sudoku.ads.bannerspace

import android.view.ViewGroup
import app.morphe.extension.shared.Logger
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.sudoku.ads.removeads.AdUtilShowBannerFingerprint
import io.github.nexalloy.revanced.sudoku.shared.checkSudokuVersion

/**
 * Upstream is a resource patch: it zeroes the `ad_banner_height` dimen (60dp / 90dp, still
 * present in the 5.87.0 resources) so the fixed-height banner FrameLayout — whose parent is
 * `wrap_content` — collapses and the board gets the space back, on all four screens using it
 * (game, tutorial, initial guide, cross-hatching lesson) and every screen-size variant at once.
 *
 * A runtime hook cannot rewrite the host's XML resources, so the port collapses the container
 * at the app's single banner-loading funnel instead: `AdUtil.W(String, ViewGroup)` (5.70: R())
 * is the only method every screen hands its banner container to (verified on 5.87.0: its body
 * loads into the passed container through `jb.b.k(str, viewGroup, "mainPage")`). Zeroing the
 * container's layout height and skipping the load collapses the same strip the dimen patch
 * would collapse; screens that never route a container through the loader (none observed — the
 * upstream author also treated this method as the one banner touchpoint) would keep the strip.
 * Like upstream, this is only useful together with "Remove ads".
 */
private fun collapse(container: ViewGroup) {
    val params = container.layoutParams
    if (params != null) {
        params.height = 0
        container.layoutParams = params
    } else {
        container.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
        )
    }
    container.requestLayout()
}

val SudokuReclaimBannerSpace = patch(
    name = "Reclaim ad banner space",
    description = "Collapses the empty strip the banner used to occupy at the bottom of the " +
        "board, so the puzzle gets the space back instead of staring at a blank rectangle. " +
        "Only useful together with \"Remove ads\". Adapted for Easy Sudoku 5.87.0.",
) {
    checkSudokuVersion()

    // Strict like the upstream `check(zeroed > 0)`: without this hook the strip would stay,
    // so a miss should fail the patch visibly (the executor isolates the failure from the
    // app's other patches).
    AdUtilShowBannerFingerprint.hookMethod {
        before { param ->
            val container = param.args[1] as? ViewGroup ?: return@before
            collapse(container)
            // Skip the original loader entirely: loading a banner into a zero-height
            // container would still make ad-network requests for nothing.
            param.result = null
        }
    }
    Logger.printInfo { "Sudoku: banner container collapsed and loader skipped" }
}
