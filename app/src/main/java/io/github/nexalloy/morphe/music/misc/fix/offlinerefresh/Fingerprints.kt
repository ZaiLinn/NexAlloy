package io.github.nexalloy.morphe.music.misc.fix.offlinerefresh

import io.github.nexalloy.AllowAbstract
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import org.luckypray.dexkit.result.FieldUsingType

internal const val BACKGROUND_WORKER =
    "Lcom/google/android/libraries/youtube/common/backgroundtask/workmanager/BackgroundTaskWorker;"
private const val FUTURE = "com.google.common.util.concurrent.ListenableFuture"

/** Music 9.46.51: aaha.a(Bundle)I, the throttled offline refresh task. */
internal val offlineRefreshTask = findMethodDirect {
    findMethod {
        matcher {
            returnType("int")
            paramTypes("android.os.Bundle")
            usingStrings("identityId")
            usingNumbers(36_000_000L)
        }
    }.single()
}

internal val offlineRefreshTaskClass = findClassDirect { offlineRefreshTask().declaredClass!! }

/** Reads the feature provider then the actual executor provider, in that order. */
internal object BackgroundWorkerStartFingerprint : Fingerprint(
    definingClass = BACKGROUND_WORKER,
    returnType = "Lcom/google/common/util/concurrent/ListenableFuture;",
    parameters = emptyList(),
    filters = listOf(
        fieldAccess(definingClass = "this", opcode = Opcode.IGET_OBJECT),
        fieldAccess(definingClass = "this", opcode = Opcode.IGET_OBJECT),
    ),
)

internal val offlineWorkerExecutorProvider = findFieldDirect {
    BackgroundWorkerStartFingerprint.match().instructionMatches[1].instruction.fieldRef!!
}

internal val offlineWorkerControllerProvider = findFieldDirect {
    val executor = offlineWorkerExecutorProvider()
    val flags = BackgroundWorkerStartFingerprint.match().instructionMatches[0].instruction.fieldRef!!
    executor.declaredClass.fields.single {
        it.type.descriptor == executor.type.descriptor && it.descriptor != executor.descriptor &&
                it.descriptor != flags.descriptor
    }
}

internal val offlineWorkerParameters = findFieldDirect {
    BackgroundWorkerStartFingerprint().declaredClass!!.superClass!!.fields.single {
        it.typeName == "androidx.work.WorkerParameters"
    }
}

internal val offlineWorkerTags = findFieldDirect {
    offlineWorkerParameters().type.fields.single { it.typeName == "java.util.Set" }
}

/** Interface getter invoked reflectively on the runtime provider object; never hooked. */
@get:AllowAbstract
internal val offlineProviderGet = findMethodDirect {
    offlineWorkerExecutorProvider().type.methods.single {
        it.paramTypeNames.isEmpty() && it.returnTypeName == "java.lang.Object"
    }
}

internal val offlineBackgroundTaskControllerRun = findMethodDirect {
    findMethod {
        matcher {
            returnType("int")
            paramTypes("java.lang.String", "android.os.Bundle")
            usingStrings("Unknown task tag %s; aborting...")
        }
    }.single()
}

internal val offlineRegistryProvider = findFieldDirect {
    val providerType = offlineWorkerExecutorProvider().type.descriptor
    offlineBackgroundTaskControllerRun().usingFields.filter {
        it.usingType == FieldUsingType.Read && it.field.type.descriptor == providerType
    }.map { it.field }.distinctBy { it.descriptor }.single()
}

internal val offlineRegistryLookup = findMethodDirect {
    offlineBackgroundTaskControllerRun().invokes.single {
        it.paramTypeNames == listOf("java.lang.String") && it.returnType?.descriptor?.startsWith("L") == true
    }
}

internal val offlineNativeListeningDecorator = findMethodDirect {
    val submit = BackgroundWorkerStartFingerprint().invokes.single {
        it.paramTypeNames == listOf("java.util.concurrent.Callable") && it.returnTypeName == FUTURE
    }
    findMethod {
        matcher {
            declaredClass("com.google.common.util.concurrent.MoreExecutors")
            paramTypes("java.util.concurrent.ExecutorService")
            returnType(submit.className)
        }
    }.single()
}

internal val offlineBlockableGuard = findMethodDirect {
    findMethod {
        matcher {
            returnType("void")
            paramCount(0)
            usingStrings("Cannot block on non-blocking thread")
        }
    }.single()
}

/** Sets the host's blockable-thread policy on our dedicated threads only. */
internal val offlineMarkThreadBlockable = findMethodDirect {
    offlineBlockableGuard().declaredClass!!.methods.single { method ->
        method.returnTypeName == "void" && method.paramTypeNames.isEmpty() && method.invokes.any {
            it.className == "java.lang.ThreadLocal" && it.name == "set" &&
                    it.paramTypeNames == listOf("java.lang.Object")
        }
    }
}
