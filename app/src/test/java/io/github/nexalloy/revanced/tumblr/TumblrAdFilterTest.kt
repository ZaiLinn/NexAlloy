package io.github.nexalloy.revanced.tumblr

import org.junit.jupiter.api.Test
import kotlin.test.*

enum class FixtureType { POST, CLIENT_SIDE_AD, BLAZED_POST, RICH_BANNER, UNKNOWN }
class FixtureContent(val timelineObjectType: FixtureType)
class FixtureItem(val data: FixtureContent?, val showSponsoredLabel: Boolean) {
    fun isShowSponsoredLabel() = showSponsoredLabel
}

class TumblrAdFilterTest {
    private val filter = TumblrAdFilter(FixtureItem::class.java, FixtureItem::class.java.getMethod("getData"),
        FixtureContent::class.java.getMethod("getTimelineObjectType"), FixtureItem::class.java.getMethod("isShowSponsoredLabel"))

    @Test fun `mixed list removes SDK ads Blaze and labeled sponsored posts and keeps organic order`() {
        val organic = FixtureItem(FixtureContent(FixtureType.POST), false)
        val unknown = Any()
        val items = listOf(organic, FixtureItem(FixtureContent(FixtureType.CLIENT_SIDE_AD), false),
            FixtureItem(FixtureContent(FixtureType.BLAZED_POST), false), unknown, null,
            FixtureItem(FixtureContent(FixtureType.POST), true), FixtureItem(FixtureContent(FixtureType.RICH_BANNER), false))
        assertEquals(listOf(organic, unknown, null), filterTumblrAds(items, filter::isAd))
        assertEquals(7, items.size)
    }

    @Test fun `unknown types missing data and unchanged lists preserve identity`() {
        val items = listOf(FixtureItem(FixtureContent(FixtureType.UNKNOWN), false), FixtureItem(null, false), null)
        assertSame(items, filterTumblrAds(items, filter::isAd))
    }

    @Test fun `all-ad batch becomes empty and empty batch keeps identity`() {
        assertTrue(filterTumblrAds(listOf(FixtureItem(FixtureContent(FixtureType.BLAZED_POST), false)), filter::isAd).isEmpty())
        val empty = emptyList<Any>()
        assertSame(empty, filterTumblrAds(empty, filter::isAd))
    }

    @Test fun `failed host reads keep items rather than emptying feed`() {
        val items = listOf(Any())
        assertSame(items, filterTumblrAds(items) { error("host model changed") })
    }
}
