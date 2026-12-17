package com.facetlauncher.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.ui.theme.LocalSystemWallpaperDark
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
    fun a_fixed_area_is_judged_where_it_is_not_where_the_area_sits() {
        // Given a wallpaper dark on top and bright below, and an area that sits at the top
        val split = WallpaperLuma.of(IntArray(64) { if (it < 32) Color(0xFF101828).toArgb() else Color(0xFF9CA4B0).toArgb() }, 8, 8)
        var fixed: Rect? by mutableStateOf(Rect(0f, 0.6f, 1f, 1f))
        composeRule.setContent {
            CompositionLocalProvider(LocalWallpaperLuma provides split) {
                val tone = rememberAreaTone(GlassStyle.OFF, fixedArea = fixed)
                SideEffect { dark = tone.dark }
                Box(tone.modifier.size(80.dp))
            }
        }

        // When it is judged against the bottom of the window, then against the top
        composeRule.waitForIdle()
        val bottom = dark
        fixed = Rect(0f, 0f, 1f, 0.4f)
        composeRule.waitForIdle()

        // Then the answer follows the fixed part, whatever the area's own position
        assertEquals(false, bottom)
        assertEquals(true, dark)
    }

    @Test
    fun without_a_copy_android_s_answer_decides_except_on_a_solid_panel() {
        composeRule.setContent {
            CompositionLocalProvider(LocalWallpaperLuma provides null, LocalSystemWallpaperDark provides true) {
                val tone = rememberAreaTone(glass)
                SideEffect { dark = tone.dark }
                Box(tone.modifier.size(80.dp))
            }
        }
        composeRule.waitForIdle()
        assertEquals(true, dark)

        glass = GlassStyle.SOLID_LIGHT

        composeRule.waitForIdle()
        assertEquals(false, dark)
    }

    @Test
    fun without_a_wallpaper_copy_the_theme_decides() {
        show(null)

        composeRule.waitForIdle()

        assertEquals(null, dark)
    }
}
