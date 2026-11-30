package com.facetlauncher.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeInvertedUpgradeTest {

    @Test
    fun `inverted text becomes the tone it was showing`() {
        // Inverted was dark text in dark theme and light text in light theme
        assertEquals("DARK", upgradeInvertedTextColor("THEME_INVERTED", isDark = true))
        assertEquals("LIGHT", upgradeInvertedTextColor("THEME_INVERTED", isDark = false))
        assertEquals("ACCENT_PRIMARY", upgradeInvertedTextColor("ACCENT_PRIMARY", isDark = true))
    }

    @Test
    fun `every inverted icon mode maps onto a real mode with the same style and background`() {
        // Given the old names, one for each fixed light mode
        IconRenderMode.entries.filter { it.colour == IconColour.LIGHT }.forEach { light ->
            val old = light.name.removeSuffix("LIGHT") + "INVERTED"

            // When upgraded in each theme
            val inLight = IconRenderMode.valueOf(upgradeInvertedIconMode(old, isDark = false))
            val inDark = IconRenderMode.valueOf(upgradeInvertedIconMode(old, isDark = true))

            // Then only the colour is decided by the theme
            assertEquals(light, inLight)
            assertEquals(IconRenderMode.of(light.style, IconColour.DARK, light.background), inDark)
        }
        assertEquals("GLYPH_INK", upgradeInvertedIconMode("GLYPH_INK", isDark = true))
    }

    @Test
    fun `a widget configuration keeps its text and fill looking the same`() {
        // Given a stored clock with inverted text and an inverted fill
        val stored = """{"clock":{"color":"THEME_INVERTED","accentColor":"THEME_INVERTED","glass":"THEME_INVERTED"}}"""

        // When upgraded in dark theme, where the text showed dark and the fill light
        val clock = decodeNativeWidgetConfig(upgradeInvertedWidgetConfig(stored, isDark = true)).clock!!

        // Then each takes that fixed choice
        assertEquals(ClockColorOption.DARK, clock.colorOption)
        assertEquals(ClockColorOption.DARK, clock.accentColorOption)
        assertEquals(GlassStyle.SOLID_LIGHT, clock.glass)
    }

    @Test
    fun `a native widget's fill is upgraded and no configuration stays none`() {
        val upgraded = upgradeInvertedWidgetConfig("""{"glass":"THEME_INVERTED"}""", isDark = false)

        assertEquals(GlassStyle.SOLID_DARK, decodeNativeWidgetConfig(upgraded).glass)
        assertNull(upgradeInvertedWidgetConfig(null, isDark = false))
    }

    @Test
    fun `an explicit theme wins over the phone's`() {
        assertEquals(false, isLauncherDark("LIGHT", systemDark = true))
        assertEquals(true, isLauncherDark("DARK", systemDark = false))
        assertEquals(true, isLauncherDark("SYSTEM", systemDark = true))
        assertEquals(false, isLauncherDark(null, systemDark = false))
    }
}
