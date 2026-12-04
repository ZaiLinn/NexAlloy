package io.github.nexalloy.revanced.linkedin

private const val HOME_ROUTE = "com.linkedin.sdui.flagshipnav.feed.MainFeed"

internal class HomeFeedScreen(transformContext: Class<*>) {
    private val getScreen = transformContext.getMethod("getScreenContext")
    private val getScreenId = getScreen.returnType.getMethod("getScreenId")
    private val getPageKey = getScreen.returnType.getMethod("getPageKey")

    fun matches(context: Any?): Boolean {
        val screen = getScreen.invoke(context) ?: return false
        return getScreenId.invoke(screen) == HOME_ROUTE || getPageKey.invoke(screen) == "feed_index"
    }
}
