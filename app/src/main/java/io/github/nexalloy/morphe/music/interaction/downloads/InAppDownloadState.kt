/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 *
 * Runtime port of InAppDownloadState
 * (morphe-patches/patches/src/main/kotlin/app/morphe/patches/music/interaction/downloads/InAppDownloadState.kt).
 */

package io.github.nexalloy.morphe.music.interaction.downloads

import android.content.Context
import android.graphics.drawable.Drawable
import android.widget.TextView
import app.morphe.extension.music.patches.downloads.InAppDownloadState
import com.google.common.util.concurrent.ListenableFuture
import de.robv.android.xposed.XC_MethodHook
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.ScopedHook
import io.github.nexalloy.callMethod
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.ResourceType
import io.github.nexalloy.morphe.getResourceId
import io.github.nexalloy.morphe.music.layout.hide.flyoutmenu.MenuItemIconFingerprint
import io.github.nexalloy.morphe.shared.misc.litho.context.ConversionContext
import io.github.nexalloy.morphe.shared.misc.textcomponent.TextComponentLookupFingerprint
import io.github.nexalloy.morphe.shared.misc.textcomponent.textComponentTextField
import io.github.nexalloy.scopedHook
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executor
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/**
 * Bridges a host-classloader `ListenableFuture` to the module-classloader [ListenableFuture].
 * `java.util.concurrent.Future` is shared via the boot classloader, while `ListenableFuture`
 * can be loaded separately by the host and the module.
 */
private class HostListenableFutureAdapter(
    private val hostFuture: Future<*>
) : ListenableFuture<Any?> {
    override fun addListener(listener: Runnable, executor: Executor) {
        hostFuture.callMethod("addListener", listener, executor)
    }

    override fun cancel(mayInterruptIfRunning: Boolean): Boolean =
        hostFuture.cancel(mayInterruptIfRunning)

    override fun isCancelled(): Boolean = hostFuture.isCancelled
    override fun isDone(): Boolean = hostFuture.isDone
    override fun get(): Any? = hostFuture.get()
    override fun get(timeout: Long, unit: TimeUnit): Any? = hostFuture.get(timeout, unit)
}

/**
 * Keeps EndpointResolver wrappers alive for exactly as long as their host resolver instances,
 * matching the WeakReference semantics of [InAppDownloadState.setEndpointResolver].
 */
private val endpointResolverWrappers =
    Collections.synchronizedMap(WeakHashMap<Any, InAppDownloadState.EndpointResolver>())

/**
 * Shows the downloaded songs in their menus, and asks to remove the download
 * when the download button of a downloaded song is tapped.
 */
internal fun PatchExecutor.hookInAppDownloadState(
    parseMessage: (defaultInstance: Any, bytes: ByteArray) -> Any?,
    hookRegion: (name: String, block: () -> Unit) -> Unit,
) {
    // The resolver of the offline video endpoint is created when a download is first tapped.
    hookRegion("download endpoint resolver") {
        val resolveMethod = MusicOfflineVideoEndpointFingerprint.method.apply { isAccessible = true }
        val commandDefault = ::musicOfflineVideoEndpointCommandDefaultInstance.field.get(null)!!
        MusicOfflineVideoEndpointConstructorFingerprint.hookMethod {
            after {
                val resolver = it.thisObject ?: return@after
                val wrapper = endpointResolverWrappers.getOrPut(resolver) {
                    InAppDownloadState.EndpointResolver { bytes ->
                        val command = parseMessage(commandDefault, bytes) ?: return@EndpointResolver
                        resolveMethod.invoke(resolver, command, HashMap<Any, Any>())
                    }
                }
                InAppDownloadState.setEndpointResolver(wrapper)
            }
        }
    }

    // Track store of the download controller, used to check whether a song is already downloaded.
    hookRegion("download track store") {
        val readTrackState = ::musicTrackStoreReadStateMethod.method.apply { isAccessible = true }
        val isDownloadComplete = ::musicTrackStoreIsDownloadCompleteMethod.method.apply { isAccessible = true }
        MusicTrackStoreConstructorFingerprint.hookMethod {
            after {
                val store = it.thisObject ?: return@after
                InAppDownloadState.setTrackStore(object : InAppDownloadState.TrackStore {
                    override fun patch_readTrackState(videoId: String): ListenableFuture<*> {
                        val future = readTrackState.invoke(store, videoId)
                        return if (future is ListenableFuture<*>) {
                            future
                        } else {
                            HostListenableFutureAdapter(future as Future<*>)
                        }
                    }

                    override fun patch_isDownloadComplete(trackState: Any): Boolean =
                        isDownloadComplete.invoke(store, trackState) as Boolean
                })
            }
        }
    }

    // Ask to remove the download instead of showing "Video already saved".
    hookRegion("download already saved") {
        val alreadySavedStringId = getResourceId(ResourceType.STRING, "video_already_added_to_offline")
        val videoIdField = ::musicVideoAlreadySavedVideoIdField.field.apply { isAccessible = true }
        val toastMethod = ::musicVideoAlreadySavedToastMethod.method
        val isVoidToast = toastMethod.returnType == Void.TYPE

        MusicVideoAlreadySavedFingerprint.hookMethod(scopedHook(toastMethod) {
            before {
                if (it.args.none { arg -> arg == alreadySavedStringId }) return@before
                val callbackInstance = outerParam.thisObject ?: return@before
                val handled = InAppDownloadState.onAlreadySaved {
                    videoIdField.get(callbackInstance) as? String ?: ""
                }
                if (handled && isVoidToast) {
                    it.result = null
                }
            }
        })
    }

    // Native menus, such as the menus of the downloads list, bind their labels to text views.
    hookRegion("native menu download label") {
        val setText = TextView::class.java.getMethod("setText", CharSequence::class.java)
        MenuItemIconFingerprint.hookMethod(scopedHook(setText) {
            after {
                if (it.hasThrowable()) return@after
                val textView = it.thisObject as? TextView ?: return@after
                InAppDownloadState.onNativeMenuLabelBound(textView)
            }
        })
    }

    // Litho menus reuse the labels they cached, so the label is updated when it's bound.
    hookRegion("litho menu download label") {
        val textField = ::textComponentTextField.field.apply { isAccessible = true }
        TextComponentLookupFingerprint.hookMethod {
            after {
                if (it.hasThrowable()) return@after
                val data = it.result ?: return@after
                val original = textField.get(data) as? CharSequence ?: return@after
                val updated = InAppDownloadState.onLithoMenuLabelBound(original)
                if (updated !== original) {
                    textField.set(data, updated)
                }
            }
        }
    }

    // Litho menu download icon: mark the image source during conversion and wrap the drawable.
    hookRegion("litho menu download icon") {
        val sourceResourceIdMethod = ::elementsSourceResourceIdMethod.method.apply { isAccessible = true }
        val sourceField = ::elementsGlideImageSourceField.field.apply { isAccessible = true }
        val androidContextField = ::elementsAndroidContextField.field.apply { isAccessible = true }
        val converterMethod = ::elementsGlideImageConverterMethod.method
        val glideInit = GlideImageFingerprint.member

        val createdGlideImage = ThreadLocal<Any?>()
        val converterHook = object : ScopedHook() {
            override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
                super.beforeHookedMethod(param)
                createdGlideImage.set(null)
            }

            override fun afterHookedMethod(param: XC_MethodHook.MethodHookParam) {
                val glideImage = createdGlideImage.get()
                createdGlideImage.set(null)
                super.afterHookedMethod(param)
                if (param.hasThrowable() || glideImage == null) return
                val componentContext = param.args.getOrNull(0) ?: return
                val rawConversionContext = param.args.getOrNull(1) ?: return
                val androidContext = androidContextField.get(componentContext) as? Context ?: return
                val imageSource = sourceField.get(glideImage) ?: return
                val resourceId = sourceResourceIdMethod.invoke(null, androidContext, imageSource) as? Int ?: return
                InAppDownloadState.markLithoMenuIcon(
                    ConversionContext(rawConversionContext),
                    imageSource,
                    resourceId
                )
            }
        }
        converterHook.hookInnerMethod(
            glideInit,
            { },
            { innerParam ->
                if (!innerParam.hasThrowable()) {
                    createdGlideImage.set(innerParam.thisObject)
                }
            }
        )
        converterMethod.hookMethod(converterHook)

        // Wrap the final drawable after the app has applied the native theme and image styling.
        ElementsImageTargetFingerprint.hookMethod {
            after {
                if (it.hasThrowable()) return@after
                val result = it.result as? Drawable ?: return@after
                val imageSource = it.args.getOrNull(1) ?: return@after
                it.result = InAppDownloadState.wrapLithoMenuIcon(result, imageSource)
            }
        }
    }
}
