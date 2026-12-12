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
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.StarterGroup
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import androidx.compose.ui.test.getBoundsInRoot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppDrawerCategoriesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun app(name: String) = AppInfo(packageName = "com.example.$name", activityName = ".Main", label = "$name App", icon = null)

    private val chess = app("Chess")
    private val chat = app("Chat")
    private val maps = app("Maps")

    private val groups = StarterGroup.entries.mapIndexed { i, s -> DrawerGroup(i + 1L, "", s, s.iconKey, s.categories) }.toImmutableList()
    private val SOCIAL_ID = groups.first { it.starter == StarterGroup.SOCIAL }.id
    private val ENTERTAINMENT_ID = groups.first { it.starter == StarterGroup.ENTERTAINMENT }.id
    private val UTILITIES_ID = groups.first { it.starter == StarterGroup.UTILITIES }.id

    private fun setDrawer(presentation: DrawerPresentation = DrawerPresentation.TABS) = composeRule.setContent {
        FacetLauncherTheme {
            AppDrawerScreen(
                apps = listOf(chat, chess, maps).toImmutableList(),
                actions = DrawerItemActions(onAppClick = {}),
                appearance = DrawerAppearance(
                    presentation = presentation,
                    groups = DrawerGroups(
                        groups,
                        persistentMapOf(chess.packageName to ENTERTAINMENT_ID, chat.packageName to SOCIAL_ID, maps.packageName to UTILITIES_ID),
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
        composeRule.onNodeWithTag("drawer_category_tab_${SOCIAL_ID}").assertIsSelected()
        tile(chat).assertIsDisplayed()
        composeRule.onAllNodesWithTag("drawer_grid_tile_${chess.packageName}").assertCountEquals(0)
        composeRule.onAllNodesWithTag("drawer_grid_tile_${maps.packageName}").assertCountEquals(0)
    }

    @Test
    fun `tapping a tab swaps the apps shown`() {
        // Given the Categories layout
        setDrawer()

        // When Entertainment is tapped
        composeRule.onNodeWithTag("drawer_category_tab_${ENTERTAINMENT_ID}").performClick()

        // Then Entertainment is selected and only its app shows
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_category_tab_${ENTERTAINMENT_ID}").assertIsSelected()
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
        composeRule.onNodeWithTag("drawer_category_tab_${SOCIAL_ID}").assertIsSelected()

        // When a finger goes down on the bar and slides to its right end
        composeRule.onNodeWithTag("drawer_category_tabs").performTouchInput {
            down(Offset(width * 0.1f, centerY))
            moveTo(Offset(width * 0.95f, centerY))
            up()
        }

        // Then the last tab is selected and its app shows
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_category_tab_${UTILITIES_ID}").assertIsSelected()
        tile(maps).assertIsDisplayed()
    }

    @Test
    fun `eight groups all fit inside the tab bar`() {
        // Given eight groups, each holding one app
        val eight = (groups + DrawerGroup(8L, "Extra", null, "star", emptySet())).toImmutableList()
        val eightApps = eight.map { app("App${it.id}") }
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = eightApps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    appearance = DrawerAppearance(
                        presentation = DrawerPresentation.TABS,
                        groups = DrawerGroups(eight, persistentMapOf(*eightApps.mapIndexed { i, a -> a.packageName to eight[i].id }.toTypedArray())),
                    ),
                )
            }
        }

        // Then every tab sits within the pill
        val pill = composeRule.onNodeWithTag("drawer_category_tabs").getBoundsInRoot()
        eight.forEach { group ->
            val tab = composeRule.onNodeWithTag("drawer_category_tab_${group.id}").getBoundsInRoot()
            assertTrue("tab ${group.id} overflows the pill", tab.left >= pill.left && tab.right <= pill.right)
        }
    }
}
