package io.github.nexalloy.revanced.sudoku

import io.github.nexalloy.revanced.sudoku.ads.bannerspace.SudokuReclaimBannerSpace
import io.github.nexalloy.revanced.sudoku.ads.disableadsdk.SudokuDisableAdSdk
import io.github.nexalloy.revanced.sudoku.ads.instantrewards.SudokuInstantRewards
import io.github.nexalloy.revanced.sudoku.ads.removeads.SudokuRemoveAds
import io.github.nexalloy.revanced.sudoku.privacy.tracking.SudokuDisableTracking

val SudokuPatches = arrayOf(
    SudokuRemoveAds,
    SudokuDisableAdSdk,
    SudokuInstantRewards,
    SudokuReclaimBannerSpace,
    SudokuDisableTracking,
)
