package com.facetlauncher.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.facetlauncher.app.data.model.GlassStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WallpaperLumaTest {

    private val size = 10

    /** Dark on the left half, light on the right. */
    private val luma = WallpaperLuma.of(
        IntArray(size * size) { (if (it % size < size / 2) Color(0xFF101828) else Color(0xFFF2EEE6)).toArgb() },
        size,
        size,
    )

    @Test
    fun `each area is judged on what is behind it`() {
        assertEquals(true, luma.isDark(left = 0f, top = 0f, right = 0.4f, bottom = 0.3f))
        assertEquals(false, luma.isDark(left = 0.6f, top = 0f, right = 1f, bottom = 0.3f))
    }

    @Test
    fun `an area waiting off to the side is judged across the width`() {
        assertEquals(luma.isDark(0f, 0f, 1f, 0.3f), luma.isDark(left = 3f, top = 0f, right = 4f, bottom = 0.3f))
    }

    @Test
    fun `an area off the screen has no answer`() {
        assertNull(luma.isDark(left = 0f, top = 1.2f, right = 1f, bottom = 1.4f))
    }

    private fun flat(color: Color) = WallpaperLuma.of(IntArray(size * size) { color.toArgb() }, size, size)

    private fun WallpaperLuma.behind(style: GlassStyle) = isDark(0f, 0f, 1f, 1f, glassTint(style, Color(0xFF3366CC), Color.White))

    @Test
    fun `dark panels turn the content light over a bright wallpaper`() {
        val sky = flat(Color(0xFF9CA4B0))
        assertEquals(false, sky.behind(GlassStyle.OFF))
        listOf(GlassStyle.DARK_FROST, GlassStyle.DIM, GlassStyle.DARK_GLASS, GlassStyle.SOLID_DARK).forEach { assertEquals(it.name, true, sky.behind(it)) }
    }

    @Test
    fun `light panels turn the content dark over a dim wallpaper`() {
        val dusk = flat(Color(0xFF5A6070))
        assertEquals(true, dusk.behind(GlassStyle.OFF))
        listOf(GlassStyle.BRIGHT, GlassStyle.SOLID_LIGHT, GlassStyle.THEME).forEach { assertEquals(it.name, false, dusk.behind(it)) }
    }

    @Test
    fun `a panel does not hide a very dark or very bright wallpaper`() {
        val night = flat(Color(0xFF101828))
        val snow = flat(Color(0xFFF2EEE6))
        listOf(GlassStyle.FROST, GlassStyle.CLEAR_GLASS, GlassStyle.ACCENT).forEach {
            assertEquals(it.name, true, night.behind(it))
            assertEquals(it.name, false, snow.behind(it))
        }
    }

    @Test
    fun `each system bar is judged on its own strip`() {
        val rows = 100
        val luma = WallpaperLuma.of(IntArray(size * rows) { (if (it / size < rows / 2) Color(0xFF101828) else Color(0xFFF2EEE6)).toArgb() }, size, rows)

        assertEquals(true, luma.behindStatusBarIsDark())
        assertEquals(false, luma.behindNavigationBarIsDark())
    }

    @Test
    fun `an area already judged is remembered until the tint changes`() {
        val luma = WallpaperLuma.of(IntArray(size * size) { Color(0xFF101828).toArgb() }, size, size)

        luma.isDark(0f, 0f, 1f, 0.5f)
        luma.isDark(0f, 0f, 1f, 0.5f)
        assertEquals(1, luma.judgedAreas)

        luma.isDark(0f, 0f, 1f, 0.5f, GlassTint(0.2f, Color.White.copy(alpha = 0.5f)))
        assertEquals(2, luma.judgedAreas)
    }
}
