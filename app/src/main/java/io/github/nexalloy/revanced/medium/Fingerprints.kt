package io.github.nexalloy.revanced.medium

import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect

private const val FULL_POST_QUERY_DATA = "com.medium.android.graphql.FullPostQuery\$Data"
private const val FULL_POST_QUERY_POST = "com.medium.android.graphql.FullPostQuery\$Post"
private const val FULL_POST_DATA = "com.medium.android.graphql.fragment.FullPostData"
private const val FULL_POST_CONTENT = "com.medium.android.graphql.fragment.FullPostData\$Content"
private const val POST_META_DATA = "com.medium.android.graphql.fragment.PostMetaData"
private const val POST_PAGE_BUNDLE_INFO = "com.medium.android.postpage.ui.PostPageFragment\$BundleInfo"
private const val READING_CONTEXT = "com.medium.android.core.models.ReadingContext"
private const val EXTERNAL_WEB_VIEW_ACTIVITY =
    "com.medium.android.donkey.read.web.ExternalWebViewActivity"

/** Post ViewModel handler receiving loaded FullPostQuery$Data when opening a post. */
internal val mediumPostViewModelOnFullPostData = findMethodDirect {
    findMethod {
        matcher {
            returnType("void")
            paramTypes(FULL_POST_QUERY_DATA, "boolean", "java.util.ArrayList")
        }
    }.single()
}

/** Main post navigation entry point that builds PostPageFragment$BundleInfo before opening the native reader. */
internal val mediumNavigateToPostMethod = findMethodDirect {
    findMethod {
        matcher {
            returnType("void")
            addInvoke {
                declaredClass = POST_PAGE_BUNDLE_INFO
                name = "<init>"
            }
        }
    }.single { method ->
        method.paramCount == 8 &&
            method.paramTypeNames[1] == "android.content.Context" &&
            method.paramTypeNames[2] == "java.lang.String" &&
            method.paramTypeNames[6] == READING_CONTEXT
    }
}

/** PostMetaData constructor used to cache postId -> (mediumUrl, isLocked) as posts appear in feeds. */
internal val mediumPostMetaDataConstructor = findMethodDirect {
    val cls = getClassData(POST_META_DATA) ?: error("$POST_META_DATA not found")
    cls.methods.single { it.isConstructor }
}

internal val mediumPostMetaIsLockedField = findFieldDirect {
    val cls = getClassData(POST_META_DATA) ?: error("$POST_META_DATA not found")
    cls.fields.single { it.name == "isLocked" && it.typeName == "java.lang.Boolean" }
}

internal val mediumFullPostQueryPostField = findFieldDirect {
    val cls = getClassData(FULL_POST_QUERY_DATA) ?: error("$FULL_POST_QUERY_DATA not found")
    cls.fields.single { it.typeName == FULL_POST_QUERY_POST }
}

internal val mediumFullPostDataField = findFieldDirect {
    val cls = getClassData(FULL_POST_QUERY_POST) ?: error("$FULL_POST_QUERY_POST not found")
    cls.fields.single { it.typeName == FULL_POST_DATA }
}

internal val mediumFullPostContentField = findFieldDirect {
    val cls = getClassData(FULL_POST_DATA) ?: error("$FULL_POST_DATA not found")
    cls.fields.single { it.typeName == FULL_POST_CONTENT }
}

internal val mediumFullPostIsLockedPreviewOnlyField = findFieldDirect {
    val cls = getClassData(FULL_POST_CONTENT) ?: error("$FULL_POST_CONTENT not found")
    cls.fields.single { it.name == "isLockedPreviewOnly" && it.typeName == "boolean" }
}

internal val mediumFullPostMetaDataField = findFieldDirect {
    val cls = getClassData(FULL_POST_DATA) ?: error("$FULL_POST_DATA not found")
    cls.fields.single { it.typeName == POST_META_DATA }
}

internal val mediumPostMetaUrlField = findFieldDirect {
    val cls = getClassData(POST_META_DATA) ?: error("$POST_META_DATA not found")
    cls.fields.single { it.name == "mediumUrl" && it.typeName == "java.lang.String" }
}

internal val mediumPostMetaIdField = findFieldDirect {
    val cls = getClassData(POST_META_DATA) ?: error("$POST_META_DATA not found")
    cls.fields.single { it.name == "id" && it.typeName == "java.lang.String" }
}

internal val mediumExternalWebViewActivityClass = findClassDirect {
    getClassData(EXTERNAL_WEB_VIEW_ACTIVITY) ?: error("$EXTERNAL_WEB_VIEW_ACTIVITY not found")
}
