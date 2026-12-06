package app.morphe.extension.shared.patches.components

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LithoElementRootTest {
    @Test
    fun `typed and template roots qualify for removing the whole item`() {
        assertTrue(LithoFilterPatch.isElementRoot("survey", StringBuilder("survey|")))
        assertTrue(LithoFilterPatch.isElementRoot("survey", StringBuilder("survey|ContainerType|")))
        assertFalse(LithoFilterPatch.isElementRoot("survey", StringBuilder("survey|ContainerType|text|")))
        assertFalse(LithoFilterPatch.isElementRoot("survey", StringBuilder("survey")))
        assertFalse(LithoFilterPatch.isElementRoot("survey", StringBuilder("layout|ContainerType|")))
    }
}
