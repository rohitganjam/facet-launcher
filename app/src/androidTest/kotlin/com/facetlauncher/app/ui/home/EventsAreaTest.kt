package com.facetlauncher.app.ui.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.ui.theme.LocalWallpaperContentDark
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class EventsAreaTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var glass by mutableStateOf(GlassStyle.DARK_GLASS)
    private var dark: Boolean? = null

    @Test
    fun events_take_the_clock_colour_on_its_panel_and_their_own_off_it() {
        // Given a clock area judged dark, and events whose own area would be judged light
        composeRule.setContent {
            CompositionLocalProvider(LocalWallpaperContentDark provides true) {
                EventsArea(glass, ownArea = { CompositionLocalProvider(LocalWallpaperContentDark provides false) { it(Modifier) } }) {
                    val here = LocalWallpaperContentDark.current
                    SideEffect { dark = here }
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(true, dark)

        glass = GlassStyle.OFF

        composeRule.waitForIdle()
        assertEquals(false, dark)
    }
}
