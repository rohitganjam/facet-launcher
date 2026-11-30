package com.facetlauncher.app.data

import android.content.Context
import android.content.res.Configuration
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.facetlauncher.app.data.model.isLauncherDark
import com.facetlauncher.app.data.model.upgradeInvertedIconMode
import com.facetlauncher.app.data.model.upgradeInvertedTextColor

/** Whether the phone itself is in dark theme right now. */
fun Context.isSystemDark(): Boolean = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/**
 * Rewrites the settings that held a "Theme inverted" choice before anything reads them. The clock keys are the launcher-wide ones
 * of old installs, which the database migration to per-clock settings still reads.
 */
class ThemeInvertedMigration(private val systemDark: () -> Boolean) : DataMigration<Preferences> {
    private val textKeys = listOf("app_label_color_option", "clock_color_option", "clock_accent_color_option").map(::stringPreferencesKey)
    private val iconKey = stringPreferencesKey("icon_render_mode")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = upgraded(currentData) != currentData

    override suspend fun migrate(currentData: Preferences): Preferences = upgraded(currentData)

    override suspend fun cleanUp() = Unit

    private fun upgraded(data: Preferences): Preferences {
        val isDark = isLauncherDark(data[stringPreferencesKey("theme_mode")], systemDark())
        val result = data.toMutablePreferences()
        textKeys.forEach { key -> data[key]?.let { result[key] = upgradeInvertedTextColor(it, isDark) } }
        data[iconKey]?.let { result[iconKey] = upgradeInvertedIconMode(it, isDark) }
        return result.toPreferences()
    }
}
