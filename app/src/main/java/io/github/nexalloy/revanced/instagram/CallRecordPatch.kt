// Adapted from SysAdminDoc/HushGram (GPL-3.0): patches/instagram/direct/calls/CallRecorderPatch.kt
// (record-calls bytecode patch) — translated to runtime hooks: instead of injecting the
// extension into constructor returns and rewriting the sink's superclass, the constructors
// of the engine's AudioApi proxy and CallModel are hooked after they run, and the sink
// subclass extends the host's AudioSourceSink through the module's compileOnly stub.
package io.github.nexalloy.revanced.instagram

import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

/** Instagram release the rsys call-engine bindings were verified against. */
internal const val CALL_RECORD_SUPPORTED_INSTAGRAM_VERSION = "457.0.0.55.73"

/** The call engine's audio API as Java holds it, a native proxy Instagram keeps by name. */
private const val AUDIO_API_PROXY = "com.facebook.rsys.audio.gen.AudioApi\$CProxy"

/** One state of a call, which the engine makes anew each time something about the call changes. */
private const val CALL_MODEL = "com.facebook.rsys.call.gen.CallModel"

/** What the engine hands a person's decoded sound to. */
private const val AUDIO_SOURCE_SINK = "com.facebook.rsys.audio.gen.AudioSourceSink"

/**
 * Adds a record button to the Instagram call screen that saves both sides of the call as
 * an .m4a in Music/Instagram (Instagram 457.0.0.55.73 only).
 *
 * Instagram's calls run in its native call engine, which plays and records below Java,
 * so the recording taps the engine's own sinks instead: one per person on the call,
 * mixed at 48 kHz mono and encoded as AAC-LC. If the engine closes Instagram while
 * taking a recording's sinks (a crash some phones show), recording is refused for the
 * rest of the process so the next tap doesn't close it again.
 *
 * Recording calls may require everyone's consent and is regulated differently by
 * jurisdiction; use it lawfully.
 */
val InstagramCallRecorder = patch(
    name = "Record calls",
    description = "Adds a record button to the call screen that saves both sides of the call to Music/Instagram. " +
        "Recording calls may require consent and may be illegal where you live; comply with local laws. " +
        "(Instagram $CALL_RECORD_SUPPORTED_INSTAGRAM_VERSION only)",
) {
    val versionName = appContext.packageManager
        .getPackageInfo(appContext.packageName, 0).versionName
    if (versionName != CALL_RECORD_SUPPORTED_INSTAGRAM_VERSION) {
        Logger.printInfo {
            "Record calls: unsupported Instagram version $versionName, skipping"
        }
        return@patch
    }

    val audioApiClass = runCatching { Class.forName(AUDIO_API_PROXY, false, classLoader) }
        .getOrElse {
            Logger.printException({ "Record calls: no $AUDIO_API_PROXY, installing nothing" }, it)
            return@patch
        }
    val callModelClass = runCatching { Class.forName(CALL_MODEL, false, classLoader) }
        .getOrElse {
            Logger.printException({ "Record calls: no $CALL_MODEL, installing nothing" }, it)
            return@patch
        }

    // Fail closed before hooking anything: the host's sink class must be exactly what the
    // compileOnly stub promises, or the engine would refuse the recording's sinks at
    // runtime (and the sink overrides would no longer match).
    val bindingsReady = runCatching {
        val sinkClass = Class.forName(AUDIO_SOURCE_SINK, false, classLoader)
        // The host sink initializes a native converter in its static initializer.
        // Inspect the subclass without constructing it before rsys starts.
        val sinkImplementation = CallRecordAudioSink::class.java.asSubclass(sinkClass)
        val sinkShape = SINK_ENGINE_METHODS.all { name ->
            val callback = sinkClass.declaredMethods.singleOrNull { it.name == name }
                ?: return@all false
            sinkImplementation.getDeclaredMethod(name, *callback.parameterTypes).returnType == callback.returnType
        }
        val apiHasSinkMethods = audioApiClass.methods.any {
            it.name == "addSink" && it.parameterCount == 3 &&
                it.parameterTypes[0] == String::class.java &&
                it.parameterTypes[1] == Int::class.javaPrimitiveType &&
                it.parameterTypes[2] == sinkClass
        }
        sinkShape && apiHasSinkMethods
    }.getOrElse {
        Logger.printException({ "Record calls: sink binding check failed, installing nothing" }, it)
        return@patch
    }
    if (!bindingsReady) {
        Logger.printException {
            "Record calls: $AUDIO_SOURCE_SINK or $AUDIO_API_PROXY does not match the expected " +
                "shape on $CALL_RECORD_SUPPORTED_INSTAGRAM_VERSION, installing nothing"
        }
        return@patch
    }

    // Any AudioApi$CProxy the engine makes is the call's audio API.
    runCatching {
        for (constructor in audioApiClass.declaredConstructors) {
            constructor.isAccessible = true
            constructor.hookMethod {
                after { param -> CallRecordEngine.onAudioApi(param.thisObject) }
            }
        }
    }.onFailure {
        Logger.printException({ "Record calls: audio API hook failed" }, it)
        return@patch
    }

    // Each state of a call the engine makes names the call's people.
    runCatching {
        for (constructor in callModelClass.declaredConstructors) {
            constructor.isAccessible = true
            constructor.hookMethod {
                after { param -> CallRecordEngine.onCallModel(param.thisObject) }
            }
        }
    }.onFailure {
        Logger.printException({ "Record calls: call model hook failed" }, it)
        return@patch
    }

    // The record pill goes on the call screen.
    runCatching {
        CallRecordEngine.checkCrashMark(appContext)
        appContext.registerActivityLifecycleCallbacks(CallRecordWatcher())
    }.onFailure {
        Logger.printException({ "Record calls: call screen watcher failed" }, it)
    }

    Logger.printInfo { "Record calls installed (Instagram $CALL_RECORD_SUPPORTED_INSTAGRAM_VERSION)" }
}

/** The engine's sink callbacks: a frame goes to the recorder, the rest are ignored. */
private val SINK_ENGINE_METHODS = setOf("onFrame", "onEncodedPacket", "onPositionUpdate")
