package io.github.nexalloy.revanced.gmail

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import java.util.zip.ZipFile
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GmailAdsFingerprintTest {
    @Test
    fun `gmail sponsored ad fingerprints and registration resolve`() {
        val apksFile = File("binaries/Gmail_2026.11.09.1019722178.Release.apks")
        val explicitApk = System.getenv("GMAIL_TEST_APK")?.let(::File)
        val tempApk: File? = if (explicitApk == null && apksFile.isFile) {
            File.createTempFile("gmail-base-", ".apk").apply {
                deleteOnExit()
                ZipFile(apksFile).use { zip ->
                    val entry = zip.getEntry("base.apk")
                        ?: error("base.apk not found in ${apksFile.absolutePath}")
                    zip.getInputStream(entry).use { input ->
                        outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
        } else {
            null
        }
        val apk = explicitApk ?: tempApk
        assumeTrue(apk != null && apk.isFile, "Supply Gmail base APK via GMAIL_TEST_APK or app/binaries/")

        System.loadLibrary("dexkit")
        DexKitBridge.create(apk!!.absolutePath).use { bridge ->
            assertEquals(
                "Lbdpz;->g()Lcom/google/common/util/concurrent/ListenableFuture;",
                gmailGetAllAds(bridge).descriptor,
            )
            assertEquals(
                "Lbdql;->b()Lcom/google/common/util/concurrent/ListenableFuture;",
                gmailFetchAdsSection(bridge).descriptor,
            )
            assertEquals(
                "Lcixn;-><init>(Ljava/lang/Object;)V",
                gmailImmediateFutureConstructor(bridge).descriptor,
            )
            assertEquals(
                setOf("Lbdql;->a()Lbdqk;", "Lbghu;->a()Lbght;"),
                gmailAdsStatusMethods(bridge).map { it.descriptor }.toSet(),
            )
        }

        assertTrue(File("src/main/resources/META-INF/xposed/scope.list").readLines().contains("com.google.android.gm"))
        assertContains(File("src/main/AndroidManifest.xml").readText(), "com.google.android.gm")
    }
}
