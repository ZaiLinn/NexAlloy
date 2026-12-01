package io.github.nexalloy.revanced.gmail

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import java.util.zip.ZipFile
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GmailTelemetryTransportTest {
    @Test
    fun `individual telemetry transport patch is registered alongside sponsored ad filtering`() {
        assertTrue(GmailPatches.contains(GmailFixTelemetryBatching))
        assertTrue(GmailPatches.contains(GmailHideAds))
    }

    @Test
    fun `batch enable flag resolves on Gmail APK and belongs to the Clearcut sender`() {
        val explicit = System.getenv("GMAIL_TEST_APK")?.let(::File)
        val bundle = File("binaries/Gmail_2026.11.09.1019722178.Release.apks")
        val temporary = if (explicit == null && bundle.isFile) {
            File.createTempFile("gmail-telemetry-", ".apk").apply {
                deleteOnExit()
                ZipFile(bundle).use { zip ->
                    zip.getInputStream(checkNotNull(zip.getEntry("base.apk"))).use { input ->
                        outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
        } else null
        val apk = explicit ?: temporary
        assumeTrue(apk?.isFile == true, "Supply Gmail base APK through GMAIL_TEST_APK or app/binaries/")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk!!.absolutePath).use { bridge ->
            val enabled = gmailTelemetryBatchingEnabled(bridge)
            assertEquals("Lcswa;->f(Landroid/content/Context;)Z", enabled.descriptor)
            val senders = bridge.findMethod {
                matcher {
                    returnType("void")
                    paramCount(1)
                    usingStrings("ClearcutLoggerApiImpl", "Log event caused a TransactionTooLargeException")
                }
            }
            val sender = senders.single()
            assertEquals("Laden;->b(Ladhc;)V", sender.descriptor)
            assertTrue(sender.invokes.any { it.descriptor == "Lcsvz;->f(Landroid/content/Context;)Z" })
            // A false batch flag must leave the native request-1 route present,
            // rather than replacing delivery with a completed/suppressed future.
            assertTrue(sender.invokes.any { it.descriptor.endsWith(";->u(ILandroid/os/Parcel;)V") })
        }
    }
}
