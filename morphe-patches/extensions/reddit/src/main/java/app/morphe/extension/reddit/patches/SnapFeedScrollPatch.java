/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5902
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.reddit.patches;

import android.content.res.Resources;
import android.util.SparseIntArray;

import androidx.annotation.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.reddit.patches.VolumeKeyNavigationPatch.FeedEntry;
import app.morphe.extension.reddit.patches.VolumeKeyNavigationPatch.LazyListItem;
import app.morphe.extension.reddit.patches.VolumeKeyNavigationPatch.LazyListState;
import app.morphe.extension.reddit.settings.Settings;
import app.morphe.extension.shared.Logger;

@SuppressWarnings("unused")
public final class SnapFeedScrollPatch {

    public interface FlingAnimation {
        Object patch_getScrollableState();
    }

    public interface DefaultFlingBehavior {
        Object patch_newSnapFlingBehavior(Object provider, float dampingRatio, float stiffness);
    }

    /**
     * Snap layout provider of the snap fling. The patch adds Compose's provider interface to it
     * (or passes a dynamic proxy in runtime hooks).
     */
    public static final class SnapLayoutProvider {
    }

    /**
     * Item sizes and spacing of a feed, to find the top of a previous post that is no longer visible.
     */
    private static final class FeedLayout {
        final SparseIntArray itemSizes = new SparseIntArray();
        int itemSpacing;
    }

    private static final float FLICK_MIN_VELOCITY_DP = 400f;
    private static final float SNAP_DAMPING_RATIO = 1f;
    private static final float SNAP_STIFFNESS = 400f;
    private static final int FEED_ALIGNMENT_TOLERANCE_PX = 1;

    private static final Map<Object, Object> snapBehaviors = new WeakHashMap<>();
    private static final Map<Object, FeedLayout> feedLayouts = new WeakHashMap<>();
    /**
     * List states of custom feeds, which are not tracked by 'Volume key navigation'.
     * Maps the raw host LazyListState to its LazyListState adapter (or itself).
     */
    private static final Map<Object, LazyListState> customFeedStates = new WeakHashMap<>();
    /**
     * List states of post screens, which show the comments in a feed list.
     */
    private static final Map<Object, Boolean> postListStates = new WeakHashMap<>();
    private static final SnapLayoutProvider provider = new SnapLayoutProvider();

    /**
     * Distance to the target post of the fling that is starting.
     */
    private static float pendingSnapOffset;

    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false; // Modified during patching.
    }

    /**
     * Injection point. Called when the feed of a custom feed is composed.
     */
    public static void onCustomFeedListState(Object state) {
        try {
            if (Settings.SNAP_FEED_SCROLL.get() && state instanceof LazyListState listState) {
                Object rawState = listState.patch_getRawState();
                if (rawState != null) {
                    synchronized (customFeedStates) {
                        customFeedStates.put(rawState, listState);
                    }
                }
            }
        } catch (Exception ex) {
            Logger.printException(() -> "onCustomFeedListState failure", ex);
        }
    }

    /**
     * Injection point. Called when the list of a post screen is composed.
     */
    public static void onPostListState(Object state) {
        try {
            if (Settings.SNAP_FEED_SCROLL.get() && state != null) {
                Object rawState = state instanceof LazyListState listState
                        ? listState.patch_getRawState()
                        : state;
                if (rawState != null) {
                    synchronized (postListStates) {
                        postListStates.put(rawState, Boolean.TRUE);
                    }
                }
            }
        } catch (Exception ex) {
            Logger.printException(() -> "onPostListState failure", ex);
        }
    }

    /**
     * Injection point.
     */
    public static float getSnapOffset(float velocity) {
        return pendingSnapOffset;
    }

    /**
     * Injection point.
     */
    public static float getApproachOffset(float velocity, float decayOffset) {
        // No decay coasting, snap directly to the target post.
        return 0f;
    }

    /**
     * Injection point.
     *
     * @return The fling behavior to use, a snap fling behavior if the fling is on a feed.
     */
    public static Object getFlingBehavior(FlingAnimation fling, Object behavior, float velocity) {
        return getFlingBehavior(fling, behavior, behavior, velocity, provider);
    }

    /**
     * Runtime-hook entry point allowing a separate host behavior key and a host-classloader
     * SnapLayoutInfoProvider proxy.
     */
    public static Object getFlingBehavior(
            FlingAnimation fling,
            Object rawBehavior,
            Object behaviorAdapter,
            float velocity,
            Object snapProvider
    ) {
        try {
            if (!Settings.SNAP_FEED_SCROLL.get() || !(behaviorAdapter instanceof DefaultFlingBehavior defaultBehavior)) {
                return rawBehavior;
            }

            final float density = Resources.getSystem().getDisplayMetrics().density;
            if (Math.abs(velocity) < FLICK_MIN_VELOCITY_DP * density) {
                return rawBehavior;
            }

            Object scrollableState = fling.patch_getScrollableState();
            if (scrollableState == null) {
                return rawBehavior;
            }
            synchronized (postListStates) {
                if (postListStates.containsKey(scrollableState)) {
                    return rawBehavior;
                }
            }

            FeedEntry feed = VolumeKeyNavigationPatch.getFeed(scrollableState);
            final LazyListState state;
            final float contentOffsetTop;
            final boolean customFeed;
            if (feed != null) {
                state = feed.get();
                contentOffsetTop = feed.contentOffsetTop;
                customFeed = false;
            } else {
                LazyListState customState;
                synchronized (customFeedStates) {
                    customState = customFeedStates.get(scrollableState);
                }
                if (customState != null) {
                    state = customState;
                    contentOffsetTop = 0;
                    customFeed = true;
                } else {
                    return rawBehavior;
                }
            }
            if (state == null || state.patch_getRawState() == null) {
                return rawBehavior;
            }

            List<?> items = state.patch_getVisibleItems();
            if (items.isEmpty()) {
                return rawBehavior;
            }

            final int viewportStart = state.patch_getViewportStart();
            // Top of a post when the top bar is shown, and when it is hidden.
            final int shownTop = viewportStart + Math.round(contentOffsetTop * density);
            // Top bar of a custom feed is above the feed and does not hide.
            final int hiddenTop = customFeed
                    ? shownTop
                    : viewportStart + SeeThroughStatusBarPatch.getFeedTopInset();

            Object layoutKey = state.patch_getRawState();
            FeedLayout layout = feedLayouts.get(layoutKey);
            if (layout == null) {
                layout = new FeedLayout();
                feedLayouts.put(layoutKey, layout);
            }

            // Current post: the last item that starts at or above the top.
            LazyListItem current = null;
            LazyListItem previous = null;
            for (Object object : items) {
                LazyListItem item = (LazyListItem) object;
                final int index = item.patch_getIndex();
                final int offset = item.patch_getOffset();
                layout.itemSizes.put(index, item.patch_getSize());

                if (previous != null && index == previous.patch_getIndex() + 1) {
                    layout.itemSpacing = offset - (previous.patch_getOffset() + previous.patch_getSize());
                }
                previous = item;

                if (offset <= shownTop + FEED_ALIGNMENT_TOLERANCE_PX
                        && (current == null || offset > current.patch_getOffset()
                        || (offset == current.patch_getOffset() && index > current.patch_getIndex()))) {
                    current = item;
                }
            }

            if (current == null) {
                return rawBehavior;
            }

            final int currentIndex = current.patch_getIndex();
            final int currentOffset = current.patch_getOffset();
            final int snapDistance;
            if (velocity > 0f) {
                LazyListItem nextItem = findItem(items, currentIndex + 1);
                final int nextTop = nextItem != null
                        ? nextItem.patch_getOffset()
                        : currentOffset + current.patch_getSize() + layout.itemSpacing;
                // A forward flick hides the top bar of the main feeds, so stop at the top of the feed.
                snapDistance = nextTop - hiddenTop;
            } else if (currentOffset < hiddenTop - FEED_ALIGNMENT_TOLERANCE_PX) {
                // The current post is partly scrolled out of view: snap to its top below the shown top bar.
                snapDistance = currentOffset - shownTop;
            } else if (currentIndex == 0) {
                return rawBehavior;
            } else {
                final int previousIndex = currentIndex - 1;
                LazyListItem previousItem = findItem(items, previousIndex);
                final int sizeIndex = layout.itemSizes.indexOfKey(previousIndex);
                if (previousItem != null) {
                    snapDistance = previousItem.patch_getOffset() - shownTop;
                } else if (sizeIndex >= 0) {
                    final int previousTop = currentOffset - layout.itemSpacing - layout.itemSizes.valueAt(sizeIndex);
                    snapDistance = previousTop - shownTop;
                } else {
                    // Size of the previous post is unknown: jump to it.
                    state.patch_requestScrollToItem(previousIndex, -shownTop);
                    snapDistance = 0;
                }
            }

            // Never snap against the direction of the flick.
            pendingSnapOffset = (velocity > 0f) == (snapDistance > 0) ? snapDistance : 0;

            Object snapBehavior = snapBehaviors.get(rawBehavior);
            if (snapBehavior == null) {
                snapBehavior = defaultBehavior.patch_newSnapFlingBehavior(
                        snapProvider, SNAP_DAMPING_RATIO, SNAP_STIFFNESS);
                snapBehaviors.put(rawBehavior, snapBehavior);
            }
            return snapBehavior;
        } catch (Exception ex) {
            Logger.printException(() -> "getFlingBehavior failure", ex);
            return rawBehavior;
        }
    }

    @Nullable
    private static LazyListItem findItem(List<?> items, int index) {
        for (Object object : items) {
            LazyListItem item = (LazyListItem) object;
            if (item.patch_getIndex() == index) {
                return item;
            }
        }
        return null;
    }
}
