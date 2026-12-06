@file:OptIn(DexKitExperimentalApi::class)

package io.github.nexalloy.revanced.facebook.download

import io.github.nexalloy.morphe.findMethodListDirect
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

/*
 * Anchor sources (GPL-3.0), credited and then verified against the exact host
 * com.facebook.katana_588.0.0.42.55.apk with unzip + dexdump -d:
 *  - Hushfacebook patches/.../downloads/video/Fingerprints.kt (VideoFeedStoryMenuHelper)
 *  - Hushfacebook patches/.../downloads/reel/ReelMoreSheet.kt (fds_control_clear_mode)
 *  - Hushfacebook patches/.../downloads/story/Fingerprints.kt (StoryViewerMoreButtonCallback)
 * Obfuscated LX/... names are deliberately never used here.
 */
internal const val FEED_MENU_ANCHOR = "VideoFeedStoryMenuHelper"
internal const val REEL_ROW_ANCHOR = "fds_control_clear_mode"
internal const val STORY_MENU_CLASS =
    "com.facebook.stories.viewer.ui.buckets.regular.topbar.menu.StoryViewerMoreButtonCallback"
internal const val PLAYER_ORIGIN = "com.facebook.video.common.playerorigin.PlayerOrigin"
internal const val GRAPHQL_STORY = "com.facebook.graphql.model.GraphQLStory"
internal const val IMMUTABLE_BUILDER = "com.google.common.collect.ImmutableList\$Builder"

private fun callable(method: MethodData): Boolean =
    method.name != "<init>" && method.name != "<clinit>" &&
        !Modifier.isAbstract(method.modifiers)

// classes13.dex: X.0QmW.BHQ holds FEED_MENU_ANCHOR and takes
// (Menu, View, X.02df, X.0MEM, X.04I3, X.02iu, PlayerOrigin)V. GraphQLStory is
// renamed to X.02iu on 588, so never match it by its source name here.
internal val feedVideoMenus = findMethodListDirect {
    findMethod {
        matcher {
            usingStrings(FEED_MENU_ANCHOR)
            returnType("void")
            paramCount(7)
        }
    }.filter {
        callable(it) && it.paramTypeNames[0] == "android.view.Menu" &&
            it.paramTypeNames.last() == PLAYER_ORIGIN
    }
}

// classes16.dex: the fds_control_clear_mode row is built by a static method;
// its one static caller adds that row to the sheet's List and receives the
// reel's player state. The caller is found through the row builder's descriptor,
// so no obfuscated class or method name is written down.
internal val reelMoreSheetRows = findMethodListDirect {
    val rowBuilders = findMethod { matcher { usingStrings(REEL_ROW_ANCHOR) } }
        .filter { callable(it) && it.paramCount == 4 && it.returnType?.descriptor?.startsWith("L") == true }
    rowBuilders.flatMap { builder ->
        findMethod {
            matcher {
                addInvoke(builder.descriptor)
                returnType("void")
                paramCount(10)
            }
        }
    }.filter {
        callable(it) && it.paramTypeNames.contains("java.util.List") &&
            it.paramTypeNames.contains(PLAYER_ORIGIN)
    }
}

// classes6.dex: StoryViewerMoreButtonCallback.A07 adds rows for every story
// (Context, FbUserSession, ..., ImmutableList.Builder, boolean)V. Unlike A08 it
// is not behind the "is this story mine" capability check.
internal val storyMenuRowBuilders = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass { className(STORY_MENU_CLASS) }
            returnType("void")
            paramCount(5)
        }
    }.filter {
        callable(it) && it.declaredClassName == STORY_MENU_CLASS &&
            it.paramTypeNames[0] == "android.content.Context" &&
            it.paramTypeNames[3] == IMMUTABLE_BUILDER &&
            it.paramTypeNames[4] == "boolean"
    }
}
