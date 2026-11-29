package io.github.nexalloy.revanced.tumblr

import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.findMethodDirect
import java.lang.reflect.Modifier

/** Unobfuscated model accessors shared by dashboard, search and wrapped timelines. */
internal val tumblrTimelineBatches = findMethodListDirect {
    findMethod { matcher { name("getTimelineObjects"); paramCount(0); returnType("java.util.List") } }
        .filter { it.descriptor.startsWith("Lcom/tumblr/rumblr/") && !Modifier.isAbstract(it.modifiers) }
        .also { check(it.isNotEmpty()) { "Tumblr timeline model accessors not found" } }
}

/** Nullable ad slot, separate from the timeline's pagination and experiment data. */
internal val tumblrInterstitialSlots = findMethodListDirect {
    findMethod { matcher { name("getInterstitialAd"); paramCount(0); returnType("com.tumblr.rumblr.model.TimelineObject") } }
        .filter { it.descriptor.startsWith("Lcom/tumblr/rumblr/") && !Modifier.isAbstract(it.modifiers) }
}

/** Native collapsed Premium/ad-free sheets expand only through these show methods. */
internal val tumblrPremiumPrompts = findMethodListDirect {
    findMethod { matcher { name("show"); paramCount(0); returnType("void") } }
        .filter { it.descriptor.startsWith("Lcom/tumblr/premiumprompt/AdFreePromptView;") ||
            it.descriptor.startsWith("Lcom/tumblr/premiumprompt/PremiumPromptView;") }
}

internal val tumblrToolbarHost = findMethodDirect {
    findMethod { matcher {
        declaredClass("com.tumblr.ui.activity.RootActivity")
        name("onCreate")
        paramTypes("android.os.Bundle")
        returnType("void")
    } }.single()
}
