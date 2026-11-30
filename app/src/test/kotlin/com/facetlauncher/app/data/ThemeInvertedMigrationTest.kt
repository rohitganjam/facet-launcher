package com.facetlauncher.app.data

import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeInvertedMigrationTest {

    private val themeMode = stringPreferencesKey("theme_mode")
    private val labelColor = stringPreferencesKey("app_label_color_option")
    private val iconMode = stringPreferencesKey("icon_render_mode")

    @Test
    fun `saved inverted settings follow the phone's theme when the launcher does`() = runTest {
        // Given inverted labels and icons, on the system theme with the phone dark
        val stored = preferencesOf(labelColor to "THEME_INVERTED", iconMode to "GLYPH_TILE_INVERTED")
        val migration = ThemeInvertedMigration { true }

        // When migrating
        assertTrue(migration.shouldMigrate(stored))
        val migrated = migration.migrate(stored)

        // Then both hold the dark choice they were showing, and there is nothing left to do
        assertEquals("DARK", migrated[labelColor])
        assertEquals("GLYPH_TILE_DARK", migrated[iconMode])
        assertFalse(migration.shouldMigrate(migrated))
    }

    @Test
    fun `an explicit launcher theme decides the replacement`() = runTest {
        val stored = preferencesOf(themeMode to "LIGHT", labelColor to "THEME_INVERTED")

        val migrated = ThemeInvertedMigration { true }.migrate(stored)

        assertEquals("LIGHT", migrated[labelColor])
    }

    @Test
    fun `other settings are left alone`() = runTest {
        val stored = preferencesOf(labelColor to "THEME", iconMode to "GLYPH_INK")

        assertFalse(ThemeInvertedMigration { false }.shouldMigrate(stored))
    }
}
