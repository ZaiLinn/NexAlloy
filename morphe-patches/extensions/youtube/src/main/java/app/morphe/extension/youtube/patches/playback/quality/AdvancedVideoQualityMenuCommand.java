/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * Original hard forked code:
 * https://github.com/ReVanced/revanced-patches/commit/724e6d61b2ecd868c1a9a37d465a688e83a74799
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.extension.youtube.patches.playback.quality;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.youtube.patches.utils.FeedVideoCardsPatch;
import app.morphe.extension.youtube.patches.utils.ProtoNode;
import app.morphe.extension.youtube.settings.Settings;
import app.morphe.extension.youtube.shared.ShortsPlayerState;

/** Opens the advanced quality picker from a player-menu command. */
public final class AdvancedVideoQualityMenuCommand {
    private static final String QUICK_QUALITY_MENU_TEMPLATE = "quick_quality_sheet_content.e";
    private static final int INNERTUBE_COMMAND = 169495254;
    private static final int COMMAND_TRACKING = 2;
    private static final int SHOW_SHEET_COMMAND = 443434441;
    private static final int ELEMENTS_COMMAND = 204158123;
    private static final int SERIAL_COMMAND = 170382656;
    private static final int SERIAL_COMMAND_ENTRY = 1;
    private static final int HIDE_SHEET_COMMAND = 225399221;
    private static final int HIDE_SHEET_ENABLED = 1;
    private static final int VIDEO_QUALITY_PICKER_ENDPOINT = 77611383;
    private static final int ORIGINAL_COMMAND = 1;
    private static final int QUICK_QUALITY_MENU_MODEL = 449854123;
    private static final int QUICK_QUALITY_MENU_PLAYER = 7;
    private static final int QUALITY_LIST_HEADER_MODEL = 449024803;
    private static final int QUALITY_LIST_HEADER_PLAYER = 2;
    private static final int SHORTS_PLAYER = 2;

    @Nullable
    private static volatile byte[] shortsQuickQualityMenu;

    @Nullable
    public static byte[] rememberShortsQuickQualityMenu(@Nullable byte[] bytes) {
        if (bytes == null || !Settings.ADVANCED_VIDEO_QUALITY_MENU.get()
                || ShortsPlayerState.isOpen()) return bytes;

        try {
            if (FeedVideoCardsPatch.getElementText(bytes).contains(QUICK_QUALITY_MENU_TEMPLATE)) {
                byte[] command = quickQualityCommandForShorts(bytes);
                if (command != null) shortsQuickQualityMenu = command;
            }
        } catch (Exception ex) {
            Logger.printException(() -> "rememberShortsQuickQualityMenu failure", ex);
        }
        return bytes;
    }

    @Nullable
    public static byte[] getShortsQuickQualityMenu() {
        return shortsQuickQualityMenu;
    }

    @Nullable
    static byte[] quickQualityCommandForShorts(byte[] bytes) throws IOException {
        List<ProtoNode> element = ProtoNode.parse(bytes);
        ProtoNode command = element == null ? null : findQuickQualityCommand(element);
        if (command == null || !selectShortsPlayer(command.children,
                QUICK_QUALITY_MENU_MODEL, QUICK_QUALITY_MENU_PLAYER)) return null;

        selectShortsPlayer(command.children, QUALITY_LIST_HEADER_MODEL, QUALITY_LIST_HEADER_PLAYER);
        return ProtoNode.write(command.children);
    }

    @Nullable
    private static ProtoNode findQuickQualityCommand(List<ProtoNode> message) {
        for (ProtoNode node : message) {
            if (node.children == null || node.getFieldNumber() == VIDEO_QUALITY_PICKER_ENDPOINT) continue;
            ProtoNode command = findQuickQualityCommand(node.children);
            if (command != null) return command;
            for (ProtoNode field : node.children) {
                if (field.getFieldNumber() == SHOW_SHEET_COMMAND && containsQuickQualityTemplate(field)) {
                    return node;
                }
            }
        }
        return null;
    }

    private static boolean selectShortsPlayer(List<ProtoNode> command, int modelField, int playerField) {
        boolean changed = false;
        for (ProtoNode model : ProtoNode.findMessages(command, modelField)) {
            ProtoNode player = ProtoNode.field(model.children, playerField);
            if (player != null && player.getVarint() != null) {
                player.setVarint(SHORTS_PLAYER);
                changed = true;
            }
        }
        return changed;
    }

    // Adapted from Morphe a287c9e. The picker endpoint lets the current player open its own menu.
    @Nullable
    public static byte[] openQualityMenuOfPlayer(@Nullable byte[] bytes) {
        if (bytes == null || !Settings.ADVANCED_VIDEO_QUALITY_MENU.get()) return bytes;
        try {
            if (FeedVideoCardsPatch.getElementText(bytes).contains(QUICK_QUALITY_MENU_TEMPLATE)) {
                List<ProtoNode> element = ProtoNode.parse(bytes);
                if (element != null && replaceQuickQualityMenu(element)) return ProtoNode.write(element);
            }
        } catch (Exception ex) {
            Logger.printException(() -> "openQualityMenuOfPlayer failure", ex);
        }
        return bytes;
    }

    static boolean replaceQuickQualityMenu(List<ProtoNode> message) throws IOException {
        boolean replaced = false;
        for (ProtoNode node : message) {
            if (node.children == null || node.getFieldNumber() == VIDEO_QUALITY_PICKER_ENDPOINT) continue;
            if (replaceQuickQualityMenu(node.children)) {
                // Prefer the innermost command. An outer sheet can contain the whole player menu.
                replaced = true;
            } else if (node.getFieldNumber() == INNERTUBE_COMMAND && showsQuickQualityMenu(node.children)) {
                ProtoNode tracking = ProtoNode.field(node.children, COMMAND_TRACKING);
                // Keep the original command for code that recognizes the quality item in its bytes.
                byte[] picker = ProtoNode.encodeMessage(INNERTUBE_COMMAND,
                        ProtoNode.encodeMessage(VIDEO_QUALITY_PICKER_ENDPOINT,
                                ProtoNode.encodeMessage(ORIGINAL_COMMAND, node.getPayload())));
                byte[] hideSheet = ProtoNode.encodeMessage(HIDE_SHEET_COMMAND,
                        ProtoNode.encode(output -> output.writeBool(HIDE_SHEET_ENABLED, true)));
                byte[] commands = ProtoNode.encodeMessage(ELEMENTS_COMMAND,
                        ProtoNode.encodeMessage(SERIAL_COMMAND, ProtoNode.concat(
                                ProtoNode.encodeMessage(SERIAL_COMMAND_ENTRY, hideSheet),
                                ProtoNode.encodeMessage(SERIAL_COMMAND_ENTRY, picker))));
                node.setPayload(tracking == null ? commands : ProtoNode.concat(
                        ProtoNode.encodeMessage(COMMAND_TRACKING, tracking.getPayload()), commands));
                replaced = true;
            }
        }
        return replaced;
    }

    private static boolean showsQuickQualityMenu(List<ProtoNode> message) {
        for (ProtoNode node : message) {
            if (node.getFieldNumber() == SHOW_SHEET_COMMAND) {
                if (containsQuickQualityTemplate(node)) return true;
            } else if (node.children != null && node.getFieldNumber() != INNERTUBE_COMMAND
                    && node.getFieldNumber() != VIDEO_QUALITY_PICKER_ENDPOINT && showsQuickQualityMenu(node.children)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsQuickQualityTemplate(ProtoNode node) {
        if (node.children == null) {
            return new String(node.getPayload(), StandardCharsets.ISO_8859_1).contains(QUICK_QUALITY_MENU_TEMPLATE);
        }
        for (ProtoNode child : node.children) {
            if (child.getFieldNumber() != INNERTUBE_COMMAND && child.getFieldNumber() != VIDEO_QUALITY_PICKER_ENDPOINT
                    && containsQuickQualityTemplate(child)) return true;
        }
        return false;
    }
}
