package com.facetlauncher.app.ui.theme

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import com.facetlauncher.app.data.model.ClockColorOption
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ClockColorsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun resolved(dark: Boolean, wallpaperDark: Boolean?, option: ClockColorOption): Pair<Color, Color> {
        var onWallpaper = Color.Unspecified
        var onFill = Color.Unspecified
        var ink = Color.Unspecified
        composeRule.setContent {
            CompositionLocalProvider(LocalIsDarkTheme provides dark, LocalWallpaperContentDark provides wallpaperDark) {
                onWallpaper = option.resolve()
                onFill = option.resolveOnFill()
                ink = Ink
            }
        }
        composeRule.waitForIdle()
        return (if (option == ClockColorOption.THEME) ink else onWallpaper) to onFill
    }

    @Test
    fun automaticTextOnAFillFollowsTheThemeWhateverTheWallpaper() {
        // Given a light theme over a dark wallpaper, where Automatic text on the wallpaper is light
        val (expected, onFill) = resolved(dark = false, wallpaperDark = true, option = ClockColorOption.THEME)

        // Then text on a fill is the theme's ink, which reads on the theme's own card
        assertEquals(expected, onFill)
    }

    @Test
    fun aFixedColourIsKeptOnAFill() {
        // Given Light chosen explicitly over a light theme
        val (picked, onFill) = resolved(dark = false, wallpaperDark = true, option = ClockColorOption.LIGHT)

        // Then the fill gets the same colour
        assertEquals(picked, onFill)
    }
}
