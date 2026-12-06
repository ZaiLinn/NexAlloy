/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5776
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.youtube.misc.fix.imagegradient

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Shader
import app.morphe.extension.youtube.patches.FixImageGradientEdgesPatch
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook

private val activeGradient = ThreadLocal<Shader?>()

/**
 * Litho draws an image with a gradient over it as two drawings with the shape of the image, each with its own
 * anti-aliased edge, and the image shows through the edge of the gradient as a light arc at the rounded corners.
 * RenderNext, which the app is not rendered with, draws the gradient with the image. An example is the blurred
 * avatar background at the bottom of the feed cards of a newer A/B test.
 */
internal val fixImageGradientEdgesPatch = patch(
    name = "<FixImageGradientEdges>",
    description = "Fixes the light edges at the rounded corners of the images with a gradient, such as the feed cards."
) {
    val holderField = ::gradientHolderField.field
    val gradField = ::gradientField.field
    val setShaderMethod = Paint::class.java.getDeclaredMethod("setShader", Shader::class.java)

    // Combine image shader + gradient into one ComposeShader, and temporarily null out the gradient field
    // while drawShapes runs so each shape skips its separate gradient draw pass.
    BorderImageProcessorDrawShapesFingerprint.hookMethod {
        before {
            val holder = holderField.get(it.thisObject) ?: return@before
            val gradient = gradField.get(holder) as? Shader ?: return@before
            it.setObjectExtra("gradientHolder", holder)
            it.setObjectExtra("savedGradient", gradient)
            it.setObjectExtra("previousActiveGradient", activeGradient.get())
            activeGradient.set(gradient)
            gradField.set(holder, null)
        }
        after {
            val holder = it.getObjectExtra("gradientHolder") ?: return@after
            val savedGradient = it.getObjectExtra("savedGradient")
            gradField.set(holder, savedGradient)
            val previous = it.getObjectExtra("previousActiveGradient") as? Shader
            if (previous == null) activeGradient.remove() else activeGradient.set(previous)
        }
    }

    BorderImageProcessorDrawShapesFingerprint.hookMethod(scopedHook(setShaderMethod) {
        before {
            val gradient = activeGradient.get() ?: return@before
            val shader = it.args[0] as? BitmapShader ?: return@before
            it.args[0] = FixImageGradientEdgesPatch.getImageShader(shader, gradient)
        }
    })
}
