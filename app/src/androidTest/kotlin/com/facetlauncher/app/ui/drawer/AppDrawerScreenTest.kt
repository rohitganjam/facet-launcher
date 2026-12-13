package com.facetlauncher.app.ui.drawer

import android.content.Intent
import android.net.Uri
import android.os.Parcel
import android.os.UserHandle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.up
import com.facetlauncher.app.data.WorkProfileInfo
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.AppStore
import com.facetlauncher.app.data.model.ConnectionDetail
import com.facetlauncher.app.data.model.ContactConnection
import com.facetlauncher.app.data.model.ContactConnectionType
import com.facetlauncher.app.data.model.ContactInfo
import com.facetlauncher.app.data.model.DrawerFolderDisplayMode
import com.facetlauncher.app.data.model.DrawerGridDensity
import com.facetlauncher.app.data.model.DrawerListItemSize
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.data.model.RecentlyInstalledPosition
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.SearchBarPosition
import com.facetlauncher.app.data.model.SettingsSearchEntry
import com.facetlauncher.app.ui.launcher.LocalHomePressedEvent
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.LocalSystemBarsState
import com.facetlauncher.app.ui.theme.SystemBarsBackdrop
import com.facetlauncher.app.ui.theme.SystemBarsState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import org.junit.Rule
import org.junit.Test

/**
 * A real, distinct [UserHandle] for [id] — not `mock(UserHandle::class.java)`. Mockito bypasses
 * the real constructor, so a mocked `UserHandle`'s private `mHandle` field is left at Java's
 * default `0`, which is also the *real* primary user's own id — meaning `Process.myUserHandle()
 * .equals(mock(UserHandle::class.java))` spuriously returns `true` on a real device/emulator
 * (confirmed: this caused `AppDrawerScreen`'s Work-tab filter, which correctly compares real
 * `UserHandle`s via `==`, to match the personal app too). `UserHandle`'s public `Parcel`
 * constructor is the real, working way to get a genuinely distinct one for instrumented tests.
 */
private fun fakeUserHandle(id: Int): UserHandle {
    val parcel = Parcel.obtain()
    parcel.writeInt(id)
    parcel.setDataPosition(0)
    val handle = UserHandle(parcel)
    parcel.recycle()
    return handle
}

class AppDrawerScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** One app per letter A..Z, alphabetically ordered — as AppRepository would hand it over. */
    private val apps = ('A'..'Z').map { letter ->
        AppInfo(packageName = "com.example.$letter", activityName = ".Main", label = "$letter App", icon = null)
    }

    @Test
    fun groupsAppsUnderTheirLeadingLetterHeader() {
        // Given the drawer rendered with one app per letter
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        // Then the first few letter headers and their apps are both present
        composeRule.onNodeWithTag("header_A").assertExists()
        composeRule.onNodeWithText("A App").assertExists()
        composeRule.onNodeWithTag("header_B").assertExists()
        composeRule.onNodeWithText("B App").assertExists()
    }

    @Test
    fun draggingTheAlphabetRailToTheBottomScrollsTheLastLetterIntoView() {
        // Given a drawer with 26 letter groups (more content than fits on screen)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        // When the alphabet rail is dragged from its top to its bottom
        composeRule.onNodeWithTag("alphabet_rail").performTouchInput { swipeDown() }

        // Then the last letter's header ("Z") is scrolled into view
        composeRule.onNodeWithTag("header_Z").assertExists()
        composeRule.onNodeWithText("Z App").assertExists()
    }

    @Test
    fun onlyRendersLettersPresentInTheAppList() {
        // Given a drawer with apps under only three letters
        val sparseApps = listOf('A', 'M', 'Z').map { letter ->
            AppInfo(packageName = "com.example.$letter", activityName = ".Main", label = "$letter App", icon = null)
        }
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = sparseApps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        // Then the rail shows only those letters, not a fixed A-Z alphabet — "B" has no app
        // and shouldn't appear anywhere (as a rail letter or a header)
        composeRule.onNodeWithText("B").assertDoesNotExist()
    }

    @Test
    fun touchingAboveTheVisibleRailBandJumpsToTheFirstLetter() {
        // Given a sparse drawer, scrolled away from the top
        val sparseApps = listOf('A', 'M', 'Z').map { letter ->
            AppInfo(packageName = "com.example.$letter", activityName = ".Main", label = "$letter App", icon = null)
        }
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = sparseApps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }
        composeRule.onNodeWithTag("drawer_list").performTouchInput { swipeUp() }

        // When tapping at the very top of the rail's activation zone — above the visible
        // 70% band, where no letter is actually drawn
        composeRule.onNodeWithTag("alphabet_rail").performTouchInput {
            down(topCenter)
            up()
        }

        // Then it still activates — clamped to the first letter, not ignored
        composeRule.onNodeWithTag("header_A").assertExists()
    }

    @Test
    fun theLargeLetterIndicatorAppearsWhileDraggingAndDisappearsOnRelease() {
        // Given the drawer rendered
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        // When a drag on the rail starts but hasn't been released yet
        composeRule.onNodeWithTag("alphabet_rail").performTouchInput {
            down(topCenter)
            moveTo(center)
        }

        // Then the large letter indicator is showing
        composeRule.onNodeWithTag("alphabet_rail_indicator").assertExists()

        // When the drag is released
        composeRule.onNodeWithTag("alphabet_rail").performTouchInput { up() }

        // Then the indicator disappears
        composeRule.onNodeWithTag("alphabet_rail_indicator").assertDoesNotExist()
    }

    @Test
    fun leftEdgeDragProducesTheSameScrollAsRightEdgeDrag() {
        // Given the drawer — left-edge letter jump is always on, not a setting
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        // When the left-edge zone is dragged from top to bottom — now requires a drag past
        // slop, which swipeDown() correctly provides
        composeRule.onNodeWithTag("left_edge_letter_jump_zone").performTouchInput { swipeDown() }

        // Then the last letter's header is scrolled into view, same as the right rail
        composeRule.onNodeWithTag("header_Z").assertExists()
        composeRule.onNodeWithText("Z App").assertExists()
    }

    @Test
    fun leftEdgeTouchWithoutDragDoesNotScroll() {
        // Given a drawer, scrolled away from the top
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }
        composeRule.onNodeWithTag("drawer_list").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("header_A").assertIsNotDisplayed()

        // When tapping (touch down + up without movement) the left-edge zone
        composeRule.onNodeWithTag("left_edge_letter_jump_zone").performTouchInput {
            down(center)
            up()
        }

        // Then it does not scroll back to the top (letter A) — requires a drag
        composeRule.onNodeWithTag("header_A").assertIsNotDisplayed()
    }

    @Test
    fun rightRailTouchWithoutDragStillScrolls() {
        // Given a drawer, scrolled away from the top
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }
        composeRule.onNodeWithTag("drawer_list").performTouchInput { swipeUp() }
        composeRule.onNodeWithTag("header_A").assertIsNotDisplayed()

        // When tapping the right rail
        composeRule.onNodeWithTag("alphabet_rail").performTouchInput {
            down(topCenter)
            up()
        }

        // Then it still activates immediately on touch, jumping back to the top
        composeRule.onNodeWithTag("header_A").assertIsDisplayed()
    }

    @Test
    fun tappingTheSearchBarOpensTheSheetWithRecentlyUpdatedAndUsageSuggestions() {
        // Given a drawer with one recently updated app and usage data naming another
        val now = System.currentTimeMillis()
        val updated = AppInfo(packageName = "com.example.upd", activityName = ".Main", label = "Updated App", icon = null, lastUpdateTime = now)
        val used = AppInfo(packageName = "com.example.used", activityName = ".Main", label = "Used App", icon = null)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = listOf(updated, used).toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    searchSources = DrawerSearchSources(usageSuggestions = UsageSuggestions(frequent = listOf(used), lastUsed = listOf(used))),
                )
            }
        }

        // When the search bar is tapped
        composeRule.onNodeWithTag("drawer_search_open").performClick()

        // Then the sheet shows the suggestion sections as grid tiles
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("drawer_grid_tile_com.example.used").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("drawer_search_suggestions").assertExists()
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.upd").assertExists()
    }

    @Test
    fun pressingEnterOpensTheTopSearchResult() {
        // Given the search sheet with "ap" typed, which every app matches at a word start (A App first)
        var opened: AppInfo? = null
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = { opened = it }), query = query, onQueryChange = { query = it })
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("ap")

        // When the keyboard's Go key is pressed
        composeRule.onNodeWithTag("drawer_search_field").performImeAction()

        // Then the top-ranked app opens
        composeRule.waitUntil(timeoutMillis = 3_000) { opened != null }
        assertEquals("com.example.A", opened?.packageName)
    }

    @Test
    fun pressingEnterWithNoMatchingAppOpensNothing() {
        // Given a query no app matches
        var opened: AppInfo? = null
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = { opened = it }), query = query, onQueryChange = { query = it })
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("zqx")

        // When Go is pressed
        composeRule.onNodeWithTag("drawer_search_field").performImeAction()
        composeRule.waitForIdle()

        // Then nothing opens
        assertEquals(null, opened)
    }

    @Test
    fun searchSaysWhatItPutsBehindTheSystemBarsWhileOpen() {
        // Given a drawer with search at the top
        val bars = SystemBarsState()
        composeRule.setContent {
            FacetLauncherTheme {
                CompositionLocalProvider(LocalSystemBarsState provides bars) {
                    AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
                }
            }
        }
        assertEquals(null, bars.cover)

        // When search opens
        composeRule.openSearchSheet()
        composeRule.waitForIdle()

        // Then its panel is behind the status bar and the dimmed drawer behind the navigation bar
        assertEquals(SystemBarsBackdrop.THEME_SURFACE, bars.cover?.statusBar)
        assertEquals(SystemBarsBackdrop.WALLPAPER, bars.cover?.navigationBar)

        // And closing it takes that back
        composeRule.onNodeWithTag("drawer_search_sheet_back").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) { bars.cover == null }
    }

    @Test
    fun backClosesTheSheetAndLeavesTheDrawer() {
        // Given the sheet is open
        composeRule.setContent {
            FacetLauncherTheme { AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {})) }
        }
        composeRule.openSearchSheet()

        // When the sheet's back arrow is tapped
        composeRule.onNodeWithTag("drawer_search_sheet_back").performClick()

        // Then the sheet is gone and the drawer list is back
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("drawer_search_sheet").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("drawer_list").assertExists()
    }

    @Test
    fun aHiddenAppTurnsUpOnlyInSearchAndIsMarked() {
        // Given a hidden app handed to search alone
        val hidden = AppInfo(packageName = "com.example.secret", activityName = ".Main", label = "Secret Diary", icon = null, isHiddenResult = true)
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    query = query,
                    onQueryChange = { query = it },
                    searchSources = DrawerSearchSources(hiddenApps = persistentListOf(hidden)),
                )
            }
        }
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.secret").assertDoesNotExist()

        // When typing its name
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("Secret")

        // Then it is a result, carrying the hidden mark
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.secret").assertExists()
        composeRule.onNodeWithTag("hidden_app_badge", useUnmergedTree = true).assertExists()
    }

    @Test
    fun typingInTheSearchBarFiltersTheAppList() {
        // Given the drawer rendered with the search bar (default position: top)
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it })
            }
        }

        // When typing a query matching only "M App" — search mode has no letter headers (a
        // flat results list per app), so matches are checked via each app row's own testTag
        // rather than its label text, since the search field's own input text also contains
        // "M App" and would otherwise ambiguously match the same text query
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("M App")

        // Then browse mode's list/rail are gone, replaced by the flat search-results view —
        // only the matching app's row is shown, others are filtered out
        composeRule.onNodeWithTag("drawer_list").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_search_results").assertExists()
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.M").assertExists()
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.A").assertDoesNotExist()
    }

    @Test
    fun clearingTheSearchQueryRestoresTheFullList() {
        // Given a drawer filtered down to one app by typing into the search field (going
        // through the real onQueryChange callback, not an external state write, keeps this
        // in sync with Compose's own event handling/snapshot timing)
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it })
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("M App")
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.A").assertDoesNotExist()

        // When the query is cleared the same way and the sheet is closed
        composeRule.onNodeWithTag("drawer_search_field").performTextReplacement("")
        closeSearchSheet()

        // Then browse mode (letter-grouped list) is back
        composeRule.onNodeWithTag("header_A").assertExists()
    }

    @Test
    fun searchResultsAreCappedAtFiveAppsAndHaveNoLetterHeaders() {
        // Given more than 5 apps that would all match a broad query
        val manyMatches = (1..8).map { AppInfo(packageName = "com.example.match$it", activityName = ".Main", label = "Match App $it", icon = null) }
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = manyMatches.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it })
            }
        }

        // When searching a query all 8 apps match
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("Match")

        // Then only the first 5 (by the incoming list's own order) render, no letter headers at all
        for (i in 1..5) {
            composeRule.onNodeWithTag("drawer_grid_tile_com.example.match$i").assertExists()
        }
        for (i in 6..8) {
            composeRule.onNodeWithTag("drawer_grid_tile_com.example.match$i").assertDoesNotExist()
        }
        composeRule.onNodeWithTag("header_A").assertDoesNotExist()
    }

    @Test
    fun gridSearchResultsSitOnEvenlySpacedEqualWidthCells() {
        // Given grid presentation and apps whose labels differ a lot in width
        val labels = listOf("Wide Wide Wide", "I", "Mmmm")
        val matches = labels.mapIndexed { i, label ->
            AppInfo(packageName = "com.example.match$i", activityName = ".Main", label = "Match $label", icon = null)
        }
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = matches.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(presentation = DrawerPresentation.GRID),
                    query = query, onQueryChange = { query = it },
                )
            }
        }

        // When searching
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("Match")

        // Then every tile is the same width and the tiles are evenly spaced, like the browse grid
        val bounds = (0..2).map {
            composeRule.onNodeWithTag("drawer_grid_tile_com.example.match$it").fetchSemanticsNode().boundsInRoot
        }
        assert(bounds.all { kotlin.math.abs(it.width - bounds[0].width) <= 1f }) { "tile widths differ: ${bounds.map { it.width }}" }
        // Search orders results by relevance, not input order — compare left to right
        val gaps = bounds.sortedBy { it.left }.zipWithNext { a, b -> b.left - a.left }
        assert(kotlin.math.abs(gaps[0] - gaps[1]) <= 1f) { "tile spacing differs: $gaps" }
    }

    @Test
    fun emptySearchShowsTheNothingMatchesStateWithAWorkingClearButton() {
        // Given a query that matches nothing
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it })
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("zqx")

        // Then the empty state renders with the query echoed back
        composeRule.onNodeWithText("No matches found for “zqx”").assertExists()

        // When tapping Clear search
        composeRule.onNodeWithTag("drawer_search_clear").performClick()

        // Then the query is cleared, and once the sheet is closed browse mode is back
        composeRule.onNodeWithTag("drawer_search_results").assertDoesNotExist()
        closeSearchSheet()
        composeRule.onNodeWithTag("header_A").assertExists()
    }

    @Test
    fun emptySearchOffersAPlayStoreSearchForTheQuery() {
        // Given a device with the Play Store and a query that matches nothing
        var searched: Pair<AppStore, String>? = null
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    query = query,
                    onQueryChange = { query = it },
                    searchSources = DrawerSearchSources(appStore = AppStore.PLAY_STORE, onAppStoreSearchClick = { store, q -> searched = store to q }),
                )
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("duolingo")

        // When tapping Search Play Store
        composeRule.onNodeWithText("Search Play Store").assertExists().performClick()

        // Then the Play Store is asked to search for the query
        assertEquals(AppStore.PLAY_STORE to "duolingo", searched)
    }

    @Test
    fun emptySearchLabelsTheButtonForTheWebWhenThereIsNoStore() {
        // Given a device with no store but a browser
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it }, searchSources = DrawerSearchSources(appStore = AppStore.WEB))
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("zqx")

        // Then the button says it searches the web
        composeRule.onNodeWithText("Search Play Store on the web").assertExists()
    }

    @Test
    fun emptySearchHasNoStoreButtonWhenNothingCanSearchForApps() {
        // Given a device with neither a store nor a browser
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it }, searchSources = DrawerSearchSources(appStore = null))
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("zqx")

        // Then only Clear search is offered
        composeRule.onNodeWithText("No matches found for “zqx”").assertExists()
        composeRule.onNodeWithTag("drawer_search_app_store").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_search_clear").assertExists()
    }

    @Test
    fun noStoreButtonWhenASettingMatchesEvenWithoutApps() {
        // Given a query that matches no app but does match a system setting
        val wifi = SettingsSearchEntry(id = "wifi", label = "Wi-Fi", action = "android.settings.WIFI_SETTINGS")
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    query = query,
                    onQueryChange = { query = it },
                    searchSources = DrawerSearchSources(settingsEntries = persistentListOf(wifi), appStore = AppStore.PLAY_STORE),
                )
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("wifi")

        // Then the setting shows and the store search does not
        composeRule.onNodeWithText("Wi-Fi").assertExists()
        composeRule.onNodeWithTag("drawer_search_app_store").assertDoesNotExist()
    }

    private fun closeSearchSheet() {
        composeRule.onNodeWithTag("drawer_search_sheet_back").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) { composeRule.onAllNodesWithTag("drawer_search_sheet").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun overflowMenuNavigatesToSettings() {
        // Given the drawer rendered
        var settingsClicked = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(onNavigateToSettings = { settingsClicked = true }))
            }
        }

        // When opening the overflow menu and tapping "Launcher settings"
        composeRule.onNodeWithTag("drawer_search_overflow").performClick()
        composeRule.onNodeWithTag("drawer_search_overflow_settings").performClick()

        // Then it navigates to settings
        assertEquals(true, settingsClicked)
    }

    @Test
    fun theSheetChangesADrawerSetting() {
        // Given the drawer with its settings wired into the sheet
        var change: DrawerSettingChange? = null
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    searchBar = DrawerSearchBarConfig(settings = LauncherSettings(showDrawerIcons = false), onSettingChange = { change = it }),
                )
            }
        }

        // When opening the sheet and turning icons on
        composeRule.onNodeWithTag("drawer_search_overflow").performClick()
        composeRule.onNodeWithTag("show_drawer_icons_toggle").performScrollTo().performClick()

        // Then the change is reported and the sheet stays open
        assertEquals(DrawerSettingChange.ShowIcons(true), change)
        composeRule.onNodeWithTag("drawer_options_sheet").assertExists()
    }

    @Test
    fun theSheetSearchRowClosesTheSheetAndOpensTheSearchScreen() {
        // Given the drawer with its settings and the Search screen wired in
        var opened = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    searchBar = DrawerSearchBarConfig(settings = LauncherSettings(), onOpenSearchSettings = { opened = true }),
                )
            }
        }

        // When opening the sheet and tapping Search
        composeRule.onNodeWithTag("drawer_search_overflow").performClick()
        composeRule.onNodeWithTag("drawer_search_row").performScrollTo().performClick()

        // Then the screen is asked for and the sheet has gone
        assertTrue(opened)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_options_sheet").assertDoesNotExist()
    }

    @Test
    fun theIconInTheSearchFieldOpensTheSearchScreen() {
        // Given the drawer with the Search screen wired in
        var opened = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    searchBar = DrawerSearchBarConfig(onOpenSearchSettings = { opened = true }),
                )
            }
        }

        // When opening search and tapping the sliders icon
        composeRule.onNodeWithTag("drawer_search_open").performClick()
        composeRule.onNodeWithTag("drawer_search_settings").performClick()

        // Then the screen is asked for
        assertTrue(opened)
    }

    @Test
    fun onlyTheSpaceAfterTheHeadingOpensSearchInTheTopPosition() {
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        // When tapping the heading
        composeRule.onNodeWithTag("drawer_heading", useUnmergedTree = true).performClick()

        // Then nothing opens
        composeRule.onNodeWithTag("drawer_search_field").assertDoesNotExist()

        // When tapping the empty space just after it, well left of the icon
        composeRule.onNodeWithTag("drawer_search_open").performTouchInput { click(Offset(8f, height / 2f)) }

        // Then search opens
        composeRule.onNodeWithTag("drawer_search_field").assertExists()
    }

    @Test
    fun theSheetOffersTheAppVaultTile() {
        // Given the drawer with the App Vault available
        var opened = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(onOpenAppVault = { opened = true }))
            }
        }

        // When opening the sheet and tapping the vault
        composeRule.onNodeWithTag("drawer_search_overflow").performClick()
        composeRule.onNodeWithTag("drawer_search_overflow_app_vault").performClick()

        // Then the vault opens and the sheet closes
        assertEquals(true, opened)
        composeRule.onNodeWithTag("drawer_options_sheet").assertDoesNotExist()
    }

    @Test
    fun theSheetOpensHiddenAppsFromATileBeforeTheAppVault() {
        // Given the drawer with both wired up
        var opened = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(onOpenHiddenApps = { opened = true }, onOpenAppVault = {}))
            }
        }

        // When opening the sheet
        composeRule.onNodeWithTag("drawer_search_overflow").performClick()

        // Then Hidden apps sits before the vault and opens
        val hiddenLeft = composeRule.onNodeWithTag("drawer_search_overflow_hidden_apps").getBoundsInRoot().left
        assertTrue(hiddenLeft < composeRule.onNodeWithTag("drawer_search_overflow_app_vault").getBoundsInRoot().left)
        composeRule.onNodeWithTag("drawer_search_overflow_hidden_apps").performClick()
        assertEquals(true, opened)
    }

    @Test
    fun theSheetHasNoAppVaultTileWhenItIsNotWiredUp() {
        composeRule.setContent {
            FacetLauncherTheme { AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {})) }
        }

        composeRule.onNodeWithTag("drawer_search_overflow").performClick()

        composeRule.onNodeWithTag("drawer_search_overflow_app_vault").assertDoesNotExist()
    }

    @Test
    fun headerHasNoSecureFolderButtonWhenItIsNotInstalled() {
        // Given Secure Folder isn't installed (no launch intent available)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(secureFolderIntent = null))
            }
        }

        composeRule.onNodeWithTag("drawer_header_secure_folder").assertDoesNotExist()
    }

    @Test
    fun headerOpensSecureFolderWhenInstalled() {
        // Given Secure Folder is installed
        var openedIntent: Intent? = null
        val secureFolderIntent = Intent(Intent.ACTION_MAIN)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    searchBar = DrawerSearchBarConfig(
                        secureFolderIntent = secureFolderIntent,
                        onOpenSecureFolder = { openedIntent = it },
                    ),
                )
            }
        }

        // When tapping its button in the header
        composeRule.onNodeWithTag("drawer_header_secure_folder").performClick()

        // Then it launches Secure Folder's own intent
        assertEquals(secureFolderIntent, openedIntent)
    }

    @Test
    fun headerHasNoPrivateSpaceButtonWhenItIsNotConfigured() {
        // Given Private Space isn't configured on this device
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(showPrivateSpaceRow = false))
            }
        }

        composeRule.onNodeWithTag("drawer_header_private_space").assertDoesNotExist()
    }

    @Test
    fun headerTapsThroughToPrivateSpaceWhenShown() {
        // Given Private Space is configured (locked or unlocked — the button itself doesn't branch on which)
        var clicked = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    searchBar = DrawerSearchBarConfig(
                        showPrivateSpaceRow = true,
                        onPrivateSpaceRowClick = { clicked = true },
                    ),
                )
            }
        }

        // When tapping its button
        composeRule.onNodeWithTag("drawer_header_private_space").performClick()

        // Then the caller's own click handler fires — it decides between opening the screen and the OS unlock flow
        assertEquals(true, clicked)
    }

    @Test
    fun topPositionPutsSearchInTheHeaderWithNoBar() {
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(position = SearchBarPosition.TOP))
            }
        }

        composeRule.onNodeWithTag("drawer_heading", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("drawer_search_bar").assertDoesNotExist()
        val top = composeRule.onNodeWithTag("drawer_search_open").fetchSemanticsNode().boundsInRoot.top
        val screenHeight = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.height
        assert(top < screenHeight / 2) { "expected search (top=$top) in the upper half (< ${screenHeight / 2})" }
    }

    @Test
    fun bottomPositionedSearchBarSitsInTheLowerHalfOfTheScreen() {
        // Given the drawer rendered with the search bar at the bottom
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(position = SearchBarPosition.BOTTOM))
            }
        }

        // Then it sits in the lower half of the screen
        val barTop = composeRule.onNodeWithTag("drawer_search_bar").fetchSemanticsNode().boundsInRoot.top
        val screenHeight = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.height
        assert(barTop > screenHeight / 2) { "expected bottom-positioned bar (top=$barTop) in the lower half (> ${screenHeight / 2})" }
    }

    @Test
    fun floatingPositionShowsAButtonThatOpensSearch() {
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(position = SearchBarPosition.FLOATING))
            }
        }

        composeRule.onNodeWithTag("drawer_search_bar").assertDoesNotExist()
        val top = composeRule.onNodeWithTag("drawer_search_open").fetchSemanticsNode().boundsInRoot.top
        val screenHeight = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.height
        assert(top > screenHeight / 2) { "expected the button (top=$top) in the lower half (> ${screenHeight / 2})" }
        composeRule.onNodeWithTag("drawer_search_open").performClick()
        composeRule.onNodeWithTag("drawer_search_sheet").assertExists()
    }

    @Test
    fun gridPresentationRendersTilesInsteadOfRowsForTheSameAppSet() {
        // Given the drawer in Grid presentation
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(presentation = DrawerPresentation.GRID))
            }
        }

        // Then it renders the grid container (not the list) with a tile per app — no letter
        // headers at all, Grid is a continuous grid, not visually grouped
        composeRule.onNodeWithTag("drawer_grid").assertExists()
        composeRule.onNodeWithTag("drawer_list").assertDoesNotExist()
        composeRule.onNodeWithTag("header_A").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.A").assertExists()
    }

    @Test
    fun draggingTheAlphabetRailInGridPresentationScrollsToTheLetterSFirstApp() {
        // Given the drawer in Grid presentation with 26 letters, no headers to scroll to
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(presentation = DrawerPresentation.GRID))
            }
        }

        // When the alphabet rail is dragged from its top to its bottom — same rail, same
        // gesture handling as List presentation, just scrolling a LazyGridState this time
        composeRule.onNodeWithTag("alphabet_rail").performTouchInput { swipeDown() }

        // Then the last letter's tile (its only app, since one app per letter here) is scrolled
        // into view — no header exists to assert on in Grid mode
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.Z").assertExists()
    }

    @Test
    fun gridFolderTileIsAsWideAsAnAppTile() {
        // Given the drawer in Grid presentation with a folder pinned first
        val folder = Folder(id = 1, name = "Zeta Folder", apps = emptyList())
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    folderCandidates = listOf(folder).toImmutableList(),
                    appearance = DrawerAppearance(presentation = DrawerPresentation.GRID, folderDisplayMode = DrawerFolderDisplayMode.SHOW_FIRST),
                )
            }
        }

        // Then the folder tile fills its cell like an app tile, so its glyph centres in the column
        val folderWidth = composeRule.onNodeWithTag("drawer_grid_folder_tile_1").fetchSemanticsNode().boundsInRoot.width
        val appWidth = composeRule.onNodeWithTag("drawer_grid_tile_com.example.A").fetchSemanticsNode().boundsInRoot.width
        assertEquals(appWidth, folderWidth, 1f)
    }

    @Test
    fun gridDensityControlsTileHeight() {
        // Given the drawer in Grid presentation at Spacious density (fewer rows, so tiles get more of the
        // viewport's height each) — a single setContent with reactive state driving [gridDensity],
        // not two separate setContent calls on the same Activity (no longer permitted by the
        // current compose-ui-test/activity libraries — see chat history).
        var gridDensity by mutableStateOf(DrawerGridDensity.SPACIOUS)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(presentation = DrawerPresentation.GRID, gridDensity = gridDensity))
            }
        }
        val spaciousHeight = composeRule.onNodeWithTag("drawer_grid_tile_com.example.A").fetchSemanticsNode().boundsInRoot.height

        // When the same drawer instead uses Compact density (more rows, so tiles get less height each,
        // since more rows must fit in the same viewport)
        gridDensity = DrawerGridDensity.COMPACT
        composeRule.waitForIdle()
        val compactHeight = composeRule.onNodeWithTag("drawer_grid_tile_com.example.A").fetchSemanticsNode().boundsInRoot.height

        // Then tile height tracks the selected density — this is the
        // regression this test guards: before the fix, the density never reached the grid, so
        // tile height was purely content-intrinsic and identical regardless of row count.
        assert(spaciousHeight > compactHeight) {
            "expected Spacious to produce taller tiles than Compact: $spaciousHeight vs $compactHeight"
        }
    }

    @Test
    fun listItemSizeSettingControlsRowHeight() {
        // Given the drawer in List presentation at the Compact item size (today's unchanged
        // default height) — a single setContent with reactive state driving [itemSize], not two
        // separate setContent calls on the same Activity (see the identical note above).
        var itemSize by mutableStateOf(DrawerListItemSize.COMPACT)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(listItemSize = itemSize))
            }
        }
        val compactHeight = composeRule.onNodeWithTag("drawer_app_row_com.example.A").fetchSemanticsNode().boundsInRoot.height

        // When the same drawer instead uses the Spacious item size
        itemSize = DrawerListItemSize.SPACIOUS
        composeRule.waitForIdle()
        val spaciousHeight = composeRule.onNodeWithTag("drawer_app_row_com.example.A").fetchSemanticsNode().boundsInRoot.height

        // Then Spacious rows are taller than Compact rows
        assert(spaciousHeight > compactHeight) {
            "expected Spacious rows ($spaciousHeight) to be taller than Compact rows ($compactHeight)"
        }
    }

    @Test
    fun contactsSectionIsOmittedEntirelyWhenThereAreNoMatches() {
        // Given a search with app matches but an empty contacts list (READ_CONTACTS denied, F6
        // off, or genuinely no contact matches — all three look identical from here, per the
        // `4p` mockup's own "denied → app results only" annotation)
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it }, searchSources = DrawerSearchSources(contacts = persistentListOf()))
            }
        }

        // When searching
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("M App")

        // Then no contacts section renders at all, only the apps section
        composeRule.onNodeWithText("CONTACTS").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.M").assertExists()
    }

    @Test
    fun contactsPermissionBannerShowsWhileSearchingAndDismissesOnItsOwnClick() {
        // Given the caller reports READ_CONTACTS isn't granted (mirrors DrawerViewModel.showContactsPermissionPrompt)
        var query by mutableStateOf("")
        var showPrompt by mutableStateOf(false)
        var clicked = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    query = query,
                    onQueryChange = { query = it },
                    searchSources = DrawerSearchSources(
                        contacts = persistentListOf(),
                        showContactsPermissionPrompt = showPrompt,
                        onContactsPermissionPromptClick = { clicked = true; showPrompt = false },
                    ),
                )
            }
        }

        // Then it stays hidden while there's no query yet
        composeRule.onNodeWithTag("drawer_contacts_access_strip").assertDoesNotExist()

        // When searching while the prompt condition holds
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("M App")
        showPrompt = true
        composeRule.waitForIdle()

        // Then the banner renders under a CONTACTS header alongside the app results
        composeRule.onNodeWithText("CONTACTS").assertExists()
        composeRule.onNodeWithTag("drawer_contacts_access_strip").assertExists()
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.M").assertExists()

        // When tapping the banner
        composeRule.onNodeWithTag("drawer_contacts_access_strip").performClick()

        // Then its own click callback fires and (per the caller's own state, mirroring the dismiss-on-click contract) it disappears immediately
        assertEquals(true, clicked)
        composeRule.onNodeWithTag("drawer_contacts_access_strip").assertDoesNotExist()
    }

    @Test
    fun contactsSettingOffBannerShowsWhileSearchingAndDismissesOnItsOwnClick() {
        // Given the caller reports READ_CONTACTS is granted but the "Search contacts" setting is
        // off (mirrors DrawerViewModel.showContactsSettingPrompt)
        var query by mutableStateOf("")
        var showPrompt by mutableStateOf(false)
        var clicked = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    query = query,
                    onQueryChange = { query = it },
                    searchSources = DrawerSearchSources(
                        contacts = persistentListOf(),
                        showContactsSettingPrompt = showPrompt,
                        onContactsSettingPromptClick = { clicked = true; showPrompt = false },
                    ),
                )
            }
        }

        // Then it stays hidden while there's no query yet
        composeRule.onNodeWithTag("drawer_contacts_setting_off_strip").assertDoesNotExist()

        // When searching while the prompt condition holds
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("M App")
        showPrompt = true
        composeRule.waitForIdle()

        // Then the banner renders under a CONTACTS header alongside the app results
        composeRule.onNodeWithText("CONTACTS").assertExists()
        composeRule.onNodeWithTag("drawer_contacts_setting_off_strip").assertExists()
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.M").assertExists()

        // When tapping the banner
        composeRule.onNodeWithTag("drawer_contacts_setting_off_strip").performClick()

        // Then its own click callback fires and (per the caller's own state, mirroring the dismiss-on-click contract) it disappears immediately
        assertEquals(true, clicked)
        composeRule.onNodeWithTag("drawer_contacts_setting_off_strip").assertDoesNotExist()
    }

    @Test
    fun tappingAContactTileOpensTheConnectionsSheetForThem() {
        // Given a search that also has a contact match, with a fake connections provider
        // standing in for ContactRepository.getConnections (Phase 9 — see chat history)
        var query by mutableStateOf("")
        val contact = ContactInfo(id = "1", displayName = "Jane Doe", phoneNumber = "555-1234")
        val callConnection = ContactConnection(
            ContactConnectionType.CALL,
            "Call",
            null,
            ConnectionDetail.Single("555-1234", "Mobile", Intent(Intent.ACTION_DIAL, Uri.parse("tel:555-1234"))),
        )
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    query = query,
                    onQueryChange = { query = it },
                    searchSources = DrawerSearchSources(
                        contacts = listOf(contact).toImmutableList(),
                        onRequestConnections = { listOf(callConnection) },
                    ),
                )
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("Jane")

        // Then the contact renders in the results, sheet not open yet
        composeRule.onNodeWithText("CONTACTS").assertExists()
        composeRule.onNodeWithText("Jane Doe").assertExists()
        composeRule.onNodeWithTag("contact_connections_sheet").assertDoesNotExist()

        // When tapping the contact tile
        composeRule.onNodeWithTag("contact_result_tile_1").performClick()

        // Then the connections sheet opens, showing their name and fetched Call connection
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching { composeRule.onNodeWithTag("contact_connections_sheet").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("contact_connection_call_call").assertExists()

        // When tapping the scrim to dismiss
        composeRule.onNodeWithTag("contact_connections_scrim").performClick()

        // Then the sheet closes
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching { composeRule.onNodeWithTag("contact_connections_sheet").assertDoesNotExist() }.isSuccess
        }
    }

    @Test
    fun homePressLeavesTheSheetsForTheDrawerToCloseAroundThenRemovesThemOnceClosed() {
        // Given the connections sheet is open for a contact
        var query by mutableStateOf("")
        var isDrawerOpen by mutableStateOf(true)
        val homePressedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val contact = ContactInfo(id = "1", displayName = "Jane Doe", phoneNumber = "555-1234")
        val callConnection = ContactConnection(
            ContactConnectionType.CALL,
            "Call",
            null,
            ConnectionDetail.Single("555-1234", "Mobile", Intent(Intent.ACTION_DIAL, Uri.parse("tel:555-1234"))),
        )
        composeRule.setContent {
            FacetLauncherTheme {
                CompositionLocalProvider(LocalHomePressedEvent provides homePressedEvent) {
                    AppDrawerScreen(
                        apps = apps.toImmutableList(),
                        actions = DrawerItemActions(onAppClick = {}),
                        query = query,
                        onQueryChange = { query = it },
                        searchSources = DrawerSearchSources(
                            contacts = listOf(contact).toImmutableList(),
                            onRequestConnections = { listOf(callConnection) },
                        ),
                        isDrawerOpen = isDrawerOpen,
                    )
                }
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("Jane")
        composeRule.onNodeWithTag("contact_result_tile_1").performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching { composeRule.onNodeWithTag("contact_connections_sheet").assertIsDisplayed() }.isSuccess
        }

        // When Home is pressed
        homePressedEvent.tryEmit(Unit)
        composeRule.waitForIdle()

        // Then both sheets stay as they are, to slide out with the drawer
        composeRule.onNodeWithTag("contact_connections_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_search_sheet").assertExists()
        assertEquals("Jane", query)

        // And once the drawer is closed, both are removed at once, with no slide out that could bring them back into view
        composeRule.mainClock.autoAdvance = false
        isDrawerOpen = false
        repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
        composeRule.onNodeWithTag("contact_connections_sheet").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_search_sheet").assertDoesNotExist()
        composeRule.mainClock.autoAdvance = true
        assertEquals("", query)
    }

    @Test
    fun settingsSectionIsOmittedEntirelyWhenThereAreNoMatches() {
        // Given a search with app matches but no settings entries (F "Search settings" off, or
        // genuinely no matches — both look identical from here)
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it }, searchSources = DrawerSearchSources(settingsEntries = persistentListOf()))
            }
        }

        // When searching
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("M App")

        // Then no settings section renders at all, only the apps section
        composeRule.onNodeWithText("SETTINGS").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.M").assertExists()
    }

    @Test
    fun tappingASettingsResultTileFiresItsOwnClickCallback() {
        // Given a search that also has a settings match
        var query by mutableStateOf("")
        val entry = SettingsSearchEntry(id = "wifi", label = "Wi-Fi", action = "android.settings.WIFI_SETTINGS")
        var clickedEntry: SettingsSearchEntry? = null
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    query = query,
                    onQueryChange = { query = it },
                    searchSources = DrawerSearchSources(
                        settingsEntries = listOf(entry).toImmutableList(),
                        onSettingsEntryClick = { clickedEntry = it },
                    ),
                )
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("wifi")

        // Then it renders under a SETTINGS header alongside the app results
        composeRule.onNodeWithText("SETTINGS").assertExists()
        composeRule.onNodeWithText("Wi-Fi").assertExists()

        // When tapping the settings tile
        composeRule.onNodeWithTag("settings_result_tile_wifi").performClick()

        // Then its own click callback fires with that entry
        assertEquals(entry, clickedEntry)
    }

    @Test
    fun settingsAndContactResultsSitSideBySideAsGridTiles() {
        // Given a search with two settings matches and two contacts, one with a photo
        var query by mutableStateOf("")
        val settings = listOf(
            SettingsSearchEntry(id = "wifi", label = "Wi-Fi", action = "android.settings.WIFI_SETTINGS"),
            SettingsSearchEntry(id = "bluetooth", label = "Bluetooth", action = "android.settings.BLUETOOTH_SETTINGS"),
        )
        val contacts = listOf(
            ContactInfo(id = "1", displayName = "Jane Doe", phoneNumber = "555-1234", photo = ImageBitmap(8, 8)),
            ContactInfo(id = "2", displayName = "Jon Roe", phoneNumber = "555-5678"),
        )
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    query = query,
                    onQueryChange = { query = it },
                    searchSources = DrawerSearchSources(
                        contacts = contacts.toImmutableList(),
                        settingsEntries = settings.toImmutableList(),
                    ),
                )
            }
        }
        composeRule.openSearchSheet()

        // When the results show
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("j")

        // Then each pair shares a row: same top, different left
        listOf("settings_result_tile_wifi" to "settings_result_tile_bluetooth", "contact_result_tile_1" to "contact_result_tile_2").forEach { (a, b) ->
            val first = composeRule.onNodeWithTag(a).getUnclippedBoundsInRoot()
            val second = composeRule.onNodeWithTag(b).getUnclippedBoundsInRoot()
            assertEquals(first.top, second.top)
            assertTrue(second.left > first.left)
        }

        // And only the contact with a photo draws it
        composeRule.onNodeWithTag("contact_result_photo_1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("contact_result_photo_2", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun searchResultsAreHiddenAndBrowseModeReturnsOnBackPress() {
        // Given a drawer mid-search
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), query = query, onQueryChange = { query = it })
            }
        }
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("M App")
        composeRule.onNodeWithTag("drawer_search_results").assertExists()

        // When pressing back — the search field still holds focus with the IME visible, so the
        // first system back press is consumed by the keyboard dismissal (standard OS behavior,
        // handled below the Activity's back-callback stack, before our BackHandler ever sees it)
        // rather than by our own BackHandler. Close the keyboard first so this exercises our
        // handler specifically, matching what a real user sees after that first back press.
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.waitForIdle()
        androidx.test.espresso.Espresso.pressBack()
        composeRule.waitForIdle()

        // Then the query is cleared and browse mode is back — the drawer itself isn't closed
        // (that's HomeDrawerRoute's own BackHandler, one level up, not exercised here). The
        // search-results container exits via a real animation (per CLAUDE.md's testing policy,
        // never disabled), so wait it out rather than asserting the instant after the back press.
        composeRule.waitUntil(timeoutMillis = 3_000) { composeRule.onAllNodesWithTag("drawer_search_sheet").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithTag("header_A").assertExists()
    }

    @Test
    fun longPressingAListRowOpensTheContextMenu() {
        // Given List presentation (the default)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }
        composeRule.onNodeWithTag("app_context_menu").assertDoesNotExist()

        // When a row is long-pressed (F12)
        composeRule.onNodeWithTag("drawer_app_row_com.example.A").performTouchInput { longClick() }

        // Then the context menu opens
        composeRule.onNodeWithTag("app_context_menu").assertExists()
    }

    @Test
    fun theMenuOpensAtTheLongPressThresholdWithoutWaitingForRelease() {
        // Given List presentation (the default)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }
        composeRule.onNodeWithTag("app_context_menu").assertDoesNotExist()

        // When a row is held past the long-press threshold without lifting the finger — pause
        // the test clock and drive it forward explicitly so the long-press coroutine timeout
        // fires deterministically, matching this codebase's `createComposeRule()` virtual-time host.
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("drawer_app_row_com.example.A").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        // Then the menu has already opened, without the finger having lifted
        composeRule.onNodeWithTag("app_context_menu").assertExists()

        composeRule.onNodeWithTag("drawer_app_row_com.example.A").performTouchInput { up() }
    }

    @Test
    fun longPressingAGridTileOpensTheContextMenu() {
        // Given Grid presentation
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(presentation = DrawerPresentation.GRID))
            }
        }
        composeRule.onNodeWithTag("app_context_menu").assertDoesNotExist()

        // When a tile is long-pressed (F12)
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.A").performTouchInput { longClick() }

        // Then the context menu opens
        composeRule.onNodeWithTag("app_context_menu").assertExists()
    }

    @Test
    fun profileTabRowIsHiddenWithoutAWorkProfile() {
        // Given the default, no-Work-Profile case (hasWorkProfile defaults to false)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        // Then no Personal/Work switcher renders — a device without a Work Profile sees no change
        composeRule.onNodeWithTag("drawer_profile_tab_personal").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_profile_tab_work").assertDoesNotExist()
    }

    @Test
    fun switchingToTheWorkTabShowsOnlyWorkProfileApps() {
        // Given a mix of personal and Work Profile apps, with a Work Profile present — the two
        // copies differ by real UserHandle (not just display profile), since that's the actual
        // identity the Work tab filters on (AppDrawerScreen's tabScopedApps).
        val workHandle = fakeUserHandle(10)
        val mixedApps = listOf(
            AppInfo(packageName = "com.example.a", activityName = ".Main", label = "A App", icon = null, profile = AppProfile.PERSONAL),
            AppInfo(packageName = "com.example.a", activityName = ".Main", label = "A App", icon = null, profile = AppProfile.WORK, userHandle = workHandle),
        )
        val workProfiles = listOf(WorkProfileInfo(handle = workHandle, isPaused = false, label = "Work"))
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = mixedApps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), workProfiles = workProfiles.toImmutableList())
            }
        }

        // Then the Personal tab is selected by default, showing just one "A App"
        composeRule.onNodeWithTag("drawer_profile_tab_personal").assertExists()
        composeRule.onAllNodesWithText("A App").assertCountEquals(1)

        // When switching to the Work tab
        composeRule.onNodeWithTag("drawer_profile_tab_work_${workHandle.hashCode()}").performClick()

        // Then it still shows one "A App" — the Work Profile copy, not the personal one collapsed together
        composeRule.onAllNodesWithText("A App").assertCountEquals(1)
    }

    @Test
    fun searchingShowsResultsFromBothProfilesRegardlessOfTheSelectedTab() {
        // Given the same package installed in both profiles, and the Personal tab selected — the
        // two copies differ by real UserHandle, not just display profile.
        val workHandle = fakeUserHandle(10)
        val mixedApps = listOf(
            AppInfo(packageName = "com.example.a", activityName = ".Main", label = "Chat", icon = null, profile = AppProfile.PERSONAL),
            AppInfo(packageName = "com.example.a", activityName = ".Main", label = "Chat", icon = null, profile = AppProfile.WORK, userHandle = workHandle),
        )
        val workProfiles = listOf(WorkProfileInfo(handle = workHandle, isPaused = false, label = "Work"))
        var query by mutableStateOf("")
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = mixedApps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), workProfiles = workProfiles.toImmutableList(), query = query, onQueryChange = { query = it })
            }
        }

        // When searching for it
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("Chat")

        // Then both the personal and Work Profile copies show up as separate result rows — search
        // isn't scoped to the tab. 3, not 2: the search field's own typed value also matches "Chat".
        composeRule.onAllNodesWithText("Chat").assertCountEquals(3)
    }

    @Test
    fun folderDisplayModeDoNotShowKeepsFoldersOutOfTheDrawerEntirely() {
        // Given a real folder exists but the setting defaults to DO_NOT_SHOW
        val folder = Folder(id = 1, name = "Zeta Folder", apps = emptyList())
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), folderCandidates = listOf(folder).toImmutableList())
            }
        }

        // Then it never renders as a drawer entry
        composeRule.onNodeWithText("Zeta Folder").assertDoesNotExist()
        composeRule.onNodeWithTag("header_folders").assertDoesNotExist()
    }

    @Test
    fun folderDisplayModeShowFirstPinsAFoldersSectionAheadOfTheLetteredList() {
        // Given SHOW_FIRST with one folder
        val folder = Folder(id = 1, name = "Zeta Folder", apps = emptyList())
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    folderCandidates = listOf(folder).toImmutableList(),
                    appearance = DrawerAppearance(folderDisplayMode = DrawerFolderDisplayMode.SHOW_FIRST),
                )
            }
        }

        // Then a dedicated "Folders" header and the folder row both exist, ahead of "A"'s header
        composeRule.onNodeWithTag("header_folders").assertExists()
        composeRule.onNodeWithText("Zeta Folder").assertExists()
        composeRule.onNodeWithTag("header_A").assertExists()
    }

    @Test
    fun folderDisplayModeShowLastPinsAFoldersSectionAfterTheLetteredList() {
        // Given SHOW_LAST with one folder
        val folder = Folder(id = 1, name = "Zeta Folder", apps = emptyList())
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    folderCandidates = listOf(folder).toImmutableList(),
                    appearance = DrawerAppearance(folderDisplayMode = DrawerFolderDisplayMode.SHOW_LAST),
                )
            }
        }

        // Then the folder still renders, in its own pinned section after all 26 letter groups —
        // scrolled to first, since a LazyColumn only composes what's near the viewport and this
        // section sits well past the initially-visible "A"/"B" rows.
        composeRule.onNodeWithTag("drawer_list").performScrollToNode(hasTestTag("header_folders"))
        composeRule.onNodeWithTag("header_folders").assertExists()
        composeRule.onNodeWithText("Zeta Folder").assertExists()
    }

    @Test
    fun folderDisplayModeInlineSortsTheFolderIntoItsOwnLetterAmongTheApps() {
        // Given INLINE mode with a folder named to sort under "A", alongside the "A App"
        val folder = Folder(id = 1, name = "Ace Folder", apps = emptyList())
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = apps.toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    folderCandidates = listOf(folder).toImmutableList(),
                    appearance = DrawerAppearance(folderDisplayMode = DrawerFolderDisplayMode.INLINE),
                )
            }
        }

        // Then the folder renders under the shared "A" header — no separate "Folders" section
        composeRule.onNodeWithTag("header_folders").assertDoesNotExist()
        composeRule.onNodeWithTag("header_A").assertExists()
        composeRule.onNodeWithText("Ace Folder").assertExists()
        composeRule.onNodeWithText("A App").assertExists()
    }

    /** All 26 [apps] default to `firstInstallTime = 0L` — none ever qualify as recently installed on their own, so every test below seeds its own recently-installed app explicitly. */
    private fun recentApp(letter: Char = 'Z', userHandle: UserHandle? = null) = AppInfo(
        packageName = "com.example.recent$letter",
        activityName = ".Main",
        label = "Recent $letter App",
        icon = null,
        firstInstallTime = System.currentTimeMillis(),
        userHandle = userHandle ?: android.os.Process.myUserHandle(),
    )

    @Test
    fun recentlyInstalledRowShowsWhenAnAppQualifiesAndTheSettingIsOn() {
        // Given the default setting (on) and one recently-installed app
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = (apps + recentApp()).toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        composeRule.onNodeWithTag("drawer_recently_installed_row").assertExists()
        // ...with its own icon-only section header, same as a letter or "Folders" header
        composeRule.onNodeWithTag("header_recently_installed").assertExists()
    }

    @Test
    fun recentlyInstalledRowIsHiddenWhenTheSettingIsOff() {
        // Given a qualifying app, but the setting turned off
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = (apps + recentApp()).toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(recentlyInstalledPosition = RecentlyInstalledPosition.DO_NOT_SHOW))
            }
        }

        composeRule.onNodeWithTag("drawer_recently_installed_row").assertDoesNotExist()
        composeRule.onNodeWithTag("header_recently_installed").assertDoesNotExist()
    }

    @Test
    fun recentlyInstalledRowSitsAtTheBottomWhenPositionIsShowLast() {
        // Given a qualifying app and the setting set to show it last
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = (apps + recentApp()).toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(recentlyInstalledPosition = RecentlyInstalledPosition.SHOW_LAST))
            }
        }

        // Then it still renders, past all 26 letter groups — scrolled to first, since a
        // LazyColumn only composes what's near the viewport and this row sits well past the
        // initially-visible "A"/"B" rows (mirrors folderDisplayModeShowLastPinsAFoldersSection...).
        composeRule.onNodeWithTag("drawer_list").performScrollToNode(hasTestTag("drawer_recently_installed_row"))
        composeRule.onNodeWithTag("drawer_recently_installed_row").assertExists()
        composeRule.onNodeWithTag("header_recently_installed").assertExists()
    }

    @Test
    fun recentlyInstalledRowIsHiddenWhenNoAppsQualify() {
        // Given the setting on, but no app installed recently (all firstInstallTime = 0L)
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        composeRule.onNodeWithTag("drawer_recently_installed_row").assertDoesNotExist()
    }

    @Test
    fun recentlyInstalledRowSitsAboveAShowFirstFolderSection() {
        // Given a qualifying app and a SHOW_FIRST folder
        val folder = Folder(id = 1, name = "Zeta Folder", apps = emptyList())
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(
                    apps = (apps + recentApp()).toImmutableList(),
                    actions = DrawerItemActions(onAppClick = {}),
                    folderCandidates = listOf(folder).toImmutableList(),
                    appearance = DrawerAppearance(folderDisplayMode = DrawerFolderDisplayMode.SHOW_FIRST),
                )
            }
        }

        // Then both exist, with the recently-installed row above the folder in root-relative position
        val rowTop = composeRule.onNodeWithTag("drawer_recently_installed_row").fetchSemanticsNode().boundsInRoot.top
        val folderTop = composeRule.onNodeWithTag("drawer_folder_row_1").fetchSemanticsNode().boundsInRoot.top
        assert(rowTop < folderTop)
    }

    @Test
    fun tappingRecentlyInstalledRowOpensTheSheetWithTheExpectedApp() {
        // Given one recently-installed app
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = (apps + recentApp('Z')).toImmutableList(), actions = DrawerItemActions(onAppClick = {}))
            }
        }

        // When tapping the row
        composeRule.onNodeWithTag("drawer_recently_installed_row").performClick()

        // Then the sheet opens showing that app
        composeRule.onNodeWithTag("folder_contents_sheet").assertExists()
        composeRule.onNodeWithText("Recent Z App").assertExists()
        // ...with no "Rename" action, since this isn't a real folder
        composeRule.onNodeWithTag("folder_contents_sheet_rename").assertDoesNotExist()
        // ...and a recency badge on the contained app's icon
        composeRule.onNodeWithTag("recency_badge_com.example.recentZ", useUnmergedTree = true).assertExists()
    }

    @Test
    fun recentlyInstalledRowIsHiddenInGridPresentation() {
        // Given Grid presentation and one recently-installed app — the feature is List-only
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = (apps + recentApp()).toImmutableList(), actions = DrawerItemActions(onAppClick = {}), appearance = DrawerAppearance(presentation = DrawerPresentation.GRID))
            }
        }

        composeRule.onNodeWithTag("drawer_recently_installed_row").assertDoesNotExist()
    }

    @Test
    fun recentlyInstalledAppsAreScopedToTheActiveTabUnlikePinnedFolders() {
        // Given a Personal recently-installed app and a Work recently-installed app, Personal
        // selected (the default tab)
        val workHandle = fakeUserHandle(7)
        val personalRecent = recentApp('P')
        val workRecent = recentApp('W', userHandle = workHandle).copy(profile = AppProfile.WORK)
        val workProfiles = listOf(WorkProfileInfo(handle = workHandle, isPaused = false, label = "Work"))
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = (apps + personalRecent + workRecent).toImmutableList(), actions = DrawerItemActions(onAppClick = {}), workProfiles = workProfiles.toImmutableList())
            }
        }

        // Then the sheet shows only the Personal app — the Work Profile's own recently-installed
        // app is excluded, unlike a pinned folder (deliberately NOT tab-filtered — see chat history)
        composeRule.onNodeWithTag("drawer_recently_installed_row").performClick()
        composeRule.onNodeWithText("Recent P App").assertExists()
        composeRule.onNodeWithText("Recent W App").assertDoesNotExist()
    }

    @Test
    fun overflowMenuOffersEditGroupsOnlyWhenItIsWired() {
        // Given the drawer without an Edit groups action
        composeRule.setContent {
            FacetLauncherTheme { AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {})) }
        }

        // When opening the overflow menu
        composeRule.onNodeWithTag("drawer_search_overflow").performClick()

        // Then there is no Edit groups row
        composeRule.onNodeWithTag("drawer_search_overflow_edit_groups").assertDoesNotExist()
    }

    @Test
    fun overflowMenuEditGroupsRowOpensEditGroups() {
        // Given the drawer with Edit groups wired
        var opened = false
        composeRule.setContent {
            FacetLauncherTheme {
                AppDrawerScreen(apps = apps.toImmutableList(), actions = DrawerItemActions(onAppClick = {}), searchBar = DrawerSearchBarConfig(onEditGroups = { opened = true }))
            }
        }

        // When opening the menu and tapping Edit groups
        composeRule.onNodeWithTag("drawer_search_overflow").performClick()
        composeRule.onNodeWithTag("drawer_search_overflow_edit_groups").performClick()

        // Then it opens, and the menu closed
        assertEquals(true, opened)
        composeRule.onNodeWithTag("drawer_search_overflow_edit_groups").assertDoesNotExist()
    }
}
