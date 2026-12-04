package io.github.nexalloy.revanced.linkedin

import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod

private const val COLLECTION = "com.linkedin.android.pegasus.gen.collection.CollectionTemplate"
private const val UPDATE = "com.linkedin.android.pegasus.dash.gen.voyager.dash.feed.Update"
private const val HOME_FILTER =
    "com.linkedin.android.feed.pages.main.MainFeedUpdatesConfigFactory\$createSponsoredDuplicatesFilter\$1"

internal fun PatchExecutor.hideNativeFeedAds() {
    val collection = classLoader.loadClass(COLLECTION)
    val elements = collection.getField("elements")
    val copy = collection.getMethod("copyWithNewElements", List::class.java)
    val update = classLoader.loadClass(UPDATE)
    val metadata = update.getField("metadata")
    val tracking = metadata.type.getField("trackingData")
    val sponsored = tracking.type.getField("sponsoredTracking")
    val activityType = sponsored.type.getField("activityType")
    val sponsoredActivity = activityType.type.getField("SPONSORED").get(null)

    classLoader.loadClass(HOME_FILTER).getDeclaredMethod("filter", collection).hookMethod {
        after { param ->
            val page = param.result ?: return@after
            val posts = elements.get(page) as? List<*> ?: return@after
            val kept = removeFeedItems(posts) { post ->
                if (!update.isInstance(post)) return@removeFeedItems false
                val info = metadata.get(post) ?: return@removeFeedItems false
                val trackingData = tracking.get(info) ?: return@removeFeedItems false
                val ad = sponsored.get(trackingData) ?: return@removeFeedItems false
                activityType.get(ad) === sponsoredActivity
            }
            if (kept !== posts) param.result = copy.invoke(page, kept)
        }
    }
}

internal inline fun <T> removeFeedItems(items: List<T>, shouldRemove: (T) -> Boolean): List<T> {
    val first = items.indexOfFirst(shouldRemove)
    if (first < 0) return items
    val kept = ArrayList<T>(items.size - 1)
    kept.addAll(items.subList(0, first))
    for (index in first + 1 until items.size) {
        val item = items[index]
        if (!shouldRemove(item)) kept.add(item)
    }
    return kept
}
