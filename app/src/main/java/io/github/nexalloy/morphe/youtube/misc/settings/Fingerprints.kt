package io.github.nexalloy.morphe.youtube.misc.settings

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.resourceMappings
import io.github.nexalloy.morphe.string
import java.lang.reflect.Modifier
import org.luckypray.dexkit.query.enums.StringMatchType

val PreferenceFragmentCompatClass = findClassDirect {
    findClass {
        matcher {
            usingStrings(
                "Could not create RecyclerView",
                "Content has view with id attribute 'android.R.id.list_container' that is not a ViewGroup class",
                "androidx.preference.PreferenceFragmentCompat.PREFERENCE_ROOT"
            )
        }
    }.single()
}

val PreferenceFragmentCompat_addPreferencesFromResource = findMethodDirect {
    PreferenceFragmentCompatClass().let { preferenceFragmentCompat ->
        preferenceFragmentCompat.findMethod {
            matcher {
                returnType = "void"
                paramTypes("int")
            }
        }.singleOrNull() ?: preferenceFragmentCompat.findMethod {
            matcher {
                name = "addPreferencesFromResource"
            }
        }.single()
    }
}

val licenseActivityClass = findClassDirect {
    findClass {
        matcher {
            className(".LicenseActivity", StringMatchType.EndsWith)
        }
    }.single()
}

val licenseActivitySuperOnCreate = findMethodDirect {
    licenseActivityClass().superClass!!.findMethod { matcher { name = "onCreate" } }.single()
}

val licenseActivityOnCreateFingerprint = findMethodDirect {
    licenseActivityClass().findMethod { matcher { name = "onCreate" } }.single()
}

val licenseActivityNOTonCreate = findMethodListDirect {
    licenseActivityClass().methods.filter { it.name != "onCreate" && it.isMethod }
}

val appearanceStringId get() = resourceMappings["string", "app_theme_appearance_dark"]

val setThemeFingerprint = findMethodDirect {
    findMethod {
        matcher {
            modifiers = Modifier.PUBLIC or Modifier.FINAL
            paramCount = 0
            addUsingNumber(appearanceStringId)
        }
    }.single { it.returnTypeName != "void" }
}

internal object BottomUiContainerOnLayoutFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/apps/youtube/app/common/ui/bottomui/BottomUiContainer;",
    name = "onLayout",
    filters = listOf(
        methodCall(smali = "Landroid/widget/FrameLayout;->onLayout(ZIIII)V")
    )
)

// The shown-view fields are resolved as one dataflow pair: the View whose getTop()
// result is stored into the container's int field after super.onLayout. Anchoring
// the View field on getTop()'s receiver register and the int field on the following
// MOVE_RESULT register avoids picking unrelated View or int fields when onLayout
// touches more than one of each. A failed pairing resolves to nothing and the
// patch falls back to the legacy global FrameLayout.onLayout hook.
internal val bottomUiShownViewField = findFieldDirect {
    val instructions = BottomUiContainerOnLayoutFingerprint().instructions
    val getTopIndex = instructions.indexOfFirst {
        it.methodRef?.descriptor == "Landroid/view/View;->getTop()I"
    }
    val receiver = instructions[getTopIndex].register(0)
    instructions.take(getTopIndex).last {
        it.opcode == Opcode.IGET_OBJECT.opCode &&
            it.fieldRef?.typeSign == "Landroid/view/View;" &&
            it.registerOrNull(0) == receiver
    }.fieldRef!!
}

internal val bottomUiShownTopField = findFieldDirect {
    val instructions = BottomUiContainerOnLayoutFingerprint().instructions
    val getTopIndex = instructions.indexOfFirst {
        it.methodRef?.descriptor == "Landroid/view/View;->getTop()I"
    }
    val topResultRegister = instructions.getOrNull(getTopIndex + 1)
        ?.takeIf { it.opcode == Opcode.MOVE_RESULT.opCode }?.register(0)
        ?: throw IllegalArgumentException("getTop() result is not stored directly into a register")
    instructions.drop(getTopIndex + 1).first {
        it.opcode == Opcode.IPUT.opCode &&
            it.fieldRef?.typeSign == "I" &&
            it.registerOrNull(0) == topResultRegister
    }.fieldRef!!
}
