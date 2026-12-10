package com.facetlauncher.app.ui.drawer

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerCategoryTabBarTest {

    @Test
    fun `a dark accent gets a white icon`() {
        assertEquals(Color.White, Color(0xFF2F4A1F).readableOn())
        assertEquals(Color.White, Color(0xFF1E3A8A).readableOn())
    }

    @Test
    fun `a light accent gets a black icon`() {
        assertEquals(Color.Black, Color(0xFFFFE082).readableOn())
        assertEquals(Color.Black, Color(0xFFA5D6A7).readableOn())
    }

    @Test
    fun `a mid tone picks whichever side has more contrast`() {
        // Given a mid green, 0xFF4CAF50 is lighter than the 0.18 luminance where the two contrasts meet
        assertEquals(Color.Black, Color(0xFF4CAF50).readableOn())
        assertEquals(Color.White, Color(0xFF2E7D32).readableOn())
    }
}
