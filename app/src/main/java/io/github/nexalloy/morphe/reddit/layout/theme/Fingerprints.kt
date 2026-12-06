/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5578
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.layout.theme

import io.github.nexalloy.RequireAppVersion
import io.github.nexalloy.SkipTest
import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.ResourceType
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.literal
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.resourceLiteral
import io.github.nexalloy.morphe.string

internal object NeutralPaletteToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    strings = listOf(
        "Neutral(background=",
        ", backgroundCanvas=",
        ", backgroundContainerStrong=",
        ", backgroundHovered=",
        ", backgroundStrong=",
        ", backgroundWeak="
    )
)

/**
 * Parameters are the colors in the order of [NeutralPaletteToStringFingerprint].
 */
internal object NeutralPaletteConstructorFingerprint : Fingerprint(
    classFingerprint = NeutralPaletteToStringFingerprint,
    name = "<init>",
    returnType = "V",
    parameters = List(25) { "J" }
)

private object SecondaryPaletteToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    strings = listOf("Secondary(background=", ", backgroundHovered=", ", backgroundSelected=")
)

/**
 * Parameters are the normal, hovered and selected fills, then more colors.
 * R8 merged other palettes into this class, and the last parameter tells which one it is.
 */
internal object SecondaryPaletteConstructorFingerprint : Fingerprint(
    classFingerprint = SecondaryPaletteToStringFingerprint,
    name = "<init>",
    returnType = "V",
    parameters = List(7) { "J" } + "I"
)

private object ProfileHeaderColorsToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    strings = listOf("ProfileHeaderColors(displayName=", ", bannerBackground=", ", collapsedTopAppBarBackground=")
)

/**
 * The 8th parameter is the banner background.
 */
internal object ProfileHeaderColorsConstructorFingerprint : Fingerprint(
    classFingerprint = ProfileHeaderColorsToStringFingerprint,
    name = "<init>",
    returnType = "V",
    parameters = List(9) { "J" }
)

private object ProfileBannerBoxFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("profile_banner_box")
)

/**
 * Fade of the profile banner, from transparent at 10% to black at 90%.
 */
internal object ProfileBannerGradientFingerprint : Fingerprint(
    classFingerprint = ProfileBannerBoxFingerprint,
    returnType = "V",
    parameters = listOf("L", "L", "I"),
    filters = listOf(
        literal(0.1f),
        methodCall(
            smali = "Ljava/lang/Float;->valueOf(F)Ljava/lang/Float;",
            location = MatchAfterWithin(3)
        ),
        fieldAccess(opcode = Opcode.SGET_WIDE, type = "J", location = MatchAfterWithin(5)),
        literal(0.9f),
        methodCall(
            smali = "Ljava/lang/Float;->valueOf(F)Ljava/lang/Float;",
            location = MatchAfterWithin(3)
        ),
        fieldAccess(opcode = Opcode.SGET_WIDE, type = "J", location = MatchAfterWithin(5))
    )
)

/**
 * Background of a Mod Tools row, with the gilded neutral color for highlighted rows such as Mod Guide.
 */
internal object ModToolHighlightBackgroundFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/mod/tools/screen/",
    returnType = "V",
    strings = listOf("mod_tool_item"),
    filters = listOf(
        methodCall(opcode = Opcode.INVOKE_INTERFACE, parameters = listOf(), returnType = "Z"),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
        opcode(Opcode.IF_EQZ, MatchAfterWithin(3)),
        methodCall(
            definingClass = { NeutralPaletteToStringFingerprint().declaredClass!!.descriptor },
            parameters = listOf(),
            returnType = "J",
            location = MatchAfterWithin(15)
        ),
        opcode(Opcode.MOVE_RESULT_WIDE, MatchAfterImmediately())
    )
)

internal val modToolHighlightColorMethod = findMethodDirect {
    ModToolHighlightBackgroundFingerprint.instructionMatches[3].instruction.methodRef!!
}

/**
 * The community drawer has an XML background, outside the Compose palette.
 */
internal object CommunityDrawerOnCreateViewFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/screens/drawer/community/CommunityDrawerScreen;",
    returnType = "Landroid/view/View;",
    parameters = listOf("Landroid/view/LayoutInflater;", "Landroid/view/ViewGroup;"),
    filters = listOf(
        methodCall(definingClass = "Lcom/reddit/screen/BaseScreen;", returnType = "Landroid/view/View;"),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately())
    )
)

internal object ProfileAboutInflateFingerprint : Fingerprint(
    filters = listOf(
        resourceLiteral(ResourceType.LAYOUT, "profile_account"),
        methodCall(
            smali = "Landroid/view/LayoutInflater;->inflate(ILandroid/view/ViewGroup;Z)Landroid/view/View;",
            location = MatchAfterWithin(3)
        ),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately())
    )
)

/**
 * Inflates each kind of widget of the community About tab with the same helper.
 */
internal object CommunityAboutWidgetInflateFingerprint : Fingerprint(
    returnType = "L",
    parameters = listOf("Landroid/view/ViewGroup;", "I"),
    filters = listOf(
        resourceLiteral(ResourceType.LAYOUT, "widget_rule_v2"),
        resourceLiteral(ResourceType.LAYOUT, "widget_header_v2"),
        methodCall(
            parameters = listOf("Landroid/view/ViewGroup;", "I", "Landroid/view/ViewGroup;", "Z"),
            returnType = "Landroid/view/View;"
        )
    )
)

internal val communityAboutWidgetInflateHelper = findMethodDirect {
    CommunityAboutWidgetInflateFingerprint.instructionMatches[2].instruction.methodRef!!
}

/**
 * The community About list draws the gaps between sections with an XML drawable.
 */
internal object CommunityAboutDividerFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/screens/about/SubredditAboutScreen;",
    returnType = "Landroid/view/View;",
    parameters = listOf("Landroid/view/LayoutInflater;", "Landroid/view/ViewGroup;"),
    filters = listOf(
        resourceLiteral(ResourceType.ATTR, "rdt_horizontal_divider_listing_large_drawable"),
        methodCall(
            parameters = listOf("Landroid/content/Context;", "I"),
            returnType = "Landroid/graphics/drawable/Drawable;",
            location = MatchAfterWithin(3)
        ),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately())
    )
)

internal val communityAboutDividerDrawableMethod = findMethodDirect {
    CommunityAboutDividerFingerprint.instructionMatches[1].instruction.methodRef!!
}

/**
 * Legacy option sheets, such as the community sort sheet, inflate their frame from XML.
 */
internal object LegacyOptionSheetFrameFingerprint : Fingerprint(
    returnType = "Landroid/view/View;",
    parameters = listOf("Landroid/view/View;"),
    filters = listOf(
        resourceLiteral(ResourceType.LAYOUT, "bottomsheet_frame"),
        resourceLiteral(ResourceType.ID, "bottomsheet_frame"),
        methodCall(
            smali = "Landroid/view/View;->findViewById(I)Landroid/view/View;",
            location = MatchAfterWithin(3)
        ),
        opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately())
    )
)

internal object SheetBackgroundFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/ui/sheet/BottomSheetLayout;",
    name = "setSheetBackground",
    returnType = "V",
    parameters = listOf("Landroid/graphics/drawable/Drawable;")
)

internal object SheetIndicatorConstructorFingerprint : Fingerprint(
    definingClass = "Lcom/reddit/ui/sheet/SheetIndicatorView;",
    name = "<init>",
    parameters = listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;", "I"),
    filters = listOf(
        methodCall(smali = "Landroid/content/Context;->getColor(I)I"),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
        methodCall(
            smali = "Landroid/graphics/drawable/GradientDrawable;->setColor(I)V",
            location = MatchAfterWithin(3)
        )
    )
)

/**
 * Sets the XML theme of an activity before its views are created.
 */
internal object ThemeDelegateOnCreateFingerprint : Fingerprint(
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
    filters = listOf(
        string("RedditThemeDelegate.onPreCreate"),
        methodCall(definingClass = "Landroid/content/Context;", name = "setTheme")
    )
)

/**
 * Static initializer of the Compose color palette, containing the stock accent and brand constants.
 */
internal object ColorPaletteFingerprint : Fingerprint(
    name = "<clinit>",
    returnType = "V",
    filters = listOf(
        literal(0xFFF7F8FDL),
        methodCall(
            opcode = Opcode.INVOKE_STATIC,
            parameters = listOf("J"),
            returnType = "J",
            location = MatchAfterWithin(3)
        ),
        literal(0xFF1870F4L),
        literal(0xFFFF4500L)
    )
)

/**
 * String representation of the Compose brand colors.
 */
private object BrandColorsToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("Brand(background=")
    )
)

/**
 * Getter returning one of the Compose brand colors.
 */
@SkipTest
internal object BrandColorGetterFingerprint : Fingerprint(
    classFingerprint = BrandColorsToStringFingerprint,
    accessFlags = listOf(AccessFlags.PUBLIC),
    returnType = "J",
    parameters = listOf(),
    filters = listOf(
        methodCall(name = "getValue", returnType = "Ljava/lang/Object;"),
        opcode(Opcode.RETURN_WIDE)
    )
)

internal val brandColorGetters = findMethodListDirect {
    BrandColorGetterFingerprint.matchAll().map { it.method }
}

/**
 * String representation of the Compose primary button colors, calling the color getter first.
 */
internal object PrimaryColorsToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        methodCall(
            opcode = Opcode.INVOKE_VIRTUAL,
            definingClass = "this",
            parameters = listOf(),
            returnType = "J"
        ),
        string("Primary(background=")
    )
)

internal val primaryColorGetter = findMethodDirect {
    PrimaryColorsToStringFingerprint.instructionMatches.first().instruction.methodRef!!
}

/**
 * Indicator below the selected top tab. Chooses its color for the selected and the other state.
 */
internal object TabIndicatorFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("I", "L", "L", "Z"),
    filters = listOf(
        methodCall(opcode = Opcode.INVOKE_VIRTUAL, parameters = listOf(), returnType = "J"),
        opcode(Opcode.MOVE_RESULT_WIDE, location = MatchAfterImmediately()),
        methodCall(opcode = Opcode.INVOKE_VIRTUAL, parameters = listOf(), returnType = "J"),
        opcode(Opcode.MOVE_RESULT_WIDE, location = MatchAfterImmediately()),
        literal(1.0f),
        literal(2.0f)
    )
)

internal val tabIndicatorColorMethods = findMethodListDirect {
    listOf(
        TabIndicatorFingerprint.instructionMatches[0].instruction.methodRef!!,
        TabIndicatorFingerprint.instructionMatches[2].instruction.methodRef!!,
    ).distinctBy { it.descriptor }
}

/**
 * Navigation icon of the main top app bar, which opens the community drawer.
 */
internal object TopAppBarNavigationIconFingerprint : Fingerprint(
    returnType = "V",
    filters = listOf(
        string("main_top_app_bar_navigation_icon"),
        resourceLiteral(ResourceType.STRING, "community_menu_icon_content_description"),
        methodCall(
            opcode = Opcode.INVOKE_STATIC_RANGE,
            parameters = listOf("L", "Ljava/lang/String;", "L", "J", "Z", "L", "I", "I"),
            returnType = "V"
        )
    )
)

internal val topAppBarNavIconComposable = findMethodDirect {
    TopAppBarNavigationIconFingerprint.instructionMatches.last().instruction.methodRef!!
}

/**
 * Ring around the avatar of the navigation button of the account.
 */
@RequireAppVersion(minVersion = "2026.40.0")
internal object NavigationAvatarRingFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    name = "invoke",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
    filters = listOf(
        literal(28f),
        methodCall(
            opcode = Opcode.INVOKE_STATIC,
            parameters = listOf("L", "F"),
            returnType = "L",
            location = MatchAfterImmediately()
        ),
        methodCall(
            opcode = Opcode.INVOKE_VIRTUAL,
            parameters = listOf(),
            returnType = "J",
            location = MatchAfterWithin(6)
        ),
        opcode(Opcode.MOVE_RESULT_WIDE, location = MatchAfterImmediately()),
        methodCall(
            opcode = Opcode.INVOKE_STATIC,
            parameters = listOf("L", "J", "L"),
            returnType = "L",
            location = MatchAfterWithin(2)
        )
    )
)

@get:RequireAppVersion(minVersion = "2026.40.0")
internal val navigationAvatarRingColorMethod = findMethodDirect {
    NavigationAvatarRingFingerprint.instructionMatches[2].instruction.methodRef!!
}
