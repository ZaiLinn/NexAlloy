// Adapted from SysAdminDoc/HushPinterest (GPL-3.0): privacy/HideAdvertisingIdPatch.kt.
// Pinterest keeps its browser ID (_b cookie) in Google's Block Store under the key
// "pid" through one wrapper class with a read, a save and a delete on one coroutine
// continuation type (14.45.0: uf0.d). The finder returns [read, save, delete] in
// that order; all three must live on one class and share one continuation type.
package io.github.nexalloy.revanced.pinterest

import io.github.nexalloy.morphe.findMethodListDirect
import org.luckypray.dexkit.result.MethodData

/** Android's zero advertising ID: the answer after deleting the advertising ID. */
internal const val PINTEREST_ADVID_ZERO = "00000000-0000-0000-0000-000000000000"

/** The Block Store key of Pinterest's browser ID record. */
internal const val PINTEREST_ADVID_BROWSER_ID_KEY = "pid"

/** Whether any instruction names [typeName]: a member's owner, return or parameter type, field, or a class instance. */
private fun advIdMentions(method: MethodData, typeName: String): Boolean {
    val descriptor = "L" + typeName.replace('.', '/') + ";"
    for (instruction in method.instructions ?: return false) {
        val field = instruction.fieldRef
        if (field != null && (field.declaredClassName == typeName || field.typeName == typeName)) return true
        val call = instruction.methodRef ?: continue
        if (call.declaredClassName == typeName || call.returnTypeName == typeName ||
            call.paramTypeNames.contains(typeName)) return true
        if (instruction.classRef?.descriptor == descriptor) return true
    }
    return false
}

/**
 * Pinterest's Block Store wrapper. The read takes a key, the save a key and the
 * bytes to keep under it, the delete a list of keys; each takes the coroutine's
 * continuation last. Verified in 14.45.0: read uf0.d.b(String, bg3.c)Serializable,
 * save uf0.d.c(String, byte[], bg3.c)Object, delete uf0.d.a(List, bg3.c)Object.
 */
internal val pinterestAdvIdBrowserIdStore = findMethodListDirect {
    val read = findMethod { matcher {
        paramCount(2)
        returnType("java.io.Serializable")
    } }.single { advIdMentions(it, "com.google.android.gms.auth.blockstore.RetrieveBytesRequest") }
    // Pinterest builds Google's store data through one no-arg builder; its only
    // caller with the (String, byte[], continuation) shape is the save.
    val save = findMethod { matcher {
        paramCount(0)
        returnType("com.google.android.gms.auth.blockstore.StoreBytesData")
    } }.single().callers.single {
        it.returnTypeName == "java.lang.Object" && it.paramTypeNames.getOrNull(0) == "java.lang.String" &&
            it.paramTypeNames.getOrNull(1) == "byte[]"
    }
    // The delete builds Google's delete request through one no-arg builder; its
    // only caller with the (List, continuation) shape is the delete itself.
    val delete = findMethod { matcher {
        paramCount(0)
        returnType("com.google.android.gms.auth.blockstore.DeleteBytesRequest")
    } }.single().callers.single {
        it.returnTypeName == "java.lang.Object" && it.paramTypeNames.getOrNull(0) == "java.util.List"
    }
    require(read.declaredClassName == save.declaredClassName && save.declaredClassName == delete.declaredClassName) {
        "Block Store wrapper classes differ"
    }
    val continuation = read.paramTypeNames[1]
    require(save.paramTypeNames[2] == continuation && delete.paramTypeNames[1] == continuation) {
        "Block Store continuation types differ"
    }
    listOf(read, save, delete)
}
