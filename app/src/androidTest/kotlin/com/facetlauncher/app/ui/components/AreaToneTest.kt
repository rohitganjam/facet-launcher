package com.facetlauncher.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.model.GlassStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AreaToneTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val brightWallpaper = WallpaperLuma.of(IntArray(64) { Color(0xFF9CA4B0).toArgb() }, 8, 8)
    private var glass by mutableStateOf(GlassStyle.OFF)
    private var dark: Boolean? = null

    private fun show(luma: WallpaperLuma?) = composeRule.setContent {
        CompositionLocalProvider(LocalWallpaperLuma provides luma) {
            val tone = rememberAreaTone(glass)
            SideEffect { dark = tone.dark }
            Box(tone.modifier.size(80.dp))
        }
    }

    @Test
    fun an_area_is_judged_through_its_glass_panel() {
        show(brightWallpaper)
        composeRule.waitForIdle()
        assertEquals(false, dark)

        glass = GlassStyle.DARK_FROST

        composeRule.waitForIdle()
        assertEquals(true, dark)
    }

    @Test
    fun without_a_wallpaper_copy_the_theme_decides() {
        show(null)

        composeRule.waitForIdle()

        assertEquals(null, dark)
    }
}
