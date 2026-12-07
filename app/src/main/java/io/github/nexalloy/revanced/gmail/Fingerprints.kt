package io.github.nexalloy.revanced.gmail

import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.ResourceType
import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.getResourceId
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

private const val LISTENABLE_FUTURE = "com.google.common.util.concurrent.ListenableFuture"
private const val GMAIL_ANDROID_ACCOUNT = "com.google.android.apps.gmail.libraries.accounts.android.GmailAndroidAccount"
private const val LEGACY_ACCOUNT = "com.google.android.apps.gmail.libraries.accounts.legacy.Account"
private const val MAIL_SETTINGS = "com.android.mail.providers.Settings"
private const val MAIL_CONVERSATION = "com.android.mail.providers.Conversation"
private const val MAIL_FOLDER = "com.android.mail.providers.Folder"
private const val NOTIFICATION_ACTION = "com.android.mail.utils.NonGoogleAccountNotificationActionUtils\$NotificationAction"
private const val DISMISSIBLE_STORAGE_BANNER =
    "com.google.android.apps.gmail.libraries.storagealerts.impl.StorageAlertsDismissibleBannerImpl"

internal const val GEN_AI_ELIGIBILITY_FIELDS =
    "userTypeForFeedback;aiInboxLifecycleState;aiSearchOverviewLifecycleState;adHocSchedulingV2Eligibility;" +
        "addToCalendarEligibility;aiInboxEligibility;aiSearchOverviewEligibility;contextualSmartReplyEligibility;" +
        "helpMeWriteEligibility;proofreadEligibility;schedulingIntentDetectionEligibility;sidekickEligibility;" +
        "summarizationEligibility;voiceHmwEligibility;voiceLiveEligibility"

internal val GEN_AI_ELIGIBILITY_FIELD_NAMES = GEN_AI_ELIGIBILITY_FIELDS.split(';')

internal val GEN_AI_BLOCKED_FEATURE_INDICES = listOf(
    "aiInboxEligibility",
    "aiSearchOverviewEligibility",
    "contextualSmartReplyEligibility",
    "helpMeWriteEligibility",
    "proofreadEligibility",
    "sidekickEligibility",
    "summarizationEligibility",
    "voiceHmwEligibility",
    "voiceLiveEligibility",
).map { name ->
    GEN_AI_ELIGIBILITY_FIELD_NAMES.indexOf(name).also {
        require(it >= 0) { "Unknown GenAI eligibility field: $name" }
    }
}

private fun DexKitBridge.classLogging(loggerName: String): ClassData =
    findMethod {
        matcher {
            name("<clinit>")
            usingStrings(loggerName)
        }
    }.map { it.declaredClass!! }.distinctBy { it.descriptor }.single()

private fun MethodData.invokesMethod(className: String, methodName: String): Boolean =
    invokes.any { it.className == className && it.name == methodName }

// --- Existing Ads & Telemetry Batching Fingerprints ---

internal val gmailGetAllAds = findMethodDirect {
    findMethod {
        matcher {
            returnType(LISTENABLE_FUTURE)
            paramCount(0)
            usingStrings("AdsManagerImpl.getAllAds")
        }
    }.single()
}

internal val gmailFetchAdsSection = findMethodDirect {
    findMethod {
        matcher {
            returnType(LISTENABLE_FUTURE)
            paramCount(0)
            usingStrings("fetchAdsSection")
        }
    }.single()
}

internal val gmailImmediateFutureConstructor = findMethodDirect {
    gmailFetchAdsSection().invokes.filter {
        it.name == "<init>" && it.paramTypeNames == listOf("java.lang.Object")
    }.distinctBy { it.descriptor }.single()
}

internal val gmailAdsStatusMethods = findMethodListDirect {
    findMethod {
        matcher {
            paramCount(0)
            usingStrings(
                "btd/ads_enabled_by_user.count",
                "btd/ads_disabled_by_user.count",
                "btd/ads_enabled_unconditionally.count",
            )
        }
    }
}

/** Private fetch shared by AdItemsCoordinatorImpl's tab and promo-chip ad lookups. */
internal val gmailAdItemsCoordinatorFetch = findMethodDirect {
    val viewTypeLookup = findMethod {
        matcher { usingStrings("AdItemsCoordinatorImpl.getAdEntriesForViewType") }
    }.single()
    val promoChipLookup = findMethod {
        matcher { usingStrings("AdItemsCoordinatorImpl.getAdEntriesForPromoFilterChip") }
    }.single()
    require(viewTypeLookup.className == promoChipLookup.className) {
        "AdItemsCoordinatorImpl lookups moved to different classes"
    }
    val coordinator = viewTypeLookup.className
    val candidates = listOf(viewTypeLookup, promoChipLookup).map { lookup ->
        lookup.instructions.mapNotNull { insn ->
            insn.methodRef?.takeIf {
                (insn.opcode == Opcode.INVOKE_DIRECT.opCode || insn.opcode == Opcode.INVOKE_DIRECT_RANGE.opCode) &&
                    it.className == coordinator &&
                    it.paramTypeNames == listOf("java.lang.String") &&
                    it.returnTypeName == LISTENABLE_FUTURE
            }
        }.distinctBy { it.descriptor }.single()
    }.distinctBy { it.descriptor }
    val fetchRef = candidates.single()
    val fetchMethod = getClassData(coordinator)!!.methods.single {
        it.descriptor == fetchRef.descriptor
    }
    require(Modifier.isPrivate(fetchMethod.modifiers)) {
        "AdItemsCoordinatorImpl fetch is no longer private: ${fetchMethod.descriptor}"
    }
    fetchMethod
}

/** Clearcut batch enable flag; Gmail 66177385: Lcswa;->f(Context)Z. */
internal val gmailTelemetryBatchingEnabled = findMethodDirect {
    findMethod {
        matcher {
            returnType("boolean")
            paramTypes("android.content.Context")
            usingStrings("45871118")
        }
    }.single()
}

// --- Block Remote Images Fingerprints ---

internal val gmailSettingsShowImagesField = findFieldDirect {
    val settings = getClassData(MAIL_SETTINGS) ?: error("$MAIL_SETTINGS not found")
    val cursorCtor = settings.methods.single {
        it.isConstructor && it.paramTypeNames == listOf("android.database.Cursor")
    }
    val insns = cursorCtor.instructions.toList()
    val at = insns.indexOfFirst { it.string == "show_images" }
    require(at >= 0) { "Settings(Cursor) no longer reads \"show_images\"" }
    val fieldRef = insns.drop(at).firstNotNullOfOrNull { insn ->
        insn.fieldRef?.takeIf {
            insn.opcode == Opcode.IPUT.opCode &&
                it.className == MAIL_SETTINGS &&
                it.typeName == "int"
        }
    } ?: error("Settings(Cursor) no longer writes \"show_images\" to an int field")
    settings.fields.single { it.descriptor == fieldRef.descriptor }
}

internal val gmailSettingsShowImagesConstructors = findMethodListDirect {
    val settings = getClassData(MAIL_SETTINGS) ?: error("$MAIL_SETTINGS not found")
    val fieldDesc = gmailSettingsShowImagesField().descriptor
    settings.methods.filter { m ->
        m.isConstructor && m.instructions.any { insn ->
            insn.opcode == Opcode.IPUT.opCode && insn.fieldRef?.descriptor == fieldDesc
        }
    }
}

// --- Hide AI Fingerprints ---

internal val gmailGenAiEligibilityInfoConstructor = findMethodDirect {
    val infoClass = findMethod {
        matcher { usingStrings(GEN_AI_ELIGIBILITY_FIELDS) }
    }.single().declaredClass!!
    infoClass.methods.single {
        it.isConstructor && it.paramCount == GEN_AI_ELIGIBILITY_FIELD_NAMES.size
    }
}

internal val gmailGenAiIneligibleField = findFieldDirect {
    val ctor = gmailGenAiEligibilityInfoConstructor()
    val eligibilityType = ctor.paramTypeNames[GEN_AI_ELIGIBILITY_FIELD_NAMES.indexOf("helpMeWriteEligibility")]
    for (idx in GEN_AI_BLOCKED_FEATURE_INDICES) {
        require(ctor.paramTypeNames[idx] == eligibilityType) {
            "GenAI eligibility param $idx changed type to ${ctor.paramTypeNames[idx]}"
        }
    }
    val eligibilityClass = getClassData(eligibilityType) ?: error("$eligibilityType not found")
    eligibilityClass.fields.single {
        Modifier.isStatic(it.modifiers) && it.typeName == eligibilityType
    }
}

internal val gmailSidekickEligibilityFuture = findMethodDirect {
    val checker = classLogging("com/google/android/apps/gmail/features/sidekick/impl/SidekickEligibilityCheckerImpl")
    checker.methods.single {
        Modifier.isPrivate(it.modifiers) &&
            it.returnTypeName == LISTENABLE_FUTURE &&
            it.paramTypeNames == listOf(GMAIL_ANDROID_ACCOUNT)
    }
}

internal val gmailSidekickIsGoogleAccount = findMethodDirect {
    val future = gmailSidekickEligibilityFuture()
    val insns = future.instructions.toList()
    val callIdx = insns.indexOfFirst { insn ->
        (insn.opcode == Opcode.INVOKE_STATIC.opCode || insn.opcode == Opcode.INVOKE_STATIC_RANGE.opCode) &&
            insn.methodRef?.let {
                it.paramTypeNames == listOf(GMAIL_ANDROID_ACCOUNT, "boolean") && it.returnTypeName == "boolean"
            } == true
    }
    require(
        callIdx >= 0 &&
            insns.getOrNull(callIdx + 1)?.opcode == Opcode.MOVE_RESULT.opCode &&
            insns.getOrNull(callIdx + 2)?.opcode == Opcode.IF_NEZ.opCode
    ) {
        "SidekickEligibilityCheckerImpl future no longer starts with Google account check"
    }
    val ref = insns[callIdx].methodRef!!
    getClassData(ref.className)!!.methods.single { it.descriptor == ref.descriptor }
}

internal val gmailSearchBarGeminiTest = findMethodDirect {
    val entryPoints = findMethod {
        matcher { usingStrings("Action view for open_search_sidekick_entry_point should not be null") }
    }
    require(entryPoints.isNotEmpty()) { "Search bar Gemini entry points not found" }
    val stateClassName = entryPoints.flatMap { method ->
        method.instructions.mapNotNull { insn ->
            insn.fieldRef?.takeIf { insn.opcode == Opcode.IGET_BOOLEAN.opCode }?.className
        }
    }.toSet().single { className ->
        getClassData(className)?.methods?.any {
            it.isConstructor && it.paramTypeNames == listOf("boolean", "boolean", "boolean", "boolean")
        } == true
    }
    val callers = findMethod {
        matcher {
            addInvoke {
                declaredClass = stateClassName
                name = "<init>"
            }
        }
    }
    val testRef = callers.flatMap { method ->
        method.instructions.mapNotNull { insn ->
            insn.methodRef?.takeIf {
                (insn.opcode == Opcode.INVOKE_VIRTUAL.opCode || insn.opcode == Opcode.INVOKE_VIRTUAL_RANGE.opCode) &&
                    it.returnTypeName == "boolean" &&
                    it.paramCount == 2 &&
                    it.paramTypeNames[1] == "boolean"
            }
        }
    }.distinctBy { it.descriptor }.single()
    getClassData(testRef.className)!!.methods.single { it.descriptor == testRef.descriptor }
}

internal val gmailConversationToolbarGeminiTest = findMethodDirect {
    val fragment = classLogging("com/android/mail/ui/AbstractConversationViewFragment")
    fragment.methods.single {
        !Modifier.isStatic(it.modifiers) &&
            it.returnTypeName == "boolean" &&
            it.paramTypeNames == listOf("boolean")
    }
}

internal val gmailActionBarGeminiSwitch = findMethodDirect {
    val controller = classLogging("com/android/mail/ui/ActionBarController")
    controller.methods.single {
        it.returnTypeName == "void" &&
            it.paramTypeNames == listOf("boolean") &&
            it.invokesMethod("android.view.MenuItem", "setVisible") &&
            it.invokesMethod("android.view.MenuItem", "setEnabled")
    }
}

internal val gmailMeetAskGeminiBind = findMethodDirect {
    val meetButton = findMethod {
        matcher { usingStrings("sidekick_entry_button_clicked") }
    }.single().declaredClass!!
    meetButton.methods.single {
        it.returnTypeName == "void" && it.paramTypeNames == listOf("boolean", "boolean")
    }
}

// --- Hide Upsells Fingerprints ---

internal val gmailDismissibleStorageBannerBind = findMethodDirect {
    val bannerClass = getClassData(DISMISSIBLE_STORAGE_BANNER)
        ?: error("$DISMISSIBLE_STORAGE_BANNER not found")
    bannerClass.methods.single {
        it.returnTypeName == "void" &&
            it.paramCount == 2 &&
            !Modifier.isStatic(it.modifiers) &&
            !it.isConstructor
    }
}

internal val gmailDismissibleStorageBannerField = findFieldDirect {
    val bind = gmailDismissibleStorageBannerBind()
    val stateClassName = bind.paramTypeNames[0]
    val fieldRef = bind.instructions.firstNotNullOfOrNull { insn ->
        insn.fieldRef?.takeIf {
            insn.opcode == Opcode.IGET_OBJECT.opCode && it.className == stateClassName
        }
    } ?: error("Storage banner bind no longer reads banner field from $stateClassName")
    getClassData(stateClassName)!!.fields.single { it.descriptor == fieldRef.descriptor }
}

internal val gmailAccountMenuStorageCardBuilder = findMethodDirect {
    val cardTitleId = getResourceId(ResourceType.STRING, "og_bento_storage_card_title")
    findMethod {
        matcher {
            paramCount(0)
            usingNumbers(cardTitleId)
        }
    }.single { it.descriptor.substringAfter(')').startsWith("L") }
}

internal val gmailGemnovaUpsellMethods = findMethodListDirect {
    val upsell = classLogging("com/google/android/apps/gmail/featurelibraries/gemnovaupsell/impl/GemnovaUpsellImpl")
    val banner = upsell.methods.single {
        it.returnTypeName == "void" &&
            it.paramTypeNames == listOf("android.view.ViewStub", GMAIL_ANDROID_ACCOUNT)
    }
    val card = upsell.methods.single {
        it.returnTypeName == "void" &&
            it.paramCount == 5 &&
            it.paramTypeNames[0] == GMAIL_ANDROID_ACCOUNT
    }
    listOf(banner, card)
}

internal val gmailWorkspaceOffersBuilder = findMethodDirect {
    findMethod {
        matcher {
            usingStrings("Failed to get recommendation manager")
            paramCount(2)
        }
    }.single { it.paramTypeNames[0] == "android.accounts.Account" }
}

internal val gmailWorkspaceOffersEmptyListConstructor = findMethodDirect {
    val builder = gmailWorkspaceOffersBuilder()
    val insns = builder.instructions.toList()
    val failureIdx = insns.indexOfFirst { it.string == "Failed to get recommendation manager" }
    require(failureIdx >= 0) { "Workspace offers failure string missing" }
    val ctorRef = insns.drop(failureIdx).firstNotNullOfOrNull { insn ->
        insn.methodRef?.takeIf {
            (insn.opcode == Opcode.INVOKE_DIRECT.opCode || insn.opcode == Opcode.INVOKE_DIRECT_RANGE.opCode) &&
                it.name == "<init>" &&
                it.paramTypeNames == listOf("java.util.List")
        }
    } ?: error("Workspace offers no longer construct an empty list fallback")
    getClassData(ctorRef.className)!!.methods.single { it.descriptor == ctorRef.descriptor }
}

// --- Mark As Read In Notifications Fingerprints ---

internal val gmailConversationUriField = findFieldDirect {
    val undo = findMethod {
        matcher {
            returnType("android.app.PendingIntent")
            usingStrings("com.android.mail.action.notification.UNDO_TIMEOUT")
        }
    }.single()
    val uriFieldRef = undo.instructions.mapNotNull { insn ->
        insn.fieldRef?.takeIf {
            insn.opcode == Opcode.IGET_OBJECT.opCode &&
                it.className == MAIL_CONVERSATION &&
                it.typeName == "android.net.Uri"
        }
    }.distinctBy { it.descriptor }.single()
    getClassData(MAIL_CONVERSATION)!!.fields.single { it.descriptor == uriFieldRef.descriptor }
}

internal val gmailNotificationActionConstructor = findMethodDirect {
    val actionClass = getClassData(NOTIFICATION_ACTION) ?: error("$NOTIFICATION_ACTION not found")
    actionClass.methods.single { m ->
        m.isConstructor && m.paramTypeNames.let { p ->
            p.size == 8 &&
                p[1] == LEGACY_ACCOUNT &&
                p[2] == MAIL_CONVERSATION &&
                p[4] == MAIL_FOLDER &&
                p.subList(5, 8) == listOf("long", "int", "int")
        }
    }
}

internal val gmailNonGoogleNotificationPost = findMethodDirect {
    val handler = classLogging("com/android/mail/utils/NonGoogleAccountNotificationsHandler")
    handler.methods.single {
        it.returnTypeName == "void" &&
            it.paramTypeNames == listOf("android.content.Context", "int", "android.app.Notification")
    }
}

// --- Remove Telemetry Fingerprints ---

internal val gmailLinkClickLogging = findMethodDirect {
    findMethod {
        matcher {
            returnType("void")
            paramTypes("java.lang.String")
            usingStrings("Failed to log interaction of type MESSAGE_LINK_CLICK")
        }
    }.single()
}

internal val gmailSurveyHostGetter = findMethodDirect {
    findMethod {
        matcher {
            returnType("java.lang.String")
            paramCount(0)
            usingStrings("scone-pa.googleapis.com")
        }
    }.single()
}

internal val gmailPromoConfigMethod = findMethodDirect {
    findMethod {
        matcher { usingStrings("https://appsgrowthpromo-pa.googleapis.com") }
    }.single()
}

internal val gmailPromoConfigHostField = findFieldDirect {
    val configMethod = gmailPromoConfigMethod()
    val insns = configMethod.instructions.toList()
    val at = insns.indexOfFirst { it.string == "https://appsgrowthpromo-pa.googleapis.com" }
    require(at >= 0) { "Promo config method no longer loads promo host" }
    val fieldRef = insns.drop(at).firstNotNullOfOrNull { insn ->
        insn.fieldRef?.takeIf {
            insn.opcode == Opcode.IPUT_OBJECT.opCode && it.typeName == "java.lang.String"
        }
    } ?: error("Promo config method no longer stores promo host in a String field")
    getClassData(fieldRef.className)!!.fields.single { it.descriptor == fieldRef.descriptor }
}

internal val gmailChatPromoEnvClass = findClassDirect {
    classLogging("appsgrowthpromo-pa.googleapis.com")
}

internal val gmailGrowthKitStart = findMethodDirect {
    val failed = findMethod {
        matcher { usingStrings("GrowthKit failed to start.") }
    }.single()
    val insns = failed.instructions.toList()
    val at = insns.indexOfFirst { it.string == "GrowthKit failed to start." }
    require(at >= 0) { "GrowthKit failure string missing" }
    val starterClassName = insns.subList(0, at).lastOrNull {
        it.opcode == Opcode.SGET_OBJECT.opCode
    }?.fieldRef?.className ?: error("GrowthKit start-up logger field not found before failure string")
    val starter = getClassData(starterClassName) ?: error("$starterClassName not found")
    starter.methods.single {
        !Modifier.isStatic(it.modifiers) &&
            it.returnTypeName == LISTENABLE_FUTURE &&
            it.paramCount == 0
    }
}

// --- Strip Link Trackers Fingerprint ---

internal val gmailConversationWebViewShouldOverrideUrl = findMethodDirect {
    val client = classLogging("com/android/mail/browse/cv/AbstractConversationWebViewClient")
    client.methods.single {
        it.name == "shouldOverrideUrlLoading" &&
            it.paramTypeNames == listOf("android.webkit.WebView", "java.lang.String")
    }
}

// --- Turn Off Smart Compose Fingerprints ---

internal val gmailSmartComposeEnabled = findMethodDirect {
    findMethod {
        matcher {
            returnType("boolean")
            paramCount(0)
            usingStrings("sc_enabled")
            addInvoke {
                declaredClass = "android.content.SharedPreferences"
                name = "getBoolean"
            }
        }
    }.single()
}

internal val gmailSmartReplyEnabled = findMethodDirect {
    findMethod {
        matcher {
            returnType("boolean")
            paramCount(0)
            usingStrings("sr-enabled")
            addInvoke {
                declaredClass = "android.content.SharedPreferences"
                name = "getBoolean"
            }
        }
    }.single()
}
