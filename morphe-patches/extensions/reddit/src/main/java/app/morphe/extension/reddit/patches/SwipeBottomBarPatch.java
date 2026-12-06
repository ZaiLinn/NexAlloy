/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5702
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.reddit.patches;

import android.view.View;

import androidx.annotation.Nullable;

import app.morphe.extension.reddit.settings.Settings;
import app.morphe.extension.shared.Logger;

/**
 * Tracks bottom navigation bar visibility and attaches the swipe-to-hide/pin gesture
 * for {@link BottomBarSwipeGesture}.
 */
@SuppressWarnings("unused")
public final class SwipeBottomBarPatch {

    /**
     * Implemented via adapter over Reddit's BottomNavScreen.
     */
    public interface BottomNavScreenAccess {
        void patch_setNavBarShownFraction(float fraction);
    }

    static final float NAV_BAR_FULLY_SHOWN = 1f;

    private static float navBarShownFraction = NAV_BAR_FULLY_SHOWN;

    /**
     * If the current screen shows the navigation bar.
     * Only updated with 2026.47.0 and newer, which hide the bar per screen.
     */
    private static boolean showBottomNav = true;

    private SwipeBottomBarPatch() {
    }

    /**
     * @return If this patch was included during patching.
     */
    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false; // Modified during patching.
    }

    /**
     * Records the effective shown fraction of the bottom navigation bar.
     */
    public static void onNavBarShownFraction(float shownFraction) {
        navBarShownFraction = shownFraction;
    }

    /**
     * Injection point (Reddit 2026.47.0+).
     *
     * @param show If the current screen shows the bottom navigation bar.
     */
    public static void setShowBottomNav(boolean show) {
        showBottomNav = show;
    }

    /**
     * Injection point. Called when BottomNavScreen attaches to a view.
     */
    public static void onBottomNavScreenAttached(BottomNavScreenAccess screen, @Nullable View view) {
        if (!Settings.SWIPE_BOTTOM_BAR.get()) {
            return;
        }

        try {
            if (view != null) {
                BottomBarSwipeGesture.onBottomNavAttached(screen, view);
            }
        } catch (Exception ex) {
            Logger.printException(() -> "onBottomNavScreenAttached failure", ex);
        }
    }

    static float getLastShownFraction() {
        return navBarShownFraction;
    }

    static boolean isBottomNavShownOnScreen() {
        return showBottomNav;
    }
}
