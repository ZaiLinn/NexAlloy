package io.github.nexalloy.morphe.youtube.misc.fix.mediasessionstop

import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterWithin
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.StringComparisonType
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findFieldListDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.opcode
import io.github.nexalloy.morphe.string
import io.github.nexalloy.morphe.youtube.shared.YOUTUBE_MAIN_ACTIVITY_CLASS_TYPE
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData

internal const val MEDIA_SESSION_OWNER_FEATURE_FLAG = 45857115L

/**
 * Starts the media session shared by all players.
 */
internal object MediaSessionStartFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    strings = listOf("MediaSession setActive(true)")
)

/**
 * Stops the media session shared by all players (the parameter is true if the playback is destroyed).
 */
internal object MediaSessionStopFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Z"),
    strings = listOf("MediaSession setActive(false)")
)

/**
 * Stops the background playback: removes the media notification and stops the background player service.
 * Reads the state of the transition of the playback to the background first.
 */
internal object BackgroundPlaybackStopFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        // State of the transition.
        fieldAccess(opcode = Opcode.IGET, definingClass = "this", type = "I"),
        opcode(Opcode.IF_NE, location = MatchAfterWithin(4)),
        // 21.04+ starts with "%s: ".
        string(
            "About to stop background service while in a pending state.",
            StringComparisonType.ENDS_WITH
        )
    )
)

internal val backgroundPlaybackTransitionStateField = findFieldDirect {
    BackgroundPlaybackStopFingerprint.instructionMatches[0].instruction.fieldRef!!
}

/**
 * Binds the background player service, and moves it to the foreground with the media notification
 * if the video is playing and the app is in the background.
 */
internal object BackgroundPlaybackToForegroundFingerprint : Fingerprint(
    classFingerprint = BackgroundPlaybackStopFingerprint,
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        methodCall(smali = "Landroid/content/Context;->bindService(Landroid/content/Intent;Landroid/content/ServiceConnection;I)Z"),
        // Video is playing.
        fieldAccess(opcode = Opcode.IGET_BOOLEAN, definingClass = "this", type = "Z"),
        opcode(Opcode.IF_EQZ, location = MatchAfterImmediately()),
        // App is in the background.
        fieldAccess(opcode = Opcode.IGET_OBJECT, definingClass = "this", location = MatchAfterImmediately()),
        fieldAccess(opcode = Opcode.IGET_BOOLEAN, type = "Z", location = MatchAfterImmediately()),
        opcode(Opcode.IF_EQZ, location = MatchAfterImmediately()),
        // Moves the service to the foreground.
        methodCall(
            opcode = Opcode.INVOKE_VIRTUAL,
            definingClass = "this",
            parameters = listOf(),
            location = MatchAfterImmediately()
        )
    )
)

internal val backgroundPlaybackIsPlayingField = findFieldDirect {
    BackgroundPlaybackToForegroundFingerprint.instructionMatches[1].instruction.fieldRef!!
}

internal val backgroundPlaybackAppStateField = findFieldDirect {
    BackgroundPlaybackToForegroundFingerprint.instructionMatches[3].instruction.fieldRef!!
}

internal val backgroundPlaybackIsInBackgroundField = findFieldDirect {
    BackgroundPlaybackToForegroundFingerprint.instructionMatches[4].instruction.fieldRef!!
}

/**
 * Prepares the background playback when the video starts playing, if the video can play in the background:
 * binds the background player service and moves it to the foreground with the media notification.
 * The eligibility check must precede the foreground call; the other caller checks a condition afterward.
 */
@StrictQuery
internal object BackgroundPlaybackPrepareFingerprint : Fingerprint(
    classFingerprint = BackgroundPlaybackStopFingerprint,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf(),
    filters = listOf(
        // If the video can play in the background.
        methodCall(definingClass = "this", returnType = "Z", parameters = listOf()),
        methodCall(
            reference = { BackgroundPlaybackToForegroundFingerprint() },
            location = MatchAfterWithin(3)
        )
    )
)

/**
 * Constructor of the class of [BackgroundPlaybackStopFingerprint]. Sets the state of the transition
 * of the playback to the background to idle.
 */
internal object BackgroundPlaybackConstructorFingerprint : Fingerprint(
    classFingerprint = BackgroundPlaybackStopFingerprint,
    name = "<init>",
    filters = listOf(
        // Super constructor.
        methodCall(opcode = Opcode.INVOKE_DIRECT, definingClass = "Ljava/lang/Object;", name = "<init>"),
        // Idle.
        opcode(Opcode.CONST_4),
        fieldAccess(
            opcode = Opcode.IPUT,
            definingClass = "this",
            type = "I",
            location = MatchAfterImmediately()
        )
    )
)

internal object MainActivityOnPauseFingerprint : Fingerprint(
    definingClass = YOUTUBE_MAIN_ACTIVITY_CLASS_TYPE,
    name = "onPause",
    returnType = "V",
    parameters = listOf()
)

internal object MainActivityOnStopFingerprint : Fingerprint(
    definingClass = YOUTUBE_MAIN_ACTIVITY_CLASS_TYPE,
    name = "onStop",
    returnType = "V",
    parameters = listOf()
)

/**
 * Every method that calls [reference]. Use with [Fingerprint.matchAllOrNull].
 */
internal fun methodCallFingerprint(reference: DexKitBridge.() -> MethodData) = Fingerprint(
    filters = listOf(methodCall(reference = reference))
)

internal val sessionStartCallers = findMethodListDirect {
    methodCallFingerprint { MediaSessionStartFingerprint() }
        .matchAllOrNull()?.map { it.method } ?: emptyList()
}

internal val sessionStopCallers = findMethodListDirect {
    methodCallFingerprint { MediaSessionStopFingerprint() }
        .matchAllOrNull()?.map { it.method } ?: emptyList()
}

internal val backgroundPlaybackStopCallers = findMethodListDirect {
    methodCallFingerprint { BackgroundPlaybackStopFingerprint() }
        .matchAllOrNull()?.map { it.method } ?: emptyList()
}

/**
 * The fields of the player classes that hold the shared media session. Upstream reads the
 * player from these fields right before the session or background playback methods are called.
 * The fields are declared by the classes of the call sites, and a candidate object is the
 * player if it holds the called session or background playback object in one of these fields.
 */
internal val mediaSessionPlayerFields = findFieldListDirect {
    val sessionClass = MediaSessionStartFingerprint().declaredClass!!

    (sessionStartCallers() + sessionStopCallers() + backgroundPlaybackStopCallers())
        .mapNotNull { it.declaredClass }
        .distinct()
        .flatMap { it.fields }
        .filter { it.type.descriptor == sessionClass.descriptor }
}
