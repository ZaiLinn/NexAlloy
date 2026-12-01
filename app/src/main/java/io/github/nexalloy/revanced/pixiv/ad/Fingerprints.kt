package io.github.nexalloy.revanced.pixiv.ad

import io.github.nexalloy.morphe.findMethodDirect
import org.luckypray.dexkit.query.enums.StringMatchType
import org.luckypray.dexkit.query.enums.UsingType
import org.luckypray.dexkit.query.matchers.FieldMatcher
import org.luckypray.dexkit.query.matchers.UsingFieldMatcher

/**
 * The ad gate is obfuscated (`jc.a()` on 6.205.0) and returns `!isPremium`.
 * Every ad surface consults it before acting:
 * - feed rectangle/manga/novel/self-serve slot rules (`qd5.d`, `fh4.d`, `g64.d`, `gh4`),
 * - the illust-detail related-works self-serve item (`u54`),
 * - the bottom overlay banner host (`e47`), and
 * - the AppLovin interstitial loader (`mw.a`).
 *
 * Identity that survives obfuscation: a parameterless boolean method whose
 * only work is negating a boolean field of the user-state class. That class is
 * located through the AccountManager user-data keys it persists verbatim
 * ("isPremium", "xRestrict", "requirePolicyAgreement"); the DTO classes only
 * carry these names inside Kotlin metadata blobs, which an exact string match
 * rejects. A second structurally identical `!isPremium` provider exists on
 * 6.205.0 (`jl4.a()`, consulted by premium-only UI instead of ad surfaces), so
 * the gate is disambiguated by its caller: the AppLovin interstitial loader
 * (`mw.a`) also invokes the unobfuscated `com.applovin.sdk.AppLovinSdk`
 * entry point, which the premium-UI provider never references.
 */
internal val pixivAdGate = findMethodDirect {
    val userState = findClass {
        matcher {
            usingStrings(
                listOf("isPremium", "xRestrict", "requirePolicyAgreement"),
                StringMatchType.Equals,
            )
        }
    }.single()
    findMethod {
        matcher {
            returnType("boolean")
            paramTypes()
            addUsingField(
                UsingFieldMatcher()
                    .field(
                        FieldMatcher()
                            .declaredClass(userState.name)
                            .type("boolean"),
                    )
                    .usingType(UsingType.Read),
            )
            addCaller {
                addInvoke {
                    declaredClass("com.applovin.sdk.AppLovinSdk")
                    name("getInstance")
                }
            }
        }
    }.single()
}

/** Unobfuscated main entry; hosts the bottom overlay banner below the bottom bar. */
internal val pixivMainOnCreate = findMethodDirect {
    findMethod {
        matcher {
            declaredClass("jp.pxv.android.MainActivity")
            name("onCreate")
            paramTypes("android.os.Bundle")
            returnType("void")
        }
    }.single()
}
