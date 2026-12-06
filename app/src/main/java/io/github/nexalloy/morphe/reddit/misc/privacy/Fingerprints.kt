package io.github.nexalloy.morphe.reddit.misc.privacy

import io.github.nexalloy.RequireAppVersion
import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.InstructionLocation.MatchAfterImmediately
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.StrictQuery
import io.github.nexalloy.morphe.fieldAccess
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.methodCall
import io.github.nexalloy.morphe.newInstance

private val shortUrlContinuation = newInstance(
    $$"Lcom/reddit/sharing/data/source/remote/RemoteGqlSharingDataSource$getShortUrl$1;"
)

@RequireAppVersion(minVersion = "2026.24.0")
internal object GetShortUrlFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/String;", "Lkotlin/coroutines/jvm/internal/ContinuationImpl;"),
    filters = listOf(
        shortUrlContinuation,
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Lcom/reddit/sharing/custom/url/shortening/ShortUrlError;",
            name = "UNKNOWN_ERROR"
        ),
        methodCall(name = "<init>", opcode = Opcode.INVOKE_DIRECT, location = MatchAfterImmediately())
    )
)

@RequireAppVersion(maxVersion = "2026.23.99")
@StrictQuery
internal object GetShortUrlLegacyFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/String;", "Lkotlin/coroutines/jvm/internal/ContinuationImpl;"),
    filters = listOf(shortUrlContinuation)
)

@get:RequireAppVersion(minVersion = "2026.24.0")
internal val shortUrlErrorField = findFieldDirect {
    GetShortUrlFingerprint.instructionMatches[1].instruction.fieldRef!!
}

@get:RequireAppVersion(minVersion = "2026.24.0")
internal val shortUrlErrorConstructor = findMethodDirect {
    GetShortUrlFingerprint.instructionMatches[2].instruction.methodRef!!
}

internal object ShareLinkFormatterFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/String;",
    parameters = listOf("Ljava/lang/String;", "Ljava/util/Map;"),
    filters = listOf(
        methodCall(smali = "Landroid/net/Uri${'$'}Builder;->clearQuery()Landroid/net/Uri${'$'}Builder;")
    )
)
