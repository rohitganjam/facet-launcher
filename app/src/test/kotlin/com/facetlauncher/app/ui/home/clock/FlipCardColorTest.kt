package com.facetlauncher.app.ui.home.clock

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class FlipCardColorTest {

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.copy(alpha = 1f).luminance(), b.copy(alpha = 1f).luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun `light digits get a dark card`() {
        assertTrue(flipCardColor(Color.White).luminance() < 0.1f)
    }

    @Test
    fun `dark digits get a light card`() {
        assertTrue(flipCardColor(Color.Black).luminance() > 0.8f)
    }

    @Test
    fun `any digit colour keeps readable contrast against its card`() {
        // Given pale, deep and mid-tone accents
        val colors = listOf(Color(0xFFFFF176), Color(0xFF0D1B4C), Color(0xFF2196F3), Color(0xFFFF9800), Color(0xFF7F7F7F), Color(0xFFE91E63))

        // Then each reaches at least 3:1 (large text) on the chosen card
        colors.forEach { assertTrue("$it", contrast(it, flipCardColor(it)) >= 3f) }
    }
}
