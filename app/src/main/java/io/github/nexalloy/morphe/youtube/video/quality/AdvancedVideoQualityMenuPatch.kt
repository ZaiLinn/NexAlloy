package io.github.nexalloy.morphe.youtube.video.quality

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.ResourceType
import app.morphe.extension.shared.ResourceUtils
import app.morphe.extension.youtube.patches.CommandRouterPatch
import app.morphe.extension.youtube.patches.components.AdvancedVideoQualityMenuFilter
import app.morphe.extension.youtube.patches.playback.quality.AdvancedVideoQualityMenuCommand
import app.morphe.extension.youtube.patches.playback.quality.AdvancedVideoQualityMenuPatch
import app.morphe.extension.youtube.settings.Settings
import app.morphe.extension.youtube.shared.ShortsPlayerState
import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.shared.misc.litho.filter.addLithoFilter
import io.github.nexalloy.morphe.shared.misc.proto.hookElement
import io.github.nexalloy.morphe.shared.misc.settings.preference.SwitchPreference
import io.github.nexalloy.morphe.youtube.misc.commandrouter.commandRouterHookPatch
import io.github.nexalloy.morphe.youtube.misc.litho.filter.LithoFilter
import io.github.nexalloy.morphe.youtube.misc.playservice.VersionCheck
import io.github.nexalloy.morphe.youtube.misc.playservice.is_20_40_or_greater
import io.github.nexalloy.morphe.youtube.misc.playertype.PlayerTypeHook
import io.github.nexalloy.morphe.youtube.misc.proto.elementProtoParserHookPatch
import io.github.nexalloy.morphe.youtube.misc.recyclerviewtree.addRecyclerViewTreeHook
import io.github.nexalloy.morphe.youtube.misc.recyclerviewtree.recyclerViewTreeHook
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import java.lang.ref.WeakReference
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.util.WeakHashMap

// The stock modern style includes the current quality above the list.
private const val QUALITY_LIST_WITH_CURRENT_QUALITY = 3
private const val WIDE_SHEET_MIN_WIDTH_DP = 600

val AdvancedVideoQualityMenu = patch {
    dependsOn(VersionCheck)

    settingsMenuVideoQualityGroup.add(
        SwitchPreference("morphe_advanced_video_quality_menu", summary = true)
    )

    val openMenu = PlayerQualityMenuFingerprint.method
    val constructor = if (is_20_40_or_greater) {
        PlayerQualityMenuConstructorFingerprint.memberOrNull as? Constructor<*>
    } else null
    val available = constructor?.let {
        runCatching { ::playerQualityMenuAvailableField.field.apply { isAccessible = true } }.getOrNull()
    }
    val activityIndex = constructor?.parameterTypes?.indexOfFirst { Activity::class.java.isAssignableFrom(it) } ?: -1
    val menus = WeakHashMap<Any, WeakReference<Activity>>()
    if (constructor != null && available != null && activityIndex >= 0) {
        constructor.hookMethod {
            after {
                if (it.hasThrowable()) return@after
                val activity = it.args[activityIndex] as? Activity ?: return@after
                synchronized(menus) { menus[it.thisObject] = WeakReference(activity) }
            }
        }
    }

    openMenu.hookMethod {
        before {
            if (!Settings.ADVANCED_VIDEO_QUALITY_MENU.get()) return@before
            val requestedQuickMenu = it.args[0] == false
            it.args[0] = true
            if (available == null || activityIndex < 0) return@before

            // A cold-started Short can initially be routed to a menu with no qualities.
            runCatching {
                val activity = synchronized(menus) { menus[it.thisObject]?.get() } ?: return@runCatching
                if (requestedQuickMenu && ShortsPlayerState.isOpen()) {
                    val command = AdvancedVideoQualityMenuCommand.getShortsQuickQualityMenu()
                    val router = CommandRouterPatch.getCommandRouter(activity)
                    if (command != null && router != null) {
                        router.patch_executeCommand(command, HashMap())
                        it.result = null
                        return@runCatching
                    }
                }
                if (available.getBoolean(it.thisObject)) return@runCatching
                val alternative = synchronized(menus) {
                    menus.entries.firstOrNull { (menu, owner) ->
                        owner.get() === activity && available.getBoolean(menu)
                    }?.key
                } ?: return@runCatching
                XposedBridge.invokeOriginalMethod(openMenu, alternative, arrayOf(true))
                it.result = null
            }.onFailure { error ->
                Logger.printException(
                    { "Could not open an available video quality menu" }, error,
                )
            }
        }
    }

    dependsOn(LithoFilter, recyclerViewTreeHook)
    if (is_20_40_or_greater) {
        dependsOn(elementProtoParserHookPatch, commandRouterHookPatch, PlayerTypeHook)
        hookElement(AdvancedVideoQualityMenuCommand::rememberShortsQuickQualityMenu)
        addRecyclerViewTreeHook(AdvancedVideoQualityMenuPatch::onModernFlyoutMenuCreate)
        addLithoFilter(AdvancedVideoQualityMenuFilter(true))

        val listView = QualityListMenuViewFingerprint.memberOrNull as? Method
        val style = runCatching { ::qualityListStyleField.field.apply { isAccessible = true } }.getOrNull()
        val renderer = runCatching { ::qualityListRendererField.field.apply { isAccessible = true } }.getOrNull()
        val rendererConstructor = (::qualityListCurrentQualityRendererConstructor.memberOrNull as? Constructor<*>)
            ?.apply { isAccessible = true }
        listView?.hookMethod {
            before { param ->
                if (!Settings.ADVANCED_VIDEO_QUALITY_MENU.get() ||
                    style == null || renderer == null || rendererConstructor == null
                ) return@before
                val sheet = param.thisObject
                if (style.getInt(sheet) != QUALITY_LIST_WITH_CURRENT_QUALITY) {
                    renderer.set(sheet, rendererConstructor.newInstance(sheet))
                    style.setInt(sheet, QUALITY_LIST_WITH_CURRENT_QUALITY)
                }
            }
            after { param ->
                if (!param.hasThrowable() && Settings.ADVANCED_VIDEO_QUALITY_MENU.get()) {
                    (param.result as? LinearLayout)?.let(::addQualityListDragHandle)
                }
            }
        }

        val sheetLayout = QualitySheetWindowLayoutFingerprint.memberOrNull as? Method
        val qualityList = listView?.declaringClass
        if (sheetLayout != null && qualityList != null) {
            val setLayout = Window::class.java.getMethod("setLayout", Int::class.java, Int::class.java)
            val requestedWidths = WeakHashMap<Window, Int>()
            sheetLayout.hookMethod(scopedHook(setLayout) {
                before { param ->
                    if (!qualityList.isInstance(outerParam.thisObject) ||
                        !Settings.ADVANCED_VIDEO_QUALITY_MENU.get()
                    ) return@before
                    val window = param.thisObject as Window
                    val originalWidth = param.args[0] as Int
                    if (requestedWidths.put(window, originalWidth) == null) {
                        window.decorView.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                            view.post {
                                val requestedWidth = requestedWidths[window] ?: return@post
                                val attributes = window.attributes
                                val width = qualityListWidth(window, requestedWidth)
                                if (attributes.width != width) window.setLayout(width, attributes.height)
                            }
                        }
                    }
                    param.args[0] = qualityListWidth(window, originalWidth)
                }
            })
        }
    } else {
        addRecyclerViewTreeHook(AdvancedVideoQualityMenuPatch::onFlyoutMenuCreate)
        addLithoFilter(AdvancedVideoQualityMenuFilter())
    }
}

private fun qualityListWidth(window: Window, originalWidth: Int): Int {
    val res = window.context.resources
    if (!Settings.ADVANCED_VIDEO_QUALITY_MENU.get() ||
        res.configuration.screenWidthDp < WIDE_SHEET_MIN_WIDTH_DP
    ) return originalWidth

    val maxWidthId = res.getIdentifier("bottom_sheet_default_max_width", "dimen", window.context.packageName)
    if (maxWidthId == 0) return originalWidth
    val maxWidth = res.getDimensionPixelSize(maxWidthId)
    return if (originalWidth < 0) maxWidth else originalWidth.coerceAtMost(maxWidth)
}

private fun addQualityListDragHandle(list: LinearLayout) {
    val context = list.context
    val resources = context.resources
    fun dimension(name: String) = resources.getDimensionPixelSize(
        ResourceUtils.getIdentifierOrThrow(context, ResourceType.DIMEN, name)
    )
    runCatching {
        val handle = View(context)
        handle.setBackgroundResource(
            ResourceUtils.getIdentifierOrThrow(context, ResourceType.DRAWABLE, "bottom_panel_gripper")
        )
        val params = LinearLayout.LayoutParams(
            dimension("yt_sys_measurement_size_hero"),
            dimension("yt_sys_measurement_size_min"),
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dimension("yt_sys_measurement_size_mini")
        }
        list.addView(handle, 0, params)
    }.onFailure { error -> Logger.printException({ "Could not add the quality list drag handle" }, error) }
}
