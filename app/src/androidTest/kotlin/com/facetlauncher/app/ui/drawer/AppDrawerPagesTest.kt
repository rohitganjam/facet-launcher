package com.facetlauncher.app.ui.drawer

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerGridDensity
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test

class AppDrawerPagesTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** Two apps per letter, 52 in all: more than one screenful at any density. */
    private val apps = ('A'..'Z').flatMap { letter ->
        (1..2).map { n -> AppInfo(packageName = "com.example.$letter$n", activityName = ".Main", label = "$letter$n App", icon = null) }
    }

    private fun setPagesDrawer() = composeRule.setContent {
        FacetLauncherTheme {
            AppDrawerScreen(
                apps = apps.toImmutableList(),
                actions = DrawerItemActions(onAppClick = {}),
                appearance = DrawerAppearance(presentation = DrawerPresentation.PAGES, gridDensity = DrawerGridDensity.SPACIOUS),
            )
        }
    }

    private fun tile(name: String) = composeRule.onNodeWithTag("drawer_grid_tile_com.example.$name")

    @Test
    fun `first page shows the first apps and not the last`() {
        // Given the drawer in Pages presentation
        setPagesDrawer()

        // Then the first app is on screen, the last one is on a later page, and the indicator shows
        tile("A1").assertExists()
        tile("Z2").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_page_indicator").assertExists()
    }

    @Test
    fun `swiping left moves to the next page and swiping right returns`() {
        // Given the drawer on its first page
        setPagesDrawer()

        // When the pages are swiped left
        composeRule.onNodeWithTag("drawer_pages").performTouchInput { swipeLeft(startX = width * 0.8f, endX = width * 0.2f) }

        // Then the first app is off screen
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTagCount("drawer_grid_tile_com.example.A1") == 0
        }

        // When swiped back right, the first app returns
        composeRule.onNodeWithTag("drawer_pages").performTouchInput { swipeRight(startX = width * 0.2f, endX = width * 0.8f) }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTagCount("drawer_grid_tile_com.example.A1") == 1
        }
    }

    @Test
    fun `dragging the rail to the bottom shows the page with the last letter`() {
        // Given the drawer on its first page
        setPagesDrawer()

        // When the alphabet rail is dragged from top to bottom
        composeRule.onNodeWithTag("alphabet_rail").performTouchInput { swipeDown() }

        // Then the last app's page is showing
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTagCount("drawer_grid_tile_com.example.Z2") == 1
        }
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCount(tag: String): Int =
    onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size
