package app.morphe.extension.music.patches

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SmartLoudnessTest {
    @Test
    fun `only compensates valid track normalization`() {
        assertEquals(-3f, SmartLoudnessPatch.compensationDb(-17, -10f, -4f, 2))
        assertEquals(0f, SmartLoudnessPatch.compensationDb(-12, -10f, -4f, 2))
        assertEquals(0f, SmartLoudnessPatch.compensationDb(-17, -10f, -4f, 1))
        assertEquals(0f, SmartLoudnessPatch.compensationDb(-17, Float.NaN, -4f, 2))
    }

    @Test
    fun `caps overlapping tracks without changing a single track`() {
        assertEquals(1f, SmartLoudnessPatch.crossfadeScale(0.8f, 0.8f))
        assertTrue(SmartLoudnessPatch.crossfadeScale(1.6f, 0.8f) * 1.6f < 1f)
    }
}
