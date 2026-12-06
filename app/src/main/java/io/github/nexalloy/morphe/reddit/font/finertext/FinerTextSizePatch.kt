/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/5605
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package io.github.nexalloy.morphe.reddit.font.finertext

import app.morphe.extension.reddit.patches.FinerTextSizePatch
import app.morphe.extension.shared.Logger
import io.github.nexalloy.morphe.reddit.misc.settings.SettingsHook
import io.github.nexalloy.morphe.setExtensionIsPatchIncluded
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

val RedditFinerTextSize = patch(
    name = "Finer text size",
    description = "Adds an option to give the Increase text size slider finer steps, from 85% to 200%.",
) {
    dependsOn(SettingsHook)
    setExtensionIsPatchIncluded(FinerTextSizePatch::class.java)

    val stepsField = ::textSizeStepsField.field.apply { isAccessible = true }
    val original = stepsField.get(null) as? List<*> ?: return@patch
    val updated = FinerTextSizePatch.getTextSizeSteps(original)
    if (updated === original || updated.isEmpty()) return@patch

    stepsField.set(null, updated)

    // Update any static slider range / step count fields computed from the steps list in <clinit>.
    val origSize = original.size
    val newSize = updated.size
    val origFirst = (original.firstOrNull() as? Number)?.toFloat()
    val origLast = (original.lastOrNull() as? Number)?.toFloat()
    val newFirst = (updated.firstOrNull() as? Number)?.toFloat()
    val newLast = (updated.lastOrNull() as? Number)?.toFloat()

    for (field in stepsField.declaringClass.declaredFields) {
        if (field == stepsField || !Modifier.isStatic(field.modifiers)) continue
        try {
            field.isAccessible = true
            when (field.type) {
                Int::class.javaPrimitiveType -> {
                    when (field.getInt(null)) {
                        origSize -> field.setInt(null, newSize)
                        origSize - 1 -> field.setInt(null, newSize - 1)
                        origSize - 2 -> field.setInt(null, newSize - 2)
                    }
                }
                Float::class.javaPrimitiveType -> {
                    val value = field.getFloat(null)
                    when {
                        value == (origSize - 1).toFloat() -> field.setFloat(null, (newSize - 1).toFloat())
                        origFirst != null && newFirst != null && value == origFirst -> field.setFloat(null, newFirst)
                        origLast != null && newLast != null && value == origLast -> field.setFloat(null, newLast)
                    }
                }
                else -> {
                    val value = field.get(null) ?: continue
                    val floatFields = value.javaClass.declaredFields.filter {
                        !Modifier.isStatic(it.modifiers) && it.type == Float::class.javaPrimitiveType
                    }
                    if (floatFields.size == 2) {
                        val startField = floatFields[0].apply { isAccessible = true }
                        val endField = floatFields[1].apply { isAccessible = true }
                        val start = startField.getFloat(value)
                        val end = endField.getFloat(value)
                        when {
                            start == 0f && end == (origSize - 1).toFloat() -> {
                                endField.setFloat(value, (newSize - 1).toFloat())
                            }
                            origFirst != null && origLast != null && newFirst != null && newLast != null &&
                                start == origFirst && end == origLast -> {
                                startField.setFloat(value, newFirst)
                                endField.setFloat(value, newLast)
                            }
                        }
                    }
                }
            }
        } catch (ex: Exception) {
            Logger.printException({ "FinerTextSize derived field update failed: ${field.name}" }, ex)
        }
    }
}
