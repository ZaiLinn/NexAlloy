/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5614
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.reddit.patches;

import app.morphe.extension.reddit.settings.Settings;

@SuppressWarnings("unused")
public final class SkipMaturePostDialogPatch {
    private static final boolean REMOVE_MATURE_POST_DIALOG = Settings.REMOVE_MATURE_POST_DIALOG.get();

    private SkipMaturePostDialogPatch() {
    }

    /**
     * @return If this patch was included during patching.
     */
    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false; // Modified during patching.
    }

    /**
     * Injection point.
     *
     * @param shownOver18Dialog If the mature post dialog was already shown.
     */
    public static boolean spoofShownOver18Dialog(boolean shownOver18Dialog) {
        return REMOVE_MATURE_POST_DIALOG || shownOver18Dialog;
    }
}
