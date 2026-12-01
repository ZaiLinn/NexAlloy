package io.github.nexalloy.revanced.pinterest

/** Keep row IDs in lockstep with models; leave unknown container layouts untouched. */
internal fun filterPinterestRows(
    items: List<*>, ids: List<*>, isAd: (Any?) -> Boolean,
): Pair<List<*>, List<*>> {
    if (items.size != ids.size) return items to ids
    val keep = items.indices.filter { !isAd(items[it]) }
    if (keep.size == items.size) return items to ids
    return keep.mapTo(ArrayList()) { items[it] } to keep.mapTo(ArrayList()) { ids[it] }
}

internal fun filterPinterestPins(items: List<*>, isAd: (Any?) -> Boolean): List<*> {
    val kept = items.filterNotTo(ArrayList(), isAd)
    return if (kept.size == items.size) items else kept
}
