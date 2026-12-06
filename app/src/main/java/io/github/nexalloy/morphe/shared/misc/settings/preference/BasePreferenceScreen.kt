@file:Suppress("DEPRECATION")

package io.github.nexalloy.morphe.shared.misc.settings.preference

import android.preference.PreferenceGroup
import app.morphe.extension.shared.settings.preference.SettingsGroupCategory
import app.morphe.extension.shared.settings.preference.about.MorpheAboutPreference
import io.github.nexalloy.morphe.shared.misc.settings.preference.PreferenceScreenPreference.Sorting
import java.io.Closeable

abstract class BasePreferenceScreen(
    // Layout of the screens of the root screen, which show an icon.
    private val rootScreenLayout: String? = null,
    // Class of the titled sections of the root screen.
    private val groupTag: Class<out PreferenceGroup> = SettingsGroupCategory::class.java,
    private val root: MutableSet<Screen> = mutableSetOf(),
) : Closeable {
    private val declaredScreens = mutableListOf<Screen>()
    private val declaredGroups = mutableListOf<Group>()

    override fun close() {
        if (root.isEmpty() && declaredGroups.all { it.preferences.isEmpty() }) return

        val insertedScreens = declaredScreens.filter { it in root }
        declaredGroups.forEach { group ->
            val screens = insertedScreens.filter { it.group == group }
            if (screens.isNotEmpty() || group.preferences.isNotEmpty()) {
                commit(group.transform(screens))
            }
        }
        insertedScreens.filter { it.group == null }.forEach { screen ->
            commit(screen.transform())
        }
    }

    /**
     * Finalize and insert root preference into resource patch
     */
    abstract fun commit(preference: BasePreference)

    /**
     * Adds the About dialog to the end of a group, shown with an icon like the screens of the root screen.
     * The extension removes it if the settings show the About button in the toolbar.
     */
    fun addAboutPreference(group: Group) {
        group.addPreferences(
            NonInteractivePreference(
                key = "morphe_about",
                titleKey = "morphe_about_screen_title",
                summaryKey = null,
                icon = "@drawable/morphe_settings_screen_00_about",
                iconBold = "@drawable/morphe_settings_screen_00_about_bold",
                layout = rootScreenLayout,
                tag = MorpheAboutPreference::class.java,
                selectable = true
            )
        )
    }

    /**
     * A titled section of the main settings screen that groups related screens.
     */
    open inner class Group(
        val key: String,
        val titleKey: String = "${key}_title",
    ) {
        /**
         * Preferences that are not screens, shown after the screens of the group.
         */
        val preferences = mutableListOf<BasePreference>()

        init {
            declaredGroups += this
        }

        fun addPreferences(vararg preferences: BasePreference) {
            this.preferences.addAll(preferences)
        }

        fun transform(screens: List<Screen>) = PreferenceCategory(
            key = key,
            titleKey = titleKey,
            sorting = Sorting.UNSORTED,
            tag = groupTag,
            preferences = (screens.map { it.transform() } + preferences).toCollection(linkedSetOf()),
        )
    }

    open inner class Screen(
        key: String? = null,
        titleKey: String = "${key}_title",
        private val summaryKey: String? = "${key}_summary",
        icon: String? = null,
        iconBold: String? = null,
        layout: String? = rootScreenLayout,
        preferences: MutableSet<BasePreference> = mutableSetOf(),
        val categories: MutableSet<Category> = mutableSetOf(),
        private val sorting: Sorting = Sorting.BY_TITLE,
        val group: Group? = null,
    ) : BasePreferenceCollection(key, titleKey, icon, iconBold, layout, preferences) {

        init {
            declaredScreens += this
        }

        override fun transform(): PreferenceScreenPreference {
            return PreferenceScreenPreference(
                key,
                titleKey,
                summaryKey,
                icon,
                iconBold,
                layout,
                sorting,
                // Screens and preferences are sorted at runtime by extension code,
                // so title sorting uses the localized language in use.
                preferences = preferences + categories.map { it.transform() },
            )
        }

        private fun ensureScreenInserted() {
            // Add to screens if not yet done
            if (!root.contains(this)) {
                root.add(this)
            }
        }

        fun addPreferences(vararg preferences: BasePreference) {
            ensureScreenInserted()
            this.preferences.addAll(preferences)
        }

        open inner class Category(
            key: String? = null,
            titleKey: String = "${key}_title",
            icon: String? = null,
            iconBold: String? = null,
            layout: String? = null,
            preferences: MutableSet<BasePreference> = mutableSetOf(),
        ) : BasePreferenceCollection(key, titleKey, icon, iconBold, layout, preferences) {
            override fun transform(): PreferenceCategory {
                return PreferenceCategory(
                    key,
                    titleKey,
                    icon,
                    iconBold,
                    layout,
                    sorting,
                    preferences = preferences,
                )
            }

            fun addPreferences(vararg preferences: BasePreference) {
                ensureScreenInserted()

                // Add to the categories if not done yet.
                if (!categories.contains(this)) {
                    categories.add(this)
                }

                this.preferences.addAll(preferences)
            }
        }
    }

    abstract class BasePreferenceCollection(
        val key: String? = null,
        val titleKey: String = "${key}_title",
        val icon: String? = null,
        val iconBold: String? = null,
        val layout: String? = null,
        val preferences: MutableSet<BasePreference> = mutableSetOf(),
    ) {
        abstract fun transform(): BasePreference
    }
}
