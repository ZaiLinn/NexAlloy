// Adapted from SysAdminDoc/HushPinterest (GPL-3.0):
// patches/src/main/kotlin/app/morphe/patches/pinterest/ads/HideShoppingPatch.kt,
// extensions/pinterest/src/main/java/app/hushpinterest/extension/pinterest/ads/Shopping.java
// and the closeup-module scan of the donor's UiPatchSupport.collapseView.
//
// Runtime port of "Hide shopping and product pins". Feed part: a row goes when Pinterest marks
// it shoppable or sponsored, when it's a retailer's product pin that opens as a product page
// (is_eligible_for_pdp, set beside is_promoted; ordinary pins never carry it), when its board
// carries featured placement metadata, or when its story type is one of the shopping stories
// below — all read by JSON name at run time. Closeup part: the Shop the look section under a
// pin is built from the pin itself, not from a feed story, so the feed filter never sees it;
// the donor patches the section's closeup module view at build time, and this port collapses
// the same view at run time by forcing it GONE and zero-sized through its own hierarchy.
package io.github.nexalloy.revanced.pinterest

import android.view.View
import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.patch
import org.luckypray.dexkit.query.enums.UsingType
import org.luckypray.dexkit.query.matchers.FieldMatcher
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Locale

/**
 * Shopping story types, as the String a feed story carries or the typed enum's constant name,
 * lowercased (donor Shopping.STORIES). Editorial idea, recipe and creator stories are
 * deliberately absent.
 */
private val SHOPPING_STORIES = setOf(
    "shopping_spotlight", "search_product_collage_story", "product_category",
    "shop_brand_story", "shop_brand_affinity_story", "board_shop_the_look", "shop_the_look",
    "board_ideas_shopping_card_compact", "board_shop_your_board_story_type",
    "board_shop_your_board_empty_state_story_type", "related_products_button_footer",
    "related_products_feed_header", "related_products_collage",
    "board_shop_related_products_header", "board_shop_category", "board_shop_saved_products",
    "homefeed_shopping_retargeted_products", "creator_class_products",
    "search_1p_related_products_module", "shop_article_story", "feed_product_module_story",
)

/** The component type Pinterest gives the Shop the look section under a pin (#6). Obfuscation leaves enum names alone. */
private const val SHOP_THE_LOOK_COMPONENT = "STELA_PRODUCTS"

/** The closeup base module every pin closeup module builds on; a view class, so the name is kept. */
private const val PIN_CLOSEUP_BASE_MODULE = "com.pinterest.activity.pin.view.modules.PinCloseupBaseModule"

/** A pin only ever goes for being commercial here; its own shopping flags, as JSON names. */
private const val IS_SHOPPABLE = "is_shoppable"
private const val IS_SPONSORED = "is_sponsored"
private const val IS_ELIGIBLE_FOR_PDP = "is_eligible_for_pdp"
private const val FEATURED_BOARD_METADATA = "featured_board_metadata"
private const val STORY_TYPE = "story_type"

/**
 * The Shop the look section's own closeup module: its getComponentType() reads the
 * STELA_PRODUCTS enum constant, which is what marks it among the pin page's modules (the
 * donor scans every class for that shape). Resolves to that getter, or fails when no single
 * method reads the constant — the caller then leaves the section alone with a log entry.
 */
internal val pinterestShopTheLookModule = findMethodDirect {
    findMethod {
        matcher {
            name("getComponentType")
            paramCount(0)
            addUsingField(FieldMatcher().name(SHOP_THE_LOOK_COMPONENT), UsingType.Read)
        }
    }.single()
}

/** The story type [item] carries, as a lowercase constant name or String, or null. */
private fun shoppingStoryType(fields: Map<String, Field>, item: Any?): String? =
    when (val story = pinterestField(fields, item, STORY_TYPE)) {
        is Enum<*> -> story.name
        is String -> story
        else -> null
    }?.lowercase(Locale.ROOT)

val PinterestHideShopping = patch(
    name = "Hide shopping and product pins",
    description = "Hide shoppable and product pins, shopping stories and featured boards from your home " +
        "feed, search, related pins and boards, and collapse the Shop the look section under a pin. " +
        "Adapted for Pinterest 14.45.0.",
) {
    val isShopping: (Any?) -> Boolean = { item ->
        item != null && pinterestModelFields(item.javaClass).let { fields ->
            pinterestFieldIsTrue(fields, item, IS_SHOPPABLE) ||
                pinterestFieldIsTrue(fields, item, IS_SPONSORED) ||
                pinterestFieldIsTrue(fields, item, IS_ELIGIBLE_FOR_PDP) ||
                pinterestFieldIsSet(fields, item, FEATURED_BOARD_METADATA) ||
                shoppingStoryType(fields, item)?.let { it in SHOPPING_STORIES } == true
        }
    }
    installPinterestFeedFilter("shopping") { item, viewerId ->
        isShopping(item) && !pinterestViewerOwnsPin(item, viewerId)
    }

    // Shop the look under a pin closeup. Optional, like the donor: a build whose module isn't
    // there in that unique shape keeps the section, with a log entry, and the feed part stands.
    val module = runCatching { ::pinterestShopTheLookModule.memberOrNull?.declaringClass }.getOrNull()
    if (module == null) {
        XposedBridge.log("NexAlloy Pinterest: no single Shop the look closeup module, the section stays")
    } else {
        val base = runCatching { classLoader.loadClass(PIN_CLOSEUP_BASE_MODULE) }.getOrNull()
        if (base == null || !base.isAssignableFrom(module) || !View::class.java.isAssignableFrom(module)) {
            XposedBridge.log("NexAlloy Pinterest: $module is not a pin closeup module, Shop the look stays")
        } else {
            collapseShopTheLook(module)
        }
    }
}

/**
 * Forces every instance of the Shop the look module view to GONE and a zero measured size, the
 * run-time stand-in for the donor's build-time collapseView: the module's own visibility and
 * measure calls are intercepted at the closest declarations in its hierarchy, so Pinterest's
 * later show/measure calls cannot bring the section back. Below View itself nothing is
 * hooked; when a method is only declared there, the constructor hook alone holds it and that
 * gap is logged. Never throws: every install is guarded and failures only log.
 */
private fun collapseShopTheLook(module: Class<*>) {
    var hooks = 0
    // Every instance starts GONE, so the section never draws in the first place.
    for (constructor in module.declaredConstructors) {
        runCatching {
            constructor.hookMethod {
                after { param ->
                    (param.thisObject as? View)?.visibility = View.GONE
                }
            }
            hooks++
        }
    }
    // The closest declaration below View intercepts every call, virtual dispatch included;
    // the module-instance guard keeps sibling closeup modules untouched.
    fun nearest(name: String, vararg parameters: Class<*>): Method? {
        var type: Class<*>? = module
        while (type != null && type != View::class.java) {
            val current = type
            runCatching { current.getDeclaredMethod(name, *parameters) }.getOrNull()?.let { return it }
            type = current.superclass
        }
        return null
    }
    nearest("setVisibility", Integer.TYPE)?.let { method ->
        runCatching {
            method.hookMethod {
                before { param ->
                    if (module.isInstance(param.thisObject)) param.args[0] = View.GONE
                }
            }
            hooks++
        }
    }
    nearest("onMeasure", Integer.TYPE, Integer.TYPE)?.let { method ->
        runCatching {
            method.hookMethod {
                before { param ->
                    if (module.isInstance(param.thisObject)) {
                        param.args[0] = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.EXACTLY)
                        param.args[1] = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.EXACTLY)
                    }
                }
            }
            hooks++
        }
    }
    if (hooks == 0) {
        XposedBridge.log("NexAlloy Pinterest: Shop the look closeup hooks could not be installed, the section stays")
    } else {
        XposedBridge.log("NexAlloy Pinterest: Shop the look closeup collapsed ($hooks hooks)")
    }
}
