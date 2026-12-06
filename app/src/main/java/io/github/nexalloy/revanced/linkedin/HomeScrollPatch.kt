package io.github.nexalloy.revanced.linkedin

import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.singletonOf
import java.util.Collections
import java.util.WeakHashMap

internal val LinkedInOptimizeHomeScrolling = patch(
    name = "Optimize home scrolling",
    description = "Skip speculative layout of off-screen cards in the LinkedIn home feed.",
    prewarmDexKit = false,
) {
    val pagedList = classLoader.loadClass("com.linkedin.android.infra.sdui.viewmodel.SduiPagedList")
    val context = pagedList.getField("transformContext")
    val home = HomeFeedScreen(context.type)
    val viewData = classLoader.loadClass("com.linkedin.sdui.viewdata.layout.LazyColumnViewData")
    val getComponents = viewData.getMethod("getComponents")
    val lazyListState = classLoader.loadClass("androidx.compose.foundation.lazy.LazyListState")
    val prefetchScope = lazyListState.getField("prefetchScope")
    val render = classLoader.loadClass("com.linkedin.android.infra.sdui.components.LazyColumnItemsKt")
        .getDeclaredMethod(
            "LazyColumnItems",
            viewData,
            lazyListState,
            classLoader.loadClass("androidx.compose.ui.Modifier"),
            classLoader.loadClass("com.linkedin.android.infra.sdui.paging.LazyPagingItems"),
            classLoader.loadClass("androidx.compose.runtime.Composer"),
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
        )
    val schedule = prefetchScope.type.getDeclaredMethod(
        "schedulePrefetch",
        Int::class.javaPrimitiveType,
        classLoader.loadClass("com.linkedin.sdui.DerivedStateFlowKt\$\$ExternalSyntheticLambda1"),
    )
    val dummyHandle = classLoader.loadClass("androidx.compose.foundation.lazy.layout.DummyHandle")
        .singletonOf()
    val homeScopes = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Any, Boolean>()))

    schedule.hookMethod {
        before { param ->
            if (param.thisObject in homeScopes) param.result = dummyHandle
        }
    }
    render.hookMethod {
        before { param ->
            val scope = prefetchScope.get(param.args[1]) ?: return@before
            if (scope in homeScopes) return@before
            val components = getComponents.invoke(param.args[0])
            if (pagedList.isInstance(components) && home.matches(context.get(components))) {
                homeScopes.add(scope)
            }
        }
    }
}
