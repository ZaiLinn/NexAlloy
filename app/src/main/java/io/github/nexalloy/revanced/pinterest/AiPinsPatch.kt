// Adapted from SysAdminDoc/HushPinterest (GPL-3.0):
// patches/src/main/kotlin/app/morphe/patches/pinterest/ads/HideAiPinsPatch.kt and
// extensions/pinterest/src/main/java/app/hushpinterest/extension/pinterest/ads/AiPins.java.
//
// Runtime port of "Hide AI-labeled pins": pins that Pinterest itself labels as made or changed
// with AI leave the same feed/search batches PinterestHideAds works on. The label is read by
// JSON name at run time: a set digital_media_source_type (an enum of AI kinds whose values the
// app doesn't know read as null), label text in digital_media_source_type_label, or any entry
// in the legacy ai_disclosures list all count. An AI image Pinterest hasn't labeled carries
// nothing to go by, and stays.
//
// Cut, per NexAlloy's on/off patch rule (no settings UI): the donor's second switch "Hide pins
// that say they're AI" (title/description phrase list and AI image site list) and the AI label
// text choice (#48, "AI"/no label) are settings-driven options and are not ported; the label
// text Pinterest sends is left unchanged.
package io.github.nexalloy.revanced.pinterest

import io.github.nexalloy.patch

/** The pin's JSON names for Pinterest's own AI marking (donor AiPins.java). */
private const val AI_SOURCE_TYPE = "digital_media_source_type"
private const val AI_SOURCE_LABEL = "digital_media_source_type_label"
private const val AI_DISCLOSURES = "ai_disclosures"

val PinterestHideAiPins = patch(
    name = "Hide AI-labeled pins",
    description = "Remove pins Pinterest itself labels as made or changed with AI from your home feed, " +
        "search, related pins and boards. Unlabeled AI images stay and the label text is unchanged. " +
        "Adapted for Pinterest 14.45.0.",
) {
    val isAiLabeled: (Any?) -> Boolean = { pin ->
        pin != null && pinterestModelFields(pin.javaClass).let { fields ->
            fields.isNotEmpty() && (
                pinterestFieldIsSet(fields, pin, AI_SOURCE_TYPE) ||
                    pinterestFieldHasText(fields, pin, AI_SOURCE_LABEL) ||
                    pinterestFieldHasEntries(fields, pin, AI_DISCLOSURES)
                )
        }
    }
    installPinterestFeedFilter("AI-labeled") { pin, viewerId ->
        isAiLabeled(pin) && !pinterestViewerOwnsPin(pin, viewerId)
    }
}
