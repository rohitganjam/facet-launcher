package com.facetlauncher.app.ui.drawer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test

class AppDrawerCategoriesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun app(name: String) = AppInfo(packageName = "com.example.$name", activityName = ".Main", label = "$name App", icon = null)

    private val chess = app("Chess")
    private val chat = app("Chat")
    private val maps = app("Maps")

    private fun setDrawer(presentation: DrawerPresentation = DrawerPresentation.TABS) = composeRule.setContent {
        FacetLauncherTheme {
            AppDrawerScreen(
                apps = listOf(chat, chess, maps).toImmutableList(),
                actions = DrawerItemActions(onAppClick = {}),
                appearance = DrawerAppearance(
                    presentation = presentation,
                    appCategories = persistentMapOf(
                        chess.packageName to AppCategory.ENTERTAINMENT,
                        chat.packageName to AppCategory.SOCIAL,
                        maps.packageName to AppCategory.UTILITIES,
                    ).takeIf { presentation == DrawerPresentation.TABS },
                ),
            )
        }
    }

    private fun tile(app: AppInfo) = composeRule.onNodeWithTag("drawer_grid_tile_${app.packageName}")

    @Test
    fun `the first category shows its apps and not the others`() {
        // Given the Categories layout with apps in three categories
        setDrawer()

        // Then Social is selected with its app shown, and the other apps are not
        composeRule.onNodeWithTag("drawer_category_tab_SOCIAL").assertIsSelected()
        tile(chat).assertIsDisplayed()
        composeRule.onAllNodesWithTag("drawer_grid_tile_${chess.packageName}").assertCountEquals(0)
        composeRule.onAllNodesWithTag("drawer_grid_tile_${maps.packageName}").assertCountEquals(0)
    }

    @Test
    fun `tapping a tab swaps the apps shown`() {
        // Given the Categories layout
        setDrawer()

        // When Entertainment is tapped
        composeRule.onNodeWithTag("drawer_category_tab_ENTERTAINMENT").performClick()

        // Then Entertainment is selected and only its app shows
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_category_tab_ENTERTAINMENT").assertIsSelected()
        tile(chess).assertIsDisplayed()
        composeRule.onAllNodesWithTag("drawer_grid_tile_${chat.packageName}").assertCountEquals(0)
    }

    @Test
    fun `the other layouts have no category tabs`() {
        setDrawer(DrawerPresentation.GRID)

        composeRule.onAllNodesWithTag("drawer_category_tabs").assertCountEquals(0)
        tile(chat).assertIsDisplayed()
        tile(chess).assertIsDisplayed()
    }

    @Test
    fun `dragging a finger along the tab bar scrubs between the tabs`() {
        // Given the Categories layout with Social selected and Utilities the last tab
        setDrawer()
        composeRule.onNodeWithTag("drawer_category_tab_SOCIAL").assertIsSelected()

        // When a finger goes down on the bar and slides to its right end
        composeRule.onNodeWithTag("drawer_category_tabs").performTouchInput {
            down(Offset(width * 0.1f, centerY))
            moveTo(Offset(width * 0.95f, centerY))
            up()
        }

        // Then the last tab is selected and its app shows
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_category_tab_UTILITIES").assertIsSelected()
        tile(maps).assertIsDisplayed()
    }
}
