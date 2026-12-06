package app.morphe.extension.youtube.patches.playback.quality

import app.morphe.extension.youtube.patches.utils.ProtoNode
import app.morphe.extension.youtube.patches.utils.ProtoNode.encode
import app.morphe.extension.youtube.patches.utils.ProtoNode.encodeMessage
import app.morphe.extension.youtube.patches.utils.ProtoNode.encodeString
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AdvancedVideoQualityMenuTest {
    @Test
    fun `nested quality command closes the sheet then opens the player picker`() {
        val tracking = "tracking".encodeToByteArray()
        val originalCommand = encodeMessage(2, tracking) +
            encodeMessage(443434441, encodeString(2, "quick_quality_sheet_content.e"))
        val outerSheet = encodeMessage(169495254, encodeMessage(443434441,
            encodeString(2, "player_menu.e") + encodeMessage(169495254, originalCommand),
        ))
        val input = assertNotNull(ProtoNode.parse(outerSheet))

        assertTrue(AdvancedVideoQualityMenuCommand.replaceQuickQualityMenu(input))
        val output = ProtoNode.write(input)
        val parsed = assertNotNull(ProtoNode.parse(output))
        val outer = ProtoNode.message(parsed, 169495254, 443434441)
        val command = ProtoNode.message(outer, 169495254)
        assertContentEquals(tracking, assertNotNull(ProtoNode.field(command, 2)).payload)
        val steps = ProtoNode.message(command, 204158123, 170382656)
        assertEquals(listOf(1, 1), steps.map { it.fieldNumber })
        assertNotNull(ProtoNode.field(steps[0].children, 225399221))
        val picker = ProtoNode.message(steps[1].children, 169495254, 77611383)
        assertContentEquals(originalCommand, assertNotNull(ProtoNode.field(picker, 1)).payload)

        assertFalse(AdvancedVideoQualityMenuCommand.replaceQuickQualityMenu(parsed))
        assertContentEquals(output, ProtoNode.write(parsed))
    }

    @Test
    fun `unrelated sheet command is left alone`() {
        val input = encodeMessage(169495254, encodeMessage(443434441, encodeString(2, "captions_sheet.e")))
        val parsed = assertNotNull(ProtoNode.parse(input))

        assertFalse(AdvancedVideoQualityMenuCommand.replaceQuickQualityMenu(parsed))
        assertContentEquals(input, ProtoNode.write(parsed))
    }

    @Test
    fun `Shorts quick menu targets the Shorts picker and header`() {
        val quickMenu = encodeMessage(443434441,
            encodeString(2, "quick_quality_sheet_content.e")
                + encodeMessage(449854123, encode { it.writeInt32(7, 1) })
                + encodeMessage(449024803, encode { it.writeInt32(2, 1) }),
        )
        val input = encodeMessage(169495254, quickMenu)
        val result = assertNotNull(AdvancedVideoQualityMenuCommand.quickQualityCommandForShorts(input))
        val source = assertNotNull(ProtoNode.parse(input))
        val command = assertNotNull(ProtoNode.parse(result))
        val sourceModel = ProtoNode.message(source, 169495254, 443434441, 449854123)
        val shortsModel = ProtoNode.message(command, 443434441, 449854123)
        val shortsHeader = ProtoNode.message(command, 443434441, 449024803)
        assertEquals(1L, assertNotNull(ProtoNode.field(sourceModel, 7)).getVarint())
        assertEquals(2L, assertNotNull(ProtoNode.field(shortsModel, 7)).getVarint())
        assertEquals(2L, assertNotNull(ProtoNode.field(shortsHeader, 2)).getVarint())
    }
}
