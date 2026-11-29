@file:Suppress("DEPRECATION")

package io.github.nexalloy.activity

import android.R as AndroidR
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.preference.CheckBoxPreference
import android.preference.Preference
import android.preference.PreferenceFragment
import android.provider.Settings
import android.view.MenuItem
import android.view.View
import android.widget.Button
import io.github.libxposed.service.XposedService
import io.github.nexalloy.morphe.reddit.REDDIT_PACKAGE
import io.github.nexalloy.morphe.reddit.REDDIT_PORT_VERSION
import io.github.nexalloy.morphe.reddit.redditPatchesForVersion
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations

class AppPatchSettingsActivity : Activity() {

    companion object {
        const val ARGUMENT_APP_NAME = "app_name_key"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_patch_settings)

        actionBar?.setDisplayHomeAsUpEnabled(true)

        val appName = intent.getStringExtra(ARGUMENT_APP_NAME)
        actionBar?.title = appName

        if (savedInstanceState != null) return
        val fragment = AppPatchSettingsFragment().apply {
            arguments = Bundle().apply {
                putString(ARGUMENT_APP_NAME, appName)
            }
        }
        fragmentManager.beginTransaction()
            .replace(R.id.app_patch_settings_container, fragment)
            .commit()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == AndroidR.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    @Suppress("OVERRIDE_DEPRECATION")
    class AppPatchSettingsFragment : PreferenceFragment(), SettingApplication.ServiceStateListener {

        private var mService: XposedService? = null
        private var boundService: XposedService? = null

        override fun onStart() {
            super.onStart()
            SettingApplication.addServiceStateListener(this, true)
        }

        override fun onStop() {
            SettingApplication.removeServiceStateListener(this)
            super.onStop()
        }

        override fun onDestroyView() {
            boundService = null
            super.onDestroyView()
        }

        override fun onServiceStateChanged(service: XposedService?) {
            mService = service
            val hostActivity = activity ?: return
            if (service == null) {
                boundService = null
                hostActivity.runOnUiThread {
                    if (!hostActivity.isFinishing && !hostActivity.isDestroyed) {
                        hostActivity.actionBar?.title = "Binder is null"
                    }
                }
                return
            }

            hostActivity.runOnUiThread {
                if (!isAdded || hostActivity.isFinishing || hostActivity.isDestroyed) {
                    return@runOnUiThread
                }
                val ctx = context ?: return@runOnUiThread
                val appName = arguments?.getString(ARGUMENT_APP_NAME)
                val appPatchInfo = appPatchConfigurations.find { it.appName == appName }
                if (appPatchInfo == null) {
                    hostActivity.finish()
                    return@runOnUiThread
                }
                val remotePrefs = service.getRemotePreferences(appPatchInfo.packageName)

                // Preserve scroll position when returning from System App Info if the service is unchanged.
                val existingScreen = preferenceScreen
                if (existingScreen != null && boundService === service) {
                    for (i in 0 until existingScreen.preferenceCount) {
                        val pref = existingScreen.getPreference(i)
                        if (pref is CheckBoxPreference && !pref.key.isNullOrEmpty()) {
                            pref.isChecked = remotePrefs.getBoolean(pref.key, pref.isChecked)
                        }
                    }
                    return@runOnUiThread
                }
                boundService = service

                val targetPackage = appPatchInfo.packageName
                val installedPackage = runCatching {
                    ctx.packageManager.getPackageInfo(targetPackage, 0)
                }.getOrNull()
                val forceAllReddit = targetPackage == REDDIT_PACKAGE &&
                    remotePrefs.getBoolean("force_all_reddit_patches", false)
                val availablePatches = if (targetPackage == REDDIT_PACKAGE && installedPackage != null) {
                    redditPatchesForVersion(installedPackage.versionName, forceAllPatches = forceAllReddit)
                } else {
                    appPatchInfo.patches
                }
                val defaultPatchStates = availablePatches.associate { it.name to it.use }

                val screen = preferenceManager.createPreferenceScreen(ctx)

                object : Preference(ctx) {
                    @Deprecated("Deprecated in Java")
                    override fun onBindView(view: View) {
                        super.onBindView(view)
                        view.findViewById<Button>(R.id.button_default).setOnClickListener {
                            restoreDefaultPreferences(remotePrefs, defaultPatchStates)
                        }
                        view.findViewById<Button>(R.id.button_none).setOnClickListener {
                            setAllPreferences(remotePrefs, false)
                        }

                        view.findViewById<Button>(R.id.button_app_info).apply {
                            if (installedPackage == null) visibility = View.GONE
                            setOnClickListener {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(Uri.parse("package:${appPatchInfo.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                startActivity(intent)
                            }
                        }
                    }
                }.apply {
                    layoutResource = R.layout.preference_header_buttons
                    screen.addPreference(this)
                }

                val installedVersion = installedPackage?.versionName
                if (targetPackage == REDDIT_PACKAGE && installedVersion != null && installedVersion != REDDIT_PORT_VERSION) {
                    Preference(ctx).apply {
                        summary = "Installed version: $installedVersion (verified baseline: $REDDIT_PORT_VERSION). Incompatible hooks fail closed automatically."
                        isEnabled = false
                        screen.addPreference(this)
                    }
                }

                for (patchInfo in availablePatches.sortedBy { it.name }) {
                    if (!patchInfo.isToggleable) continue
                    CheckBoxPreference(ctx).apply {
                        key = patchInfo.name // Pref Key
                        title = patchInfo.name
                        summary = patchInfo.description
                        isChecked = remotePrefs.getBoolean(patchInfo.name, patchInfo.use)

                        setOnPreferenceChangeListener { _, newValue ->
                            val enabled = newValue as Boolean
                            remotePrefs.edit().putBoolean(key, enabled).apply()

                            val vibrator = ctx.getSystemService(Vibrator::class.java)
                            if (vibrator?.hasVibrator() == true) {
                                vibrator.vibrate(
                                    VibrationEffect.createOneShot(50L, VibrationEffect.DEFAULT_AMPLITUDE)
                                )
                            }
                            true
                        }
                        screen.addPreference(this)
                    }
                }

                preferenceScreen = screen
            }
        }

        fun setAllPreferences(prefs: SharedPreferences, enable: Boolean) {
            if (!isAdded) return
            val editor = prefs.edit()
            for (i in 0 until preferenceScreen.preferenceCount) {
                val preference = preferenceScreen.getPreference(i)
                if (preference is CheckBoxPreference) {
                    preference.isChecked = enable
                    editor.putBoolean(preference.key, enable)
                }
            }
            editor.apply()
        }

        fun restoreDefaultPreferences(prefs: SharedPreferences,defaultPatchStates: Map<String, Boolean>) {
            if (!isAdded) return
            val editor = prefs.edit()
            for (i in 0 until preferenceScreen.preferenceCount) {
                val preference = preferenceScreen.getPreference(i)
                if (preference is CheckBoxPreference) {
                    preference.isChecked =
                        defaultPatchStates[preference.key] ?: preference.isChecked
                    editor.putBoolean(preference.key, preference.isChecked)
                }
            }
            editor.apply()
        }
    }
}
