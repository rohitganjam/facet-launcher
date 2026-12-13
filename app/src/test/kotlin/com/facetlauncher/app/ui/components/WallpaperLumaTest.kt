package com.facetlauncher.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
}
