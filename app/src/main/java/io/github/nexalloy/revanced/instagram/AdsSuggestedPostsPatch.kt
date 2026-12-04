// Adapted from SysAdminDoc/HushGram (GPL-3.0):
// patches/src/main/kotlin/app/morphe/patches/instagram/feed/suggested/HideSuggestedPostsPatch.kt
// (the filterSuggestedFeedItems half) and
// patches/src/main/kotlin/app/morphe/patches/instagram/feed/FeedItems.kt
// with the matching extension helper
// extensions/instagram/src/main/java/app/hushgram/extension/instagram/feed/FeedSuggestions.java.
//
// Runtime-hook port for NexAlloy: the build-time patch found Instagram's static feed item parse
// helper (the one every feed reading items calls, found from the feed item parser that holds
// "media_or_ad" and "clips_netego") and passed the helper's answer through FeedSuggestions.filter
// at each of its returns, which answers null for a suggested unit. Here the same helper is found
// the same way and an after-hook answers null instead, and the callers skip a null item exactly
// the way they skip one that didn't parse (verified on 457.0.0.55.73: X.02AP.A02, whose callers
// null-test its answer). The kinds are read the way the extension read them, off the item's enum
// fields by constant name; the build-time patch's requireOneKindField check (exactly one of the
// item's enum types names every kind, and no other names any) runs at install instead, and a build
// where it fails skips the whole filter, logged. The extension's "is the switch on" check is
// dropped: this patch is the switch, so every unit group the build-time patch's filter took
// (suggested accounts, a suggested post, Threads, surveys, story rows, shopping) goes for good.
//
// Not ported: the source patch's other injections (the interest question rows, Home's next page,
// the Suggested for you section header, the caught up card, the Join bar, Explore's shop tiles,
// the product tag indicator, the post type switches, hidden accounts) are each their own source
// file and their own NexAlloy patch; and its "posts Instagram marks as suggestions" removal from
// Following (#989) is left out too, since a runtime port of that needs Home's page tracking and
// the author-following stubs of those other patches. Nothing obfuscated is hard-coded, so no
// version guard; every target fails closed with a log.
package io.github.nexalloy.revanced.instagram

import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.accessFlags
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.strings
import io.github.nexalloy.patch
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Leaves the suggested units out of every feed that reads its items through Instagram's feed item
 * parser: suggested accounts, shops, hashtags and lists, a single suggested post or reel, the
 * Threads units, the survey between posts, rows of story cards and the shopping rows. Posts from
 * accounts you follow stay, and every caller of the parse helper skips a null answer the way it
 * skips one that didn't parse, so answering null for a suggested unit takes it out.
 *
 * One pure switch, no UI: the six unit groups the build-time patch's filter read on six HushGram
 * switches all go together while this patch is on (fixed default). The kinds are compared by the
 * enum constant names Instagram's own JSON names them with, after an install-time check that
 * exactly one of the item's enum types names them all — the check the build-time patch ran before
 * writing anything, so a build where the item's enums moved keeps its suggestions rather than
 * dropping something else.
 */
val InstagramHideSuggestedPosts = patch(
    name = "Hide suggested posts",
    description = "Removes suggested accounts, shops, hashtags and lists, suggested posts and reels, " +
        "Threads units, in-feed surveys, rows of story cards and shopping rows from the feeds that read " +
        "their items through Instagram's feed item parser. Posts from accounts you follow stay.",
    use = false,
) {
    val helper = ::suggestedFeedItemParseHelper.memberOrNull as? Method
    if (helper == null) {
        Logger.printException {
            "NexAlloy IG suggested posts: feed item parse helper not found, suggested units stay"
        }
        return@patch
    }

    // The kinds are read off the item's enum fields by constant name, which only works while one
    // of the item's enum types names them all and none of the others names any — the same
    // requireOneKindField check the build-time patch ran before writing anything.
    val itemClass = helper.returnType
    val enumFields = try {
        itemClass.declaredFields
            .filter { field -> !Modifier.isStatic(field.modifiers) && field.type.isEnum }
            .onEach { it.isAccessible = true }
    } catch (e: Exception) {
        Logger.printException({ "NexAlloy IG suggested posts: reading the feed item's fields failed" }, e)
        emptyList()
    }
    val naming = enumFields.map { it.type }.distinct().map { type ->
        type to SUGGESTED_FEED_UNITS.filter { unit ->
            type.enumConstants?.any { constant -> (constant as? Enum<*>)?.name == unit } == true
        }
    }.filter { it.second.isNotEmpty() }
    if (naming.size != 1 || naming.single().second != SUGGESTED_FEED_UNITS) {
        Logger.printException {
            "NexAlloy IG suggested posts: expected one enum type of the feed item naming every " +
                "suggestion kind, found ${naming.map { "${it.first.name}: ${it.second}" }}, units stay"
        }
        return@patch
    }

    helper.hookMethod {
        after { param ->
            try {
                val item = param.result ?: return@after
                for (field in enumFields) {
                    val kind = (field.get(item) as? Enum<*>)?.name ?: continue
                    if (kind in suggestedFeedUnitNames) {
                        param.result = null
                        return@after
                    }
                }
            } catch (e: Exception) {
                Logger.printException({ "NexAlloy IG suggested posts: filtering a feed item failed" }, e)
            }
        }
    }
    Logger.printInfo { "NexAlloy IG suggested posts: filtering feed items at the parse helper" }
}

/**
 * The feed item kinds this filter takes out, by the enum constant names Instagram's own JSON names
 * them with (FeedSuggestions' ACCOUNT_UNITS, SUGGESTED_POST, THREADS_UNITS, SURVEY_UNITS,
 * STORY_UNITS and SHOPPING_UNITS).
 */
private val SUGGESTED_FEED_UNITS = listOf(
    "SUGGESTED_USERS", "SUGGESTED_TOP_ACCOUNTS", "SUGGESTED_PRODUCERS", "SUGGESTED_PRODUCERS_V2",
    "SUGGESTED_CLOSE_FRIENDS", "SUGGESTED_BUSINESSES", "SUGGESTED_SHOPS", "SUGGESTED_HASHTAGS",
    "SUGGESTED_SHAREABLE_LISTS", "FOLLOW_CHAIN_USERS", "TYA_SUGGESTIONS_IN_FEED_UNIT",
    "EXPLORE_STORY",
    "THREADS_IN_FEED_UNIT", "TIFU_IN_EXPLORE", "EOF_TIFU", "KICKSTART_FEED_UNIT",
    "COMMUNITIES_IN_FEED_UNIT", "SMSL_IN_FEED_UNIT", "LIVE_CHAT_IN_FEED_UNIT", "SPORT_GAME_IN_FEED_UNIT",
    "THREADS_IN_FEED_UNIT_MUSE", "VERTICALS_IN_FEED_UNIT",
    "FEED_SURVEY",
    "STORIES_NETEGO",
    "SHOPPING_RECOMMENDATION_UNIT", "PRODUCT_PIVOTS", "LIVE_SHOPPING_NETEGO",
)

/** The same names as a set, for the per-item check. */
private val suggestedFeedUnitNames = SUGGESTED_FEED_UNITS.toSet()

/** The kind of a row of suggested reels, the field that tells the feed item class from the rest. */
private const val CLIPS_NETEGO = "Lcom/instagram/api/schemas/ClipsNetego;"

// --- fingerprints, verified against 457.0.0.55.73 ---

/**
 * The parser that reads one feed item from Instagram's JSON: the one method holding both the
 * "media_or_ad" key of a post or ad and the "clips_netego" key of a row of suggested reels while
 * taking one parameter and answering the item as an Object (X.02AQ.unsafeParseFromJson on 457;
 * the enum naming the keys and the serializer of the same keys don't share its shape). The
 * build-time patch's FeedItemParserFingerprint found the same method by the same strings.
 */
private val suggestedFeedItemParser = findMethodDirect {
    findMethod {
        matcher {
            strings("media_or_ad", "clips_netego")
            paramCount(1)
            returnType("java.lang.Object")
        }
    }.single()
}

/**
 * The static helper every feed reading items calls to parse one: the one static one-parameter
 * method of the item class that hands its parameter to a parseFromJsonParser call and answers the
 * item (X.02AP.A02 on 457). The item class is the one class the parser makes with a ClipsNetego
 * field, read off the parser's new-instance instructions the same way the build-time patch's
 * findFeedItemHelper read them.
 */
private val suggestedFeedItemParseHelper = findMethodDirect {
    val itemTypes = suggestedFeedItemParser().instructions
        .filter { it.opcode == Opcode.NEW_INSTANCE.opCode }
        .mapNotNull { it.classRef }
        .filter { made -> made.fields.any { field -> field.typeSign == CLIPS_NETEGO } }
        .distinctBy { it.descriptor }
    val itemType = itemTypes.singleOrNull()
        ?: error("expected one class the feed item parser makes with a ClipsNetego field, found ${itemTypes.map { it.descriptor }}")
    findMethod {
        matcher {
            declaredClass(itemType.name)
            returnType(itemType.name)
            paramCount(1)
            accessFlags(AccessFlags.STATIC)
        }
    }.filter { candidate ->
        candidate.instructions.any { it.methodRef?.name == "parseFromJsonParser" }
    }.single()
}
