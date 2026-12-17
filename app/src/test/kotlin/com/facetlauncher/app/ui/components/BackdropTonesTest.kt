package com.facetlauncher.app.ui.components

import com.facetlauncher.app.data.model.GlassStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

class BackdropTonesTest {

    private val width = 10
    private val height = 100

    private fun picture(colourAt: (row: Int) -> Color) = IntArray(width * height) { colourAt(it / width).toArgb() }

    @Test
    fun `the top, middle and bottom are judged apart`() {
        // Given a picture dark at the top and light at the bottom
        val pixels = picture { row -> if (row < 81) Color(0xFF101828) else Color(0xFFF2EEE6) }

        // When it is judged with no wash over it
        val tones = backdropTones(pixels, width, height, Color.White, topAlpha = 0f, bottomAlpha = 0f)

        // Then light content goes on the top and dark on the bottom
        assertEquals(BackdropTones(topIsDark = true, middleIsDark = true, bottomIsDark = false), tones)
    }

    @Test
    fun `the wash over the picture counts`() {
        // Given a dim picture
        val pixels = picture { Color(0xFF555555) }

        // When judged bare and under a heavy white wash
        val bare = backdropTones(pixels, width, height, Color.White, topAlpha = 0f, bottomAlpha = 0f)
        val washed = backdropTones(pixels, width, height, Color.White, topAlpha = 0.6f, bottomAlpha = 0.6f)

        // Then the wash turns it from a dark backdrop into a light one
        assertEquals(BackdropTones(topIsDark = true, middleIsDark = true, bottomIsDark = true), bare)
        assertEquals(BackdropTones(topIsDark = false, middleIsDark = false, bottomIsDark = false), washed)
    }

    @Test
    fun `a panel on a light frost is judged through both the wash and its glass`() {
        val pixels = IntArray(64) { Color(0xFF9CA4B0).toArgb() }
        val luma = washedLuma(pixels, 8, 8, Color.White, topAlpha = 0.22f, bottomAlpha = 0.10f)

        assertEquals(false, luma.isDark(0f, 0f, 1f, 1f))
        assertEquals(true, luma.isDark(0f, 0f, 1f, 1f, glassTint(GlassStyle.SOLID_DARK, Color.Blue, Color.White)))
    }

    @Test
    fun `light content holds on a mid grey and gives way on a bright one`() {
        // Given backgrounds of luminance 0.18 (past equal contrast, still mid) and 0.25
        // When they are judged
        // Then light content still reads better on the first and dark on the second
        assertEquals(true, lightContentReadsBetter(0.18f))
        assertEquals(true, lightContentReadsBetter(0.21f))
        assertEquals(false, lightContentReadsBetter(0.25f))
    }
}
