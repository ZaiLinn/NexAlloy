/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/4869
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.nsfw

import android.app.Activity
import android.content.Context
import android.os.Bundle
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.Utils
import io.github.nexalloy.callMethod
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import java.lang.reflect.Modifier

private const val POST_DETAIL_ORIGINAL_LINK_EXTRA = "nexalloyNsfwOriginalLink"
private const val POST_DETAIL_STATE_EXTRA = "nexalloyNsfwPostState"

/**
 * Prevents unintended NSFW content reveals when NSFW viewing is turned off.
 */
internal val PreventNsfwFlashing = patch(
    name = "Prevent NSFW flashing",
    description = "Prevents brief flashes of NSFW posts and profiles and stops tagged feed images from opening when NSFW viewing is off.",
) {
    dependsOn(SettingsHook)

    val nsfwViewingPreference = runCatching { NsfwViewingPreferenceFingerprint.method }.getOrNull()
        ?: return@patch

    // This patch is only a dependency of FixNsfwWarning, so a failure here fails that patch
    // too. Guard the host lookups: every hook below already tolerates its own failure.
    val linkGetOver18 = runCatching {
        classLoader.loadClass("com.reddit.domain.model.Link").getMethod("getOver18")
    }.getOrElse { ex ->
        Logger.printException({ "PreventNsfwFlashing: Link.getOver18 not found" }, ex)
        return@patch
    }
    val kotlinUnit = runCatching {
        val unitClass = classLoader.loadClass("kotlin.Unit")
        // R8 renames Unit.INSTANCE, so look the singleton up by its type, not its name.
        unitClass.declaredFields.single { field ->
            Modifier.isStatic(field.modifiers) && field.type == unitClass
        }.apply { isAccessible = true }.get(null)
    }.getOrElse { ex ->
        Logger.printException({ "PreventNsfwFlashing: kotlin.Unit singleton not found" }, ex)
        return@patch
    }

    fun isNsfwViewingEnabled(preferences: Any?): Boolean {
        if (preferences == null || !nsfwViewingPreference.declaringClass.isInstance(preferences)) {
            return true
        }
        return nsfwViewingPreference.invoke(preferences) as? Boolean ?: true
    }

    // Feed images can open the viewer without the post going through the NSFW warning.
    runCatching {
        val getUserComponent = ::activeUserComponentGetMethod.method
        val getPreferences = ::activeUserComponentPreferencesMethod.method
        val handlers = listOf(
            "OnClickImageEventHandler" to Pair(::onClickImageMethod, ::onClickImageLinkField),
            "OnClickGalleryImageEventHandler" to Pair(::onClickGalleryImageMethod, ::onClickGalleryImageLinkField),
        )
        handlers.forEach { (name, pair) ->
            runCatching {
                val method = pair.first.method
                val linkField = pair.second.field.apply { isAccessible = true }
                method.hookMethod {
                    before {
                        val link = linkField.get(it.thisObject) ?: return@before
                        if (linkGetOver18.invoke(link) != true) return@before
                        val userComponent = getUserComponent.invoke(null) ?: return@before
                        val prefs = getPreferences.invoke(userComponent)
                        if (!isNsfwViewingEnabled(prefs)) {
                            it.result = kotlinUnit
                        }
                    }
                }
            }.onFailure { ex ->
                Logger.printException({ "PreventNsfwFlashing: $name hook failure" }, ex)
            }
        }
    }.onFailure { ex ->
        Logger.printException({ "PreventNsfwFlashing: feed image click hooks failure" }, ex)
    }

    // Show the empty post view of NSFW posts until the NSFW warning is shown.
    runCatching {
        val postStateLinkField = ::postDetailPostStateLinkField.field.apply { isAccessible = true }
        val postStateClass = postStateLinkField.declaringClass
        val mapperField = ::postDetailMapperField.field.apply { isAccessible = true }
        val mapperPreferencesField = ::postDetailMapperPreferencesField.field.apply { isAccessible = true }
        val producerField = ::postDetailProducerField.field.apply { isAccessible = true }
        val viewModelClass = producerField.declaringClass

        PostUnitViewStateFingerprint.method.hookMethod {
            before {
                val vm = it.thisObject?.takeIf(viewModelClass::isInstance)
                    ?: it.args?.firstOrNull { arg -> arg != null && viewModelClass.isInstance(arg) }
                    ?: return@before
                val postState = it.args?.firstOrNull { arg -> arg != null && postStateClass.isInstance(arg) }
                    ?: return@before
                val link = postStateLinkField.get(postState) ?: return@before
                if (linkGetOver18.invoke(link) != true) return@before
                val producer = producerField.get(vm) ?: return@before
                val mapper = mapperField.get(producer) ?: return@before
                val prefs = mapperPreferencesField.get(mapper)
                if (!isNsfwViewingEnabled(prefs)) {
                    it.setObjectExtra(POST_DETAIL_STATE_EXTRA, postState)
                    it.setObjectExtra(POST_DETAIL_ORIGINAL_LINK_EXTRA, link)
                    postStateLinkField.set(postState, null)
                }
            }
            after {
                val postState = it.getObjectExtra(POST_DETAIL_STATE_EXTRA) ?: return@after
                val link = it.getObjectExtra(POST_DETAIL_ORIGINAL_LINK_EXTRA) ?: return@after
                postStateLinkField.set(postState, link)
            }
        }
    }.onFailure { ex ->
        Logger.printException({ "PreventNsfwFlashing: PostUnitViewState hook failure" }, ex)
    }

    // Replace NSFW profiles with the NSFW warning before the profile is published to the header and feed.
    runCatching {
        val replaceScreen = ReplaceScreenFingerprint.method
        val nsfwBottomSheetCtor = classLoader.loadClass("com.reddit.agegating.impl.nsfw.composables.NsfwBottomSheet")
            .getConstructor(Bundle::class.java)
        val nsfwField = ::profileNsfwField.field.apply { isAccessible = true }
        val profileClass = nsfwField.declaringClass
        val contextProviderField = ::nsfwHomeContextProviderField.field.apply { isAccessible = true }
        val profileContextField = ::profileDetailsContextField.field.apply { isAccessible = true }
        val profilePreferencesField = ::profileDetailsPreferencesField.field.apply { isAccessible = true }
        val profileViewModelClass = profilePreferencesField.declaringClass

        val emitMethod = ::publishProfileEmitMethod.method
        val publishMethod = PublishProfileDetailsFingerprint.method
        val vmFieldInCoroutine = publishMethod.declaringClass.declaredFields
            .firstOrNull { it.type == profileViewModelClass }
            ?.apply { isAccessible = true }

        publishMethod.hookMethod(scopedHook(emitMethod) {
            before {
                if (innerDepth != 0) return@before
                val profile = it.args.firstOrNull { arg -> arg != null && profileClass.isInstance(arg) }
                    ?: return@before
                if (!nsfwField.getBoolean(profile)) return@before
                val vm = outerParam.thisObject?.let { target ->
                    if (profileViewModelClass.isInstance(target)) target
                    else vmFieldInCoroutine?.get(target)
                } ?: outerParam.args?.firstOrNull { arg -> arg != null && profileViewModelClass.isInstance(arg) }
                    ?: return@before
                val prefs = profilePreferencesField.get(vm)
                if (isNsfwViewingEnabled(prefs)) return@before

                val contextHolder = profileContextField.get(vm) ?: return@before
                val contextProvider = contextProviderField.get(contextHolder) ?: return@before
                val context = contextProvider.callMethod("invoke") as? Context ?: return@before
                Utils.runOnMainThread {
                    try {
                        if (context is Activity && (context.isFinishing || context.isDestroyed)) {
                            return@runOnMainThread
                        }
                        val arguments = Bundle().apply {
                            putString("tag_age_target_screen_page_type", "profile")
                        }
                        replaceScreen.invoke(null, context, nsfwBottomSheetCtor.newInstance(arguments))
                    } catch (ex: Exception) {
                        Logger.printException({ "showProfileWarning failure" }, ex)
                    }
                }
                it.result = null
            }
        })
    }.onFailure { ex ->
        Logger.printException({ "PreventNsfwFlashing: PublishProfileDetails hook failure" }, ex)
    }
}
