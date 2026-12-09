/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5897
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.posttext

import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.reddit.layout.feed.PreviewTextElementConstructorFingerprint
import io.github.nexalloy.morphe.reddit.layout.hide.FeedPostSectionToStringFingerprint
import io.github.nexalloy.morphe.string

/**
 * Draws a feed post, and then its sections.
 */
@StrictQuery
internal object FeedPostSectionContentFingerprint : Fingerprint(
    classFingerprint = FeedPostSectionToStringFingerprint,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("L", "L", "I"),
    filters = listOf(
        // Composer.
        opcode(Opcode.CHECK_CAST),
        // Starts the restart group of the post, and returns the composer.
        methodCall(
            opcode = Opcode.INVOKE_VIRTUAL,
            parameters = listOf("I"),
            returnType = "L",
            location = MatchAfterWithin(3),
        ),
    ),
)

/**
 * Section that shows the preview text of text posts.
 */
internal object PreviewTextSectionToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = emptyList(),
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("PreviewTextSection(data="),
    ),
)

@StrictQuery
internal object PreviewTextSectionConstructorFingerprint : Fingerprint(
    classFingerprint = PreviewTextSectionToStringFingerprint,
    name = "<init>",
    parameters = { listOf(PreviewTextElementConstructorFingerprint().declaredClass!!.descriptor) },
    filters = listOf(
        // Preview text element.
        fieldAccess(
            opcode = Opcode.IPUT_OBJECT,
            definingClass = "this",
        ),
    ),
)

internal val previewTextSectionDataField = findFieldDirect {
    PreviewTextSectionConstructorFingerprint.instructionMatches[0].instruction.fieldRef!!
}

/**
 * Shows the preview text section. The text is padded at the sides and below,
 * but not above, as in text posts it follows the title.
 */
@StrictQuery
internal object PreviewTextSectionContentFingerprint : Fingerprint(
    classFingerprint = PreviewTextSectionToStringFingerprint,
    returnType = "V",
    filters = listOf(
        // Test tag of the text modifier, which returns the modifier.
        string("post_preview_text"),
        methodCall(
            parameters = listOf("L", "Ljava/lang/String;"),
            returnType = "L",
            location = MatchAfterWithin(3),
        ),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately()),
    ),
)

/**
 * PaddingKt.padding-qDBjuR0$default(Modifier, start, top, end, bottom, mask) called
 * immediately before setting the "post_preview_text" test tag.
 */
internal val previewTextPaddingDefaultMethod = findMethodDirect {
    val match = PreviewTextSectionContentFingerprint.match()
    val testTagIndex = match.instructionMatches[0].index
    match.method.instructions.toList()
        .take(testTagIndex)
        .last { insn ->
            val ref = insn.methodRef ?: return@last false
            ref.paramTypes.size == 6 &&
                ref.paramTypes[1].descriptor == "F" &&
                ref.paramTypes[2].descriptor == "F" &&
                ref.paramTypes[3].descriptor == "F" &&
                ref.paramTypes[4].descriptor == "F" &&
                ref.paramTypes[5].descriptor == "I"
        }
        .methodRef!!
}

/**
 * Section that shows the formatted text of text posts.
 */
internal object RichTextSectionToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = emptyList(),
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("RichTextSection(data="),
    ),
)

// Media sections of image, gallery and video posts. The post text is added after these.

internal object ImageSectionToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = emptyList(),
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("ImageSection(data="),
    ),
)

internal object GallerySectionToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = emptyList(),
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("GallerySection(data="),
    ),
)

internal object VideoSectionToStringFingerprint : Fingerprint(
    name = "toString",
    parameters = emptyList(),
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("VideoSection(feedElement="),
    ),
)
