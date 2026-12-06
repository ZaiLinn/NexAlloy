package app.morphe.extension.music.patches.musiclinks

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.Utils
import io.github.libxposed.service.XposedService
import io.github.nexalloy.R
import io.github.nexalloy.activity.SettingApplication
import io.github.nexalloy.morphe.music.misc.musiclinks.MUSIC_PACKAGE
import io.github.nexalloy.morphe.music.misc.musiclinks.OpenMusicLinks

class OpenMusicLinksActivity : Activity(), SettingApplication.ServiceStateListener {
    private val handler = Handler(Looper.getMainLooper())
    private var waitingForSettings = false
    private var link: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        link = MusicLinks.findLink(intent)
        if (link == null) {
            Toast.makeText(this, R.string.music_links_invalid, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        waitingForSettings = true
        handler.postDelayed({ onServiceStateChanged(SettingApplication.mService) }, 2_000)
        SettingApplication.addServiceStateListener(this, false)
        SettingApplication.mService?.let(::onServiceStateChanged)
    }

    override fun onServiceStateChanged(service: XposedService?) {
        runOnUiThread {
            if (!waitingForSettings || isFinishing || isDestroyed) return@runOnUiThread
            waitingForSettings = false
            SettingApplication.removeServiceStateListener(this)
            handler.removeCallbacksAndMessages(null)
            val source = link ?: return@runOnUiThread
            val enabled = runCatching {
                service?.getRemotePreferences(MUSIC_PACKAGE)?.getBoolean(OpenMusicLinks.name, OpenMusicLinks.use)
            }.getOrNull() == true
            if (enabled) {
                resolve(source)
            } else {
                Toast.makeText(this, R.string.music_links_disabled, Toast.LENGTH_SHORT).show()
                openOriginal(source)
                finish()
            }
        }
    }

    private fun resolve(source: String) {
        Toast.makeText(this, R.string.music_links_searching, Toast.LENGTH_SHORT).show()
        Utils.runOnBackgroundThread {
            val target = runCatching { MusicLinks.findInYouTubeMusic(source) }
                .onFailure { error -> Logger.printExceptionIfDebug({ "Could not resolve external music link" }, error) }
                .getOrNull()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val opened = target?.let {
                    try {
                        startActivity(it.setPackage(MUSIC_PACKAGE))
                        true
                    } catch (_: ActivityNotFoundException) {
                        false
                    }
                } == true
                if (!opened) {
                    Toast.makeText(this, R.string.music_links_not_found, Toast.LENGTH_SHORT).show()
                    openOriginal(source)
                }
                finish()
            }
        }
    }

    private fun openOriginal(source: String) {
        val chooser = Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(source)), null)
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(componentName))
        try {
            startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            // No other app can handle the provider link.
        }
    }

    override fun onDestroy() {
        waitingForSettings = false
        SettingApplication.removeServiceStateListener(this)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
