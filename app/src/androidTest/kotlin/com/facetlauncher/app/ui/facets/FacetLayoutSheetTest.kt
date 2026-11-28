package com.facetlauncher.app.ui.facets

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.facetlauncher.app.data.model.FacetLayoutPreset
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FacetLayoutSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val added = mutableListOf<FacetLayoutPreset?>()

    private fun setContent(offerDefaults: Boolean = true, current: FacetLayoutPreset? = null) {
        composeRule.setContent {
            FacetLauncherTheme {
                FacetLayoutSheetContent(
                    samples = FacetLayoutSamples(),
                    subtitle = "Subtitle",
                    onPick = { added += it },
                    onUseDefaults = if (offerDefaults) ({ added += null }) else null,
                    current = current,
                )
            }
        }
    }

    @Test
    fun `the button names the layout shown and adds with it`() {
        setContent()
        composeRule.onNodeWithText("Use Classic").assertExists()

        // About one card across
        composeRule.onNodeWithTag("layout_pager").performTouchInput { swipeLeft(startX = width * 0.75f, endX = width * 0.25f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("layout_name").assertTextEquals("Focus")
        composeRule.onNodeWithText("Use Focus").performScrollTo().performClick()

        assertEquals(listOf<FacetLayoutPreset?>(FacetLayoutPreset.FOCUS), added)
    }

    @Test
    fun `changing a facet opens on its layout and offers no defaults`() {
        setContent(offerDefaults = false, current = FacetLayoutPreset.GRID)

        composeRule.onNodeWithTag("layout_name").assertTextEquals("Grid")
        composeRule.onNodeWithTag("layout_sheet_use_defaults").assertDoesNotExist()
    }

    @Test
    fun `Use my defaults adds with no layout`() {
        setContent()

        composeRule.onNodeWithTag("layout_sheet_use_defaults").performScrollTo().performClick()

        assertEquals(listOf<FacetLayoutPreset?>(null), added)
    }
}
