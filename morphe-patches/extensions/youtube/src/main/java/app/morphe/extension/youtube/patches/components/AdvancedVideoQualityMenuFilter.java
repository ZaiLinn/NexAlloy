package app.morphe.extension.youtube.patches.components;

import app.morphe.extension.shared.patches.components.BufferAsciiStrings;
import app.morphe.extension.shared.patches.components.ByteArrayFilterGroup;
import app.morphe.extension.shared.patches.components.ContextInterface;
import app.morphe.extension.shared.patches.components.Filter;
import app.morphe.extension.shared.patches.components.StringFilterGroup;
import app.morphe.extension.youtube.patches.playback.quality.AdvancedVideoQualityMenuPatch;
import app.morphe.extension.youtube.settings.Settings;

/**
 * LithoFilter for {@link AdvancedVideoQualityMenuPatch}.
 */
@SuppressWarnings("unused")
public final class AdvancedVideoQualityMenuFilter extends Filter {
    private static final int ITEM_LIST_PATH_SEPARATORS = 3;
    private static final int ITEM_PATH_SEPARATORS = 5;
    public static volatile int advancedQualityItemIndex = -1;
    public static volatile int qualityItemCount;

    private final boolean modern;
    private final ByteArrayFilterGroup qualityItem = new ByteArrayFilterGroup(
            null, "quick_quality_sheet_content_option_key_");
    private final ByteArrayFilterGroup advancedQualityItem = new ByteArrayFilterGroup(
            null, "quick_quality_sheet_content_option_key_3");

    /**
     * Only the components of the quality menu of the player are matched, and these only exist on the watch page.
     */
    @Override
    public boolean isWatchPageOnly() {
        return !modern;
    }

    // Must be volatile or synchronized, as litho filtering runs off main thread
    // and this field is then access from the main thread.
    public static volatile boolean isVideoQualityMenuVisible;

    public AdvancedVideoQualityMenuFilter() {
        this(false);
    }

    public AdvancedVideoQualityMenuFilter(boolean modern) {
        this.modern = modern;
        addPathCallbacks(new StringFilterGroup(
                Settings.ADVANCED_VIDEO_QUALITY_MENU,
                "quick_quality_sheet_content.e"
        ));
    }

    @Override
    public boolean isFiltered(ContextInterface contextInterface,
                              String identifier,
                              String accessibility,
                              CharSequence path,
                              byte[] buffer,
                              BufferAsciiStrings asciiStrings,
                              StringFilterGroup matchedGroup,
                              FilterContentType contentType,
                              int contentIndex) {
        if (modern) {
            int separators = 0;
            for (int i = contentIndex; i < path.length(); i++) {
                if (path.charAt(i) == '|') separators++;
            }
            if (separators == ITEM_LIST_PATH_SEPARATORS) {
                advancedQualityItemIndex = -1;
                qualityItemCount = 0;
            } else if (separators == ITEM_PATH_SEPARATORS && qualityItem.check(buffer).isFiltered()) {
                int itemIndex = qualityItemCount++;
                if (advancedQualityItem.check(buffer).isFiltered()) {
                    advancedQualityItemIndex = itemIndex;
                }
            }
        } else {
            isVideoQualityMenuVisible = true;
        }

        return false;
    }
}
