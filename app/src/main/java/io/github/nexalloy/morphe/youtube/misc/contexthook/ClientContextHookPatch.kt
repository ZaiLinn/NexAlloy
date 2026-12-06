package io.github.nexalloy.morphe.youtube.misc.contexthook

import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.youtube.misc.playservice.VersionCheck
import io.github.nexalloy.morphe.youtube.misc.playservice.is_21_20_or_greater
import io.github.nexalloy.morphe.youtube.misc.playservice.is_21_21_or_greater
import io.github.nexalloy.patch
import org.luckypray.dexkit.wrap.DexMethod
import java.lang.reflect.Field
import java.lang.reflect.Method

enum class Endpoint {
    BROWSE(BrowseEndpointParentFingerprint),
    GET_WATCH({ ::GetWatchEndpointConstructor.dexMethodList }),
    GUIDE(GuideEndpointConstructorFingerprint),
    NEXT(NextEndpointParentFingerprint),
    PLAYER(PlayerEndpointParentFingerprint),
    REEL(
        // 21.21+ removed "reel/create_reel_items" and the replacement isn't clear.
        *(arrayOf(
            ReelItemWatchEndpointConstructorFingerprint,
            ReelWatchSequenceEndpointConstructorFingerprint,
        ) + if (!is_21_21_or_greater) arrayOf(ReelCreateItemsEndpointConstructorFingerprint) else emptyArray())
    ),
    SEARCH(SearchRequestBuildParametersFingerprint),
    TRANSCRIPT(TranscriptEndpointConstructorFingerprint);

    val matchers: List<PatchExecutor.() -> List<DexMethod>>
    val hooks = mutableListOf<(request: Any, clientInfo: Any) -> Unit>()
    val contextHooks = mutableListOf<(request: Any, context: Any) -> Unit>()

    constructor(vararg parentFingerprints: Fingerprint) {
        this.matchers = parentFingerprints.map { { listOf(it.dexMethod) } }
    }

    constructor(vararg parentFingerprints: PatchExecutor.() -> List<DexMethod>) {
        this.matchers = parentFingerprints.toList()
    }
}

val clientContextHookPatch = patch(
    description = "Hooks the context body of the endpoint.",
) {
    dependsOn(VersionCheck)

    val clientInfoField = ::clientInfoField.field
    val messageLiteBuilderField = ::messageLiteBuilderField.field.apply { isAccessible = true }
    messageLiteBuilderFieldRef = messageLiteBuilderField
    val messageLiteBuilderClass = messageLiteBuilderField.declaringClass
    val messageLiteClass = messageLiteBuilderField.type
    messageLiteToBuilderMethodRef = messageLiteClass.getMethod("toBuilder")
    messageLiteBuilderCopyOnWriteMethodRef = messageLiteBuilderClass.getMethod("copyOnWrite")
    messageLiteBuilderBuildMethodRef = messageLiteBuilderClass.getMethod("build")

    val messageLiteBuilderMethod = if (is_21_20_or_greater)
        ::messageLiteBuilderMethod.method else
        ::messageLiteBuilderMethodLegacy.method

    clientVersionFieldRef = ::clientVersionField.field
    osNameFieldRef = ::osNameField.field
    userIncognitoFieldRef = ::userIncognitoField.field.apply { isAccessible = true }
    userInfoFieldRef = ::userInfoField.field.apply { isAccessible = true }
//    clientFormFactorFieldRef = ::clientFormFactorField.field

    Endpoint.entries.forEach { endpoint ->
        endpoint.matchers.forEach { matcher ->
            matcher().forEach { method ->
                method.hookMethod {
                    after {
                        val context = it.thisObject
                            .let { messageLiteBuilderMethod(it) }
                            ?.let { messageLiteBuilderField.get(it) }
                            ?: return@after

                        if (endpoint.contextHooks.isNotEmpty()) {
                            endpoint.contextHooks.forEach { hook ->
                                hook(it.thisObject, context)
                            }
                        }

                        val clientInfo = clientInfoField.get(context)
                        if (clientInfo != null) {
                            endpoint.hooks.forEach { hook ->
                                hook(it.thisObject, clientInfo)
                            }
                        }
                    }
                }
            }
        }
    }
}

lateinit var clientVersionFieldRef: Field
lateinit var osNameFieldRef: Field
private lateinit var messageLiteBuilderFieldRef: Field
private lateinit var messageLiteToBuilderMethodRef: Method
private lateinit var messageLiteBuilderCopyOnWriteMethodRef: Method
private lateinit var messageLiteBuilderBuildMethodRef: Method
private lateinit var userIncognitoFieldRef: Field
private lateinit var userInfoFieldRef: Field
//lateinit var clientFormFactorFieldRef: Field

fun addClientVersionHook(endPoint: Endpoint, hook: (String?) -> String) {
    endPoint.hooks.add { _, clientInfo ->
        clientVersionFieldRef.set(clientInfo, hook(clientVersionFieldRef.get(clientInfo) as String?))
    }
}

fun addOSNameHook(endPoint: Endpoint, hook: (String?) -> String) {
    endPoint.hooks.add { _, clientInfo ->
        osNameFieldRef.set(clientInfo, hook(osNameFieldRef.get(clientInfo) as String?))
    }
}

fun addUserIncognitoHook(endPoint: Endpoint, hook: (Boolean) -> Boolean) {
    endPoint.contextHooks.add { _, context ->
        val userInfo = userInfoFieldRef.get(context) ?: return@add
        val current = userIncognitoFieldRef.getBoolean(userInfo)
        val updated = hook(current)
        if (current == updated) return@add
        val builder = messageLiteToBuilderMethodRef.invoke(userInfo)
        messageLiteBuilderCopyOnWriteMethodRef.invoke(builder)
        val mutableUserInfo = messageLiteBuilderFieldRef.get(builder)
        userIncognitoFieldRef.setBoolean(mutableUserInfo, updated)
        val built = messageLiteBuilderBuildMethodRef.invoke(builder)
        userInfoFieldRef.set(context, built)
    }
}

fun addRequestContextHook(endPoint: Endpoint, hook: (request: Any, clientInfo: Any) -> Unit) {
    endPoint.hooks.add(hook)
}
