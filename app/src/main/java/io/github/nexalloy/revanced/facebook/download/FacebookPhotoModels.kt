package io.github.nexalloy.revanced.facebook.download

import java.net.URI

// Field order follows HushFacebook's PhotoSave (GPL-3.0).
// https://github.com/SysAdminDoc/HushFacebook/blob/31333ea77ba552391aab7da2092031fef4eec937/extensions/facebook/src/main/java/app/morphe/extension/facebook/download/PhotoSave.java
internal class FacebookPhotoModels(private val tree: Class<*>) {
    private val getTree = tree.getMethod("getTree", Int::class.javaPrimitiveType)
    private val getString = tree.getMethod("getString", Int::class.javaPrimitiveType)
    private val getInt = tree.getMethod("getIntValue", Int::class.javaPrimitiveType)
    private val getBoolean = tree.getMethod("getBooleanValue", Int::class.javaPrimitiveType)
    private val isFieldSet = tree.getMethod("isFieldSet", String::class.java)
    private val getTypeName = tree.getMethod("getTypeName")
    private val isValid = tree.getMethod("isValidGraphServicesJNIModel")
    private val imageFields = listOf("imageHigh", "image", "imageMedium", "imageLow").map(String::hashCode)
    private val uriField = "uri".hashCode()
    private val widthField = "width".hashCode()
    private val heightField = "height".hashCode()

    fun bestPhoto(model: Any): URI? {
        if (!isTree(model) || getTypeName.invoke(model) != "Photo") return null
        val available = imageFields.mapNotNull { field ->
            val image = getTree.invoke(model, field)?.takeIf(::isTree) ?: return@mapNotNull null
            val uri = facebookPhotoUri(getString.invoke(image, uriField) as? String) ?: return@mapNotNull null
            FacebookPhotoImage(uri, getInt.invoke(image, widthField) as Int, getInt.invoke(image, heightField) as Int)
        }
        return largestFacebookPhoto(available)
    }

    fun postPhoto(model: Any): URI? {
        if (!isTree(model)) return null
        if (isFieldSet.invoke(model, "can_viewer_download") == true && getBoolean.invoke(model, MEDIA_CAN_SAVE) == false) {
            return null
        }
        return bestPhoto(model)
    }

    fun isTree(model: Any?): Boolean = tree.isInstance(model) && isValid.invoke(model) == true
}
