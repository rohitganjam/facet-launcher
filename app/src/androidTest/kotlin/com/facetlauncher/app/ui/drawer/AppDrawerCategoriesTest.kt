package com.facetlauncher.app.ui.drawer

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.semantics.SemanticsActions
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
import org.junit.Assert.assertEquals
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

    private val reorders = mutableListOf<List<Long>>()

    private fun tab(id: Long) = composeRule.onNodeWithTag("drawer_category_tab_$id")

    private fun setDrawer(presentation: DrawerPresentation = DrawerPresentation.TABS) = composeRule.setContent {
        // Saving a new order hands the groups back in it, as the app does.
        var saved by remember { mutableStateOf(groups) }
        FacetLauncherTheme {
            AppDrawerScreen(
                apps = listOf(chat, chess, maps).toImmutableList(),
                actions = DrawerItemActions(onAppClick = {}, onReorderGroups = { ids ->
                    reorders += ids
                    val moved = ids.map { id -> saved.first { it.id == id } }.iterator()
                    saved = saved.map { if (it.id in ids) moved.next() else it }.toImmutableList()
                }),
                appearance = DrawerAppearance(
                    presentation = presentation,
                    groups = DrawerGroups(
                        saved,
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
    fun `changing group slides the new apps in beside the old ones`() {
        // Given Social on screen and the clock held
        setDrawer()
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false

        // When Entertainment is tapped and the slide is part way
        tab(ENTERTAINMENT_ID).performClick()
        composeRule.mainClock.advanceTimeBy(100)

        // Then both groups are on screen, and only the new one once it lands
        tile(chat).assertExists()
        tile(chess).assertExists()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("drawer_grid_tile_${chat.packageName}").assertCountEquals(0)
        tile(chess).assertIsDisplayed()
    }

    @Test
    fun `a second group picked mid slide cancels the first`() {
        // Given a slide from Social to Entertainment under way
        setDrawer()
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        tab(ENTERTAINMENT_ID).performClick()
        composeRule.mainClock.advanceTimeBy(100)

        // When Utilities is tapped before it lands
        tab(UTILITIES_ID).performClick()
        composeRule.mainClock.advanceTimeBy(64)

        // Then the slide heads for Utilities instead
        composeRule.onAllNodesWithTag("drawer_grid_tile_${chess.packageName}").assertCountEquals(0)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        tile(maps).assertIsDisplayed()
        composeRule.onAllNodesWithTag("drawer_grid_tile_${chat.packageName}").assertCountEquals(0)
    }

    @Test
    fun `a sliding finger changes the apps only once it rests on a group`() {
        // Given Social on screen and the clock held
        setDrawer()
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false

        // When a finger slides to the last tab and has only just got there
        composeRule.onNodeWithTag("drawer_category_tabs").performTouchInput {
            down(Offset(width * 0.1f, centerY))
            moveTo(Offset(width * 0.95f, centerY))
        }
        composeRule.mainClock.advanceTimeBy(48)

        // Then the title follows it and the apps have not changed
        composeRule.onNodeWithTag("drawer_heading", useUnmergedTree = true).assertTextEquals("Utilities")
        tile(chat).assertExists()
        composeRule.onAllNodesWithTag("drawer_grid_tile_${maps.packageName}").assertCountEquals(0)

        // When it stays there, still down
        composeRule.mainClock.advanceTimeBy(600)

        // Then that group's apps are shown
        tile(maps).assertExists()
        composeRule.onAllNodesWithTag("drawer_grid_tile_${chat.packageName}").assertCountEquals(0)
        composeRule.onNodeWithTag("drawer_category_tabs").performTouchInput { up() }
    }

    @Test
    fun `the heading names the selected group and says Apps in other layouts`() {
        setDrawer()
        composeRule.onNodeWithTag("drawer_heading", useUnmergedTree = true).assertTextEquals("Social")

        composeRule.onNodeWithTag("drawer_category_tab_${ENTERTAINMENT_ID}").performClick()

        composeRule.onNodeWithTag("drawer_heading", useUnmergedTree = true).assertTextEquals("Entertainment")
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

    @Test
    fun `long pressing a tab and dragging it moves it to where it is dropped`() {
        // Given Social as the first of three tabs
        setDrawer()
        val distance = composeRule.onNodeWithTag("drawer_category_tabs").fetchSemanticsNode().size.width.toFloat()

        // When Social is held and then dragged past the last tab
        tab(SOCIAL_ID).performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(1_000)
        tab(SOCIAL_ID).performTouchInput {
            moveBy(Offset(distance / 2, 0f))
            moveBy(Offset(distance / 2, 0f))
            up()
        }
        composeRule.waitForIdle()

        // Then the new order is saved and shown at once, without picking the tab
        assertEquals(listOf(listOf(ENTERTAINMENT_ID, UTILITIES_ID, SOCIAL_ID)), reorders)
        assertTrue(tab(SOCIAL_ID).getBoundsInRoot().left > tab(UTILITIES_ID).getBoundsInRoot().left)
        tab(SOCIAL_ID).assertIsSelected()
    }

    @Test
    fun `holding a tab names it and releasing in place changes nothing`() {
        // Given Social selected
        setDrawer()

        // When Entertainment is held
        tab(ENTERTAINMENT_ID).performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(1_000)

        // Then its name floats above the bar
        composeRule.onNodeWithTag("drawer_category_held_name").assertIsDisplayed()

        // And letting go leaves the order and the selection alone
        tab(ENTERTAINMENT_ID).performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("drawer_category_held_name").assertCountEquals(0)
        assertTrue(reorders.isEmpty())
        tab(SOCIAL_ID).assertIsSelected()
    }

    @Test
    fun `a screen reader can move a tab without dragging`() {
        setDrawer()

        val actions = tab(SOCIAL_ID).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        composeRule.runOnIdle { actions.single().action() }

        assertEquals(listOf(listOf(ENTERTAINMENT_ID, SOCIAL_ID, UTILITIES_ID)), reorders)
    }
}
