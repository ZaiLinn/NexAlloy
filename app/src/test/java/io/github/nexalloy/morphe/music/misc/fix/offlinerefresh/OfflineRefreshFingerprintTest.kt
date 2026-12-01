package io.github.nexalloy.morphe.music.misc.fix.offlinerefresh

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import kotlin.test.assertEquals

class OfflineRefreshFingerprintTest {
    @Test
    fun `music 94651 offline worker route resolves exact native fields and factories`() {
        val apk = System.getenv("MUSIC_TEST_APK")?.let(::File)
            ?: File("binaries/com.google.android.apps.youtube.music_9.46.51.apk")
        assumeTrue(apk.isFile, "Supply Music 9.46.51 base APK with MUSIC_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            assertEquals("Laaha;->a(Landroid/os/Bundle;)I", offlineRefreshTask(bridge).descriptor)
            assertEquals("Laaha;", offlineRefreshTaskClass(bridge).descriptor)
            assertEquals("$BACKGROUND_WORKER->b()Lcom/google/common/util/concurrent/ListenableFuture;", with(bridge) { BackgroundWorkerStartFingerprint().descriptor })
            assertEquals("${BACKGROUND_WORKER}->h:Lawxv;", offlineWorkerExecutorProvider(bridge).descriptor)
            assertEquals("${BACKGROUND_WORKER}->e:Lawxv;", offlineWorkerControllerProvider(bridge).descriptor)
            assertEquals("Ldwc;->b:Landroidx/work/WorkerParameters;", offlineWorkerParameters(bridge).descriptor)
            assertEquals("Landroidx/work/WorkerParameters;->c:Ljava/util/Set;", offlineWorkerTags(bridge).descriptor)
            assertEquals("Lawxv;->ix()Ljava/lang/Object;", offlineProviderGet(bridge).descriptor)
            assertEquals("Lsws;->a(Ljava/lang/String;Landroid/os/Bundle;)I", offlineBackgroundTaskControllerRun(bridge).descriptor)
            assertEquals("Lsws;->b:Lawxv;", offlineRegistryProvider(bridge).descriptor)
            assertEquals("Lkmm;->T(Ljava/lang/String;)Lswu;", offlineRegistryLookup(bridge).descriptor)
            assertEquals("Lcom/google/common/util/concurrent/MoreExecutors;->a(Ljava/util/concurrent/ExecutorService;)Lahpc;", offlineNativeListeningDecorator(bridge).descriptor)
            assertEquals("Lmfq;->b()V", offlineBlockableGuard(bridge).descriptor)
            assertEquals("Lmfq;->c()V", offlineMarkThreadBlockable(bridge).descriptor)
        }
    }
}
