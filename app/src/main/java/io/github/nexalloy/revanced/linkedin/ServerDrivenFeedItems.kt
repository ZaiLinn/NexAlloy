package io.github.nexalloy.revanced.linkedin

import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

private const val FEED_CARD_TYPE = 13163L

internal val HideServerDrivenFeedItems: Patch = patch {
    val hideAds = isPatchEnabled(LinkedInHideFeedAds)
    val hideRecommendations = isPatchEnabled(LinkedInHideFeedRecommendations)

    val component = classLoader.loadClass("proto.sdui.components.core.Component")
    val getData = component.getMethod("getCompactData")
    val getType = getData.returnType.getMethod("getTypeId")
    val getBytes = getData.returnType.getMethod("toByteArray")
    val getTracking = component.getMethod("getViewTracking")
    val getMetadata = getTracking.returnType.getMethod("getMetadataList")
    val hasSponsoredData = classLoader.loadClass("proto.sdui.tracking.TrackingMetadata")
        .getMethod("hasSponsoredData")

    val context = classLoader.loadClass("com.linkedin.sdui.TransformContext")
    val home = HomeFeedScreen(context)
    val transformer = classLoader.loadClass("com.linkedin.sdui.transformer.impl.ComponentTransformer")
    val transform = transformer.getDeclaredMethod(
        "transform\$default",
        transformer,
        component,
        context,
        classLoader.loadClass("com.linkedin.sdui.viewdata.ParentLayoutInfo"),
        Boolean::class.javaPrimitiveType,
        Boolean::class.javaPrimitiveType,
        Int::class.javaPrimitiveType,
    )
    val getProperties = transform.returnType.getMethod("getProperties")
    val displayed = getProperties.returnType.getField("displayed").apply { isAccessible = true }
    val hidden = classLoader.loadClass("com.linkedin.sdui.viewdata.expressions.BooleanExpression\$Constant")
        .getConstructor(Boolean::class.javaPrimitiveType).newInstance(false)

    // Both initial and paginated rows pass through this boundary, including when ART
    // inlines the host's small collection getters and mapper entry points.
    transform.hookMethod {
        after { param ->
            val row = param.result ?: return@after
            val proto = param.args[1] ?: return@after
            val data = getData.invoke(proto) ?: return@after
            if (getType.invoke(data) != FEED_CARD_TYPE || !home.matches(param.args[2])) return@after

            val metadata = if (hideAds) getMetadata.invoke(getTracking.invoke(proto)) as? List<*> else null
            val sponsored = metadata?.any { it != null && hasSponsoredData.invoke(it) == true } == true
            if (sponsored || isHiddenCard(getBytes.invoke(data) as ByteArray, hideAds, hideRecommendations)) {
                displayed.set(getProperties.invoke(row), hidden)
            }
        }
    }
}

private fun isHiddenCard(bytes: ByteArray, hideAds: Boolean, hideRecommendations: Boolean): Boolean {
    val payload = bytes.toString(Charsets.ISO_8859_1)
    // The length byte distinguishes the exact label from text mentioning a promotion.
    return (hideAds && "\bPromoted" in payload) ||
        (hideRecommendations && "Recommended for you" in payload && "Show more" in payload)
}
