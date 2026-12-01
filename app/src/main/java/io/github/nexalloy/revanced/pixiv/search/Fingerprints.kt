package io.github.nexalloy.revanced.pixiv.search

import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.revanced.pixiv.ad.pixivAdGate
import org.luckypray.dexkit.query.enums.StringMatchType
import org.luckypray.dexkit.query.enums.UsingType
import org.luckypray.dexkit.query.matchers.FieldMatcher
import org.luckypray.dexkit.query.matchers.UsingFieldMatcher
import org.luckypray.dexkit.result.FieldUsingType

/**
 * The search sort menu keeps the popular sorts (`popular_desc`, `popular_male_desc`,
 * `popular_female_desc` on 6.205.0) behind premium. When the tapped menu entry
 * resolves to a popular sort, the menu case (`gw8.b(Lf1a;)V`) reads the user-state
 * premium flag directly and silently returns for free accounts; the premium branch
 * shows the popular-mode picker whose choice is applied as the search sort order.
 *
 * Identity that survives obfuscation:
 * - the user-state class, located through the AccountManager keys it persists verbatim,
 * - its premium flag, the single boolean field the ad gate negates,
 * - the sort controller, the class holding the user state that exposes the zero-arg
 *   menu list (`gx8.d()`: newest, current, oldest), and
 * - the gate, the only one-arg void method that both consults the menu list and
 *   reads the premium flag.
 */
internal val pixivSortUserState = findClassDirect {
    findClass {
        matcher {
            usingStrings(
                listOf("isPremium", "xRestrict", "requirePolicyAgreement"),
                StringMatchType.Equals,
            )
        }
    }.single()
}

/** The `!isPremium` flag field the ad gate negates (`gc7.h` on 6.205.0). */
internal val pixivPremiumFlag = findFieldDirect {
    pixivAdGate().usingFields.single {
        it.usingType == FieldUsingType.Read &&
            it.field.declaredClassName == pixivSortUserState().name &&
            it.field.typeName == "boolean"
    }.field
}

/** The ad-gate holder's single user-state field; carries the live singleton. */
internal val pixivUserStateHolder = findFieldDirect {
    pixivAdGate().declaredClass!!.fields.single {
        it.typeName == pixivSortUserState().name
    }
}

/** `gx8.d()` on 6.205.0: the sort menu list (newest, current, oldest). */
internal val pixivSortMenuList = findMethodDirect {
    findMethod {
        matcher {
            returnType("java.util.List")
            paramTypes()
            declaredClass {
                addField(FieldMatcher().type(pixivSortUserState().name))
            }
        }
    }.single()
}

/** `gw8.b(Lf1a;)V` on 6.205.0: the sort menu case gating the popular picker on premium. */
internal val pixivSortMenuGate = findMethodDirect {
    findMethod {
        matcher {
            paramCount(1)
            returnType("void")
            addInvoke {
                declaredClass(pixivSortMenuList().declaredClass!!.name)
                paramTypes()
                returnType("java.util.List")
            }
            addUsingField(
                UsingFieldMatcher()
                    .field(
                        FieldMatcher()
                            .declaredClass(pixivSortUserState().name)
                            .type("boolean"),
                    )
                    .usingType(UsingType.Read),
            )
        }
    }.single()
}
