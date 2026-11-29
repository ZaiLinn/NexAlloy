package io.github.nexalloy.revanced.twitter.timeline

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.*

class FixturePost(val text: String, val promoted: Any?, val id: String)
class FixtureWrapper(val item: Any?, val flag: Boolean)
class FixtureModule(val children: List<Any?>, val token: String, val count: Int,
    val position: Long, val flag: Boolean, val scale: Double, val metadata: Any)

class XTimelineFilterTest {
    private fun set(name: String, value: Any?) {
        XTimelineFilter.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(XTimelineFilter, value)
    }

    @BeforeEach fun bindFixtureModels() {
        XTimelineFilter.filterChinese = false
        XTimelineFilter.filterSearchChinese = false
        set("rawPostClass", FixturePost::class.java)
        set("promotedField", FixturePost::class.java.getDeclaredField("promoted").apply { isAccessible = true })
        set("postTextMethod", FixturePost::class.java.getMethod("getText"))
        set("postIdMethod", FixturePost::class.java.getMethod("getId"))
        set("moduleClass", FixtureModule::class.java)
        set("moduleConstructor", FixtureModule::class.java.declaredConstructors.single())
        set("moduleFields", listOf("children", "token", "count", "position", "flag", "scale", "metadata").map {
            FixtureModule::class.java.getDeclaredField(it).apply { isAccessible = true }
        })
        set("wrapperClass", FixtureWrapper::class.java)
        set("wrapperConstructor", FixtureWrapper::class.java.declaredConstructors.single())
        set("wrapperContentField", FixtureWrapper::class.java.getDeclaredField("item").apply { isAccessible = true })
        set("wrapperFlagField", FixtureWrapper::class.java.getDeclaredField("flag").apply { isAccessible = true })
    }

    private fun filter(item: Any, root: String? = null, ads: Boolean = true, language: Boolean = false): Any? {
        val method = XTimelineFilter.javaClass.declaredMethods.single { it.name == "filterItem" }
        method.isAccessible = true
        return method.invoke(XTimelineFilter, item, root, ads, language, 0)
    }

    @Test fun `search switch is independent from home and conversation and excludes other scopes`() {
        XTimelineFilter.filterSearchChinese = true
        for (scope in listOf("SEARCH_TOP", "SEARCH_LATEST", "SEARCH_MEDIA")) {
            assertTrue(XTimelineFilter.shouldFilterChinese(scope, null), scope)
        }
        for (scope in listOf("FOR_YOU", "FOLLOWING", "HIDDEN_REPLIES", "CONVERSATION", "SEARCH_PEOPLE", "SEARCH_LISTS", "USER_PROFILE_ALL", "")) {
            assertFalse(XTimelineFilter.shouldFilterChinese(scope, "root"), scope)
        }
        XTimelineFilter.filterSearchChinese = false
        XTimelineFilter.filterChinese = true
        assertFalse(XTimelineFilter.shouldFilterChinese("SEARCH_TOP", null))
        assertTrue(XTimelineFilter.shouldFilterChinese("FOR_YOU", null))
        assertTrue(XTimelineFilter.shouldFilterChinese("CONVERSATION", "root"))
        assertFalse(XTimelineFilter.shouldFilterChinese("CONVERSATION", null))
    }

    @Test fun `promoted and language filters work independently and preserve conversation root`() {
        val chinese = FixturePost("中文", null, "root")
        val ad = FixturePost("English", Any(), "ad")
        assertSame(chinese, filter(chinese))
        assertNull(filter(chinese, language = true))
        assertSame(chinese, filter(chinese, root = "root", language = true))
        assertNull(filter(ad))
        assertSame(ad, filter(ad, ads = false, language = true))
    }

    @Test fun `mixed module preserves metadata flags null wrappers and original data`() {
        val organic = FixturePost("Hello", null, "1")
        val ad = FixturePost("Buy", Any(), "2")
        val unknown = FixtureWrapper(null, true)
        val metadata = Any()
        val original = FixtureModule(listOf(FixtureWrapper(organic, false), FixtureWrapper(ad, true), unknown, null), "cursor", 42, 99L, true, 1.25, metadata)
        val result = filter(original) as FixtureModule
        assertEquals(4, original.children.size)
        assertEquals(listOf(original.children[0], unknown, null), result.children)
        assertEquals("cursor", result.token)
        assertEquals(42, result.count)
        assertEquals(99L, result.position)
        assertTrue(result.flag)
        assertEquals(1.25, result.scale)
        assertSame(metadata, result.metadata)
    }

    @Test fun `unknown null content is preserved without creating replacement module`() {
        val module = FixtureModule(listOf(FixtureWrapper(null, true)), "cursor", 0, 0, false, 1.0, Any())
        assertSame(module, filter(module))
    }

    @Test fun `Han supplementary characters and Japanese kanji are filtered but emoji are kept`() {
        assertTrue(XTimelineFilter.containsHan("𠀀"))
        assertTrue(XTimelineFilter.containsHan("漢字"))
        assertFalse(XTimelineFilter.containsHan("hello 😀"))
    }
}
