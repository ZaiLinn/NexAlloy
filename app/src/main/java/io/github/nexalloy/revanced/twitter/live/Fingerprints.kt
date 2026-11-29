package io.github.nexalloy.revanced.twitter.live

import io.github.nexalloy.morphe.Fingerprint

/**
 * The concrete feature switch repository keeps its unobfuscated class name, and the
 * switch keys are server-driven strings that are stable across host versions.
 * Both the blocking and the peeking boolean reader are hooked.
 */
internal object XFeatureSwitchesGetBooleanFingerprint : Fingerprint(
    definingClass = "Lcom/x/featureswitches/FeatureSwitchesRepositoryImpl;",
    name = "getBoolean",
    parameters = listOf("Ljava/lang/String;", "Z"),
    returnType = "Z",
)

internal object XFeatureSwitchesPeekBooleanFingerprint : Fingerprint(
    definingClass = "Lcom/x/featureswitches/FeatureSwitchesRepositoryImpl;",
    name = "peekBoolean",
    parameters = listOf("Ljava/lang/String;", "Z"),
    returnType = "Z",
)

/** The Home Spaces/broadcast pill shares this renderer; it is independent of the
 * video-carousel feature switch. The string anchor resolves the class without
 * pinning its obfuscated name (12.46.1: com.x.spaces.ui.home.o).
 */
internal object XBroadcastPillFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("BroadcastPillPressScale"),
)

internal object XHomeLiveBannerFingerprint : Fingerprint(
    classFingerprint = XBroadcastPillFingerprint,
    isStatic = true,
    returnType = "V",
    parameters = listOf(
        "Lkotlinx/coroutines/flow/",
        "Lkotlin/jvm/functions/Function1;",
        "Landroidx/compose/ui/Modifier;", "Z",
        "Lkotlin/jvm/functions/Function1;",
        "Lkotlin/jvm/functions/Function2;", "Lkotlin/jvm/functions/Function2;",
        "Lkotlin/jvm/functions/Function1;", "Lkotlin/jvm/functions/Function1;",
        "Lkotlin/jvm/functions/Function0;", "Lkotlin/jvm/functions/Function0;",
        "Landroidx/compose/runtime/Composer;", "I", "I",
    ),
)
