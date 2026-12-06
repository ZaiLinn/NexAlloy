/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5615
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.contenttypefilter

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.string

private fun feedElementToStringFingerprint(name: String) = Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("$name(linkId="),
    ),
)

/**
 * Fields that the constructor of every feed element sets first:
 * link id, unique id, promoted and identifier.
 */
private fun feedElementFieldFilters() = listOf(
    fieldAccess(
        opcode = Opcode.IPUT_OBJECT,
        definingClass = "this",
        type = "Ljava/lang/String;",
    ),
    fieldAccess(
        opcode = Opcode.IPUT_OBJECT,
        definingClass = "this",
        type = "Ljava/lang/String;",
        location = MatchAfterImmediately(),
    ),
    fieldAccess(
        opcode = Opcode.IPUT_BOOLEAN,
        definingClass = "this",
        location = MatchAfterImmediately(),
    ),
    fieldAccess(
        opcode = Opcode.IPUT_OBJECT,
        definingClass = "this",
        location = MatchAfterImmediately(),
    ),
)

internal object PostElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("PostElement(linkId=")),
)

/**
 * Main constructor of the feed element of a post, which holds the elements the post shows.
 * It sets the link id and then the child elements.
 */
@StrictQuery
internal object PostElementConstructorFingerprint : Fingerprint(
    classFingerprint = PostElementToStringFingerprint,
    name = "<init>",
    filters = listOf(
        // Link id.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            type = "Ljava/lang/String;",
        ),
        // Children.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            location = MatchAfterImmediately(),
        ),
    ),
)

internal object CrosspostElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("CrosspostElement(linkId=")),
)

/**
 * Main constructor of the feed element of a crosspost, which holds the post element of the
 * crossposted post.
 */
@StrictQuery
internal object CrosspostElementConstructorFingerprint : Fingerprint(
    classFingerprint = CrosspostElementToStringFingerprint,
    name = "<init>",
    filters = feedElementFieldFilters() + listOf(
        // Crossposted post.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
            location = MatchAfterImmediately(),
        ),
    ),
)

internal val postElementChildrenField = findFieldDirect {
    PostElementConstructorFingerprint.instructionMatches[1].instruction.fieldRef!!
}

internal val crosspostElementPostField = findFieldDirect {
    CrosspostElementConstructorFingerprint.instructionMatches[4].instruction.fieldRef!!
}

internal object VideoElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("VideoElement(linkId=")),
)

internal object YouTubeElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("YouTubeElement(linkId=")),
)

internal object PostSelfImageElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("PostSelfImageElement(linkId=")),
)

internal object GalleryElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("GalleryElement(linkId=")),
)

internal object GalleryWithLinkFooterElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("GalleryWithLinkFooterElement(linkId=")),
)

internal object PostMediaWebsiteElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("PostMediaWebsiteElement(linkId=")),
)

internal object TitleWithLinkedPreviewElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("TitleWithLinkedPreviewElement(linkId=")),
)

internal object TitleWithThumbnailElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("TitleWithThumbnailElement(linkId=")),
)

internal object ClassicPostElementToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = listOf(),
    returnType = "Ljava/lang/String;",
    filters = listOf(string("ClassicPostElement(linkId=")),
)
