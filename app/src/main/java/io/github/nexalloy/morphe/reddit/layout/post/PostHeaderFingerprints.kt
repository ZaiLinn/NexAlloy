/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5693
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.post

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.checkCast
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.reddit.layout.hide.ClassicPostElementToStringFingerprint
import io.github.nexalloy.morphe.string

/**
 * Icon of a post header in the feeds, which shows the subreddit icon or the avatar of the user.
 * Parameters: image shape, background color, image url, on click, size, and more.
 */
internal object PostHeaderIconFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Lcom/reddit/mediametrics/analytics/MediaPlacement;",
            name = "SNOOVATAR"
        ),
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Lcom/reddit/imagecomponent/avatar/api/AvatarPlacement;",
            name = "USER_IMAGE"
        )
    )
)

private val headerIconCallFilter
    get() = methodCall(reference = { PostHeaderIconFingerprint() })

/**
 * Header of a post in the feeds with the card view. It shows the icon in one of two branches.
 */
internal object PostHeaderFingerprint : Fingerprint(
    isStatic = true,
    returnType = "V",
    filters = listOf(
        string("post_subreddit_icon"),
        headerIconCallFilter,
        string("post_subreddit_icon"),
        headerIconCallFilter
    )
)

/**
 * Header of a post in the feeds with the compact view.
 */
internal object CompactPostHeaderIconFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    filters = listOf(
        string("post_classic_subreddit_icon"),
        headerIconCallFilter
    )
)

/**
 * toString of the data of a post header in the feeds with the card view.
 */
internal object MetadataHeaderElementToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("MetadataHeaderElement(linkId=")
    )
)

/**
 * Label of a post header in the feeds with the card view: the subreddit name,
 * or the username in feeds that show the author, such as a subreddit feed.
 * The username is created after removing its prefix.
 */
internal object MetadataHeaderElementLabelFingerprint : Fingerprint(
    classFingerprint = MetadataHeaderElementToStringFingerprint,
    parameters = listOf(),
    filters = listOf(
        // Checks if the label is the author.
        methodCall(
            parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;"),
            returnType = "Z",
            opcode = Opcode.INVOKE_STATIC
        ),
        // Removes the username prefix.
        methodCall(
            parameters = listOf("Ljava/lang/String;"),
            returnType = "Ljava/lang/String;",
            opcode = Opcode.INVOKE_STATIC,
            location = MatchAfterWithin(8)
        ),
        // Username label.
        methodCall(
            name = "<init>",
            parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;"),
            returnType = "V",
            location = MatchAfterWithin(5)
        )
    )
)

internal val usernameLabelConstructor = findMethodDirect {
    MetadataHeaderElementLabelFingerprint.instructionMatches.last().instruction.methodRef!!
}

/**
 * Header of a post in the feeds with the compact view, which shows the subreddit name,
 * or the username in feeds that show the author, such as a subreddit feed.
 * Parameters: post data, feed context, whether the post age is shown, feed type, and more.
 */
internal object CompactPostHeaderFingerprint : Fingerprint(
    isStatic = true,
    returnType = "V",
    filters = listOf(
        // A value of the post data.
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = { ClassicPostElementToStringFingerprint().declaredClass!!.descriptor }
        ),
        // Label, created with the text of the subreddit name or username.
        methodCall(
            definingClass = { MetadataHeaderElementLabelFingerprint().returnType!!.descriptor },
            name = "<init>",
            parameters = listOf("Ljava/lang/String;"),
            returnType = "V"
        ),
        // If the post age is shown.
        opcode(Opcode.IF_EQZ, location = MatchAfterWithin(5))
    )
)

internal val compactHeaderSourceField = findFieldDirect {
    CompactPostHeaderFingerprint.instructionMatches[0].instruction.fieldRef!!
}

internal val compactHeaderLabelConstructor = findMethodDirect {
    CompactPostHeaderFingerprint.instructionMatches[1].instruction.methodRef!!
}

internal const val MOD_ROLE_INDICATOR_CLASS = "Lcom/reddit/feeds/model/PostMetadataModRoleIndicator;"

private fun modRoleIndicatorFilter(name: String) = fieldAccess(
    opcode = Opcode.SGET_OBJECT,
    definingClass = MOD_ROLE_INDICATOR_CLASS,
    name = name
)

/**
 * Creates the data of a post header in the feeds with the card view, with the mod and admin
 * badges of the author from the status indicators of the post.
 */
internal object MetadataHeaderElementMapperFingerprint : Fingerprint(
    returnType = { MetadataHeaderElementToStringFingerprint().declaredClass!!.descriptor },
    parameters = listOf("L", "L"),
    filters = listOf(
        checkCast("Lcom/reddit/type/PostStatusIndicatorType;"),
        modRoleIndicatorFilter("MODERATOR"),
        modRoleIndicatorFilter("ADMIN")
    )
)

/**
 * Creates the data of a post in the feeds with the compact view, with the mod and admin
 * badges of the author from the status indicators of the post.
 */
internal object ClassicPostElementMapperFingerprint : Fingerprint(
    returnType = { ClassicPostElementToStringFingerprint().declaredClass!!.descriptor },
    parameters = listOf("L", "L"),
    filters = listOf(
        checkCast("Lcom/reddit/type/PostStatusIndicatorType;"),
        modRoleIndicatorFilter("MODERATOR"),
        modRoleIndicatorFilter("ADMIN")
    )
)

/**
 * Header of a post in the feeds with the compact view: the label, the post age and more,
 * and the menu button. The first parameter is the label.
 */
internal object CompactPostHeaderRowFingerprint : Fingerprint(
    isStatic = true,
    returnType = "V",
    filters = listOf(
        // Text of the label.
        fieldAccess(
            opcode = Opcode.IGET_OBJECT,
            definingClass = { MetadataHeaderElementLabelFingerprint().returnType!!.descriptor },
            type = "Ljava/lang/String;"
        ),
        string("post_classic_header")
    )
)

internal val compactHeaderLabelTextField = findFieldDirect {
    CompactPostHeaderRowFingerprint.instructionMatches.first().instruction.fieldRef!!
}
