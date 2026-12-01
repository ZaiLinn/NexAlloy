package io.github.nexalloy

import android.content.SharedPreferences
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy
import kotlin.test.assertEquals

class HookSettingsWatcherTest {
    private class Preferences {
        val listeners = mutableListOf<SharedPreferences.OnSharedPreferenceChangeListener>()
        val instance = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader, arrayOf(SharedPreferences::class.java),
        ) { _, method, args ->
            when (method.name) {
                "registerOnSharedPreferenceChangeListener" -> {
                    listeners.add(args!![0] as SharedPreferences.OnSharedPreferenceChangeListener)
                    null
                }
                else -> error("Unexpected preference call: ${method.name}")
            }
        } as SharedPreferences

        fun changed(key: String?) = listeners.forEach { it.onSharedPreferenceChanged(instance, key) }
    }

    @Test
    fun `live changes attach and remove hooks without duplicate installations`() {
        val prefs = Preferences()
        var enabled = false
        var installed = 0
        var removed = 0
        val group = SwitchableHookGroup {
            installed++
            add { removed++ }
        }
        HookSettingsWatcher(prefs.instance, setOf("feature")) { group.setEnabled(enabled) }
        assertEquals(0, installed)
        enabled = true
        prefs.changed("unrelated")
        assertEquals(0, installed)
        repeat(2) { prefs.changed("feature") }
        assertEquals(1, installed)
        enabled = false
        prefs.changed("feature") // Removal of the stored true value restores a false default.
        assertEquals(1, removed)
        enabled = true
        prefs.changed("feature")
        assertEquals(2, installed)
    }

    @Test
    fun `clear notifications and every watched key re-evaluate compound controls`() {
        val prefs = Preferences()
        var updates = 0
        HookSettingsWatcher(prefs.instance, setOf("keywords", "communities")) { updates++ }
        assertEquals(1, updates)
        prefs.changed("keywords")
        prefs.changed("communities")
        prefs.changed(null)
        prefs.changed("other")
        assertEquals(4, updates)
    }
}
