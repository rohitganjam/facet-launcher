package com.facetlauncher.app.ui.settings

import android.app.WallpaperManager
import android.content.pm.LauncherApps
import android.os.UserManager
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.DefaultAppRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.WallpaperRepository
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.model.AppListLayout
import com.facetlauncher.app.data.model.AppListVerticalAlignment
import com.facetlauncher.app.data.model.AppRowPosition
import com.facetlauncher.app.data.model.landscape
import com.facetlauncher.app.domain.CopyFacetSettingsUseCase
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.ObservePlacedItemsUseCase
import com.facetlauncher.app.domain.SelectPreviewAppsUseCase
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OrientationAlignmentScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var facetRepository: FacetRepository

    /** The screen over a freshly-added facet in a real in-memory database. */
    private fun setContent(onOpenAppsList: () -> Unit = {}) {
        composeRule.setContent {
            val context = LocalContext.current
            val viewModel = remember {
                val settingsRepository = SettingsRepository(
                    PreferenceDataStoreFactory.create(
                        produceFile = { File(context.cacheDir, "orientation-alignment-test-${System.nanoTime()}.preferences_pb") },
                    ),
                )
                val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
                val appRepository = AppRepository(context.getSystemService(LauncherApps::class.java), context.getSystemService(UserManager::class.java), context)
                facetRepository = FacetRepository(database.facetDao(), database.clockStackItemDao())
                val facetId = runBlocking { facetRepository.addFacet().id }
                val folderRepository = FolderRepository(database.folderDao(), appRepository)
                val placementRepository = PlacementRepository(database.appPlacementDao(), database.folderPlacementDao())
                HomeAppsListSettingsViewModel(
                    SavedStateHandle(mapOf("facetId" to facetId)),
                    settingsRepository,
                    facetRepository,
                    placementRepository,
                    ObservePlacedItemsUseCase(placementRepository, folderRepository, appRepository),
                    WallpaperRepository(WallpaperManager.getInstance(context)),
                    DefaultAppRepository(context),
                    GetInstalledAppsUseCase(appRepository),
                    SelectPreviewAppsUseCase(),
                    CopyFacetSettingsUseCase(placementRepository, facetRepository),
                )
            }
            FacetLauncherTheme {
                OrientationAlignmentScreen(onBack = {}, onOpenAppsList = onOpenAppsList, viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()
    }

    private fun facet() = runBlocking { facetRepository.observeFacets().first().single() }

    private fun scrollTo(tag: String) = composeRule.onNodeWithTag("orientation_alignment_screen").performScrollToNode(hasTestTag(tag))

    private fun choose(row: String, option: String) {
        scrollTo(row)
        composeRule.onNodeWithTag(row).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("${row}_option_$option").performClick()
    }

    private fun waitFor(condition: () -> Boolean) = composeRule.waitUntil(timeoutMillis = 3_000) { condition() }

    private fun isShown(tag: String) = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theAppsListLinkNamesTheLayoutAndOpensAppsList() {
        var opened = false
        setContent(onOpenAppsList = { opened = true })

        composeRule.onNodeWithTag("orientation_apps_list_link").assertTextContains("Layout: Single column")
        composeRule.onNodeWithTag("orientation_apps_list_link").performClick()

        assertEquals(true, opened)
    }

    @Test
    fun portraitRowsChangeTheFacetsValues() {
        setContent()

        choose("appearance_app_row_position_row", "RIGHT")
        waitFor { facet().appRowPosition == AppRowPosition.RIGHT }
        choose("appearance_app_list_vertical_alignment_row", "TOP")

        waitFor { facet().appListVerticalAlignment == AppListVerticalAlignment.TOP }
    }

    @Test
    fun landscapeRowsWriteTheLandscapeSettingAndLeavePortraitAlone() {
        setContent()

        choose("appearance_landscape_app_row_position_row", "CENTER")
        waitFor { facet().landscape.appRowPosition == AppRowPosition.CENTER }
        choose("appearance_landscape_app_list_vertical_alignment_row", "TOP")
        waitFor { facet().landscape.appListVerticalAlignment == AppListVerticalAlignment.TOP }

        assertEquals(AppRowPosition.LEFT, facet().appRowPosition)
        assertEquals(AppListVerticalAlignment.BOTTOM, facet().appListVerticalAlignment)
    }

    @Test
    fun choosingSameAsPortraitClearsTheLandscapeSetting() {
        setContent()
        runBlocking { facetRepository.updateLandscape(facet().id) { it.copy(appRowPosition = AppRowPosition.RIGHT) } }
        scrollTo("appearance_landscape_app_row_position_row")
        waitFor {
            composeRule.onAllNodes(hasTestTag("appearance_landscape_app_row_position_row") and hasText("Right", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }

        choose("appearance_landscape_app_row_position_row", "null")

        waitFor { facet().landscape.appRowPosition == null }
    }

    @Test
    fun turningLandscapeOffHidesItsRowsAndIsSavedOnTheFacet() {
        setContent()
        scrollTo("appearance_landscape_app_list_vertical_alignment_row")

        scrollTo("appearance_allow_landscape_row")
        composeRule.onNodeWithTag("appearance_allow_landscape_row").performClick()

        waitFor { !facet().allowLandscape }
        waitFor { !isShown("appearance_landscape_app_list_vertical_alignment_row") }
    }

    @Test
    fun theRowsFollowTheListLayout() {
        setContent()
        composeRule.onNodeWithTag("orientation_alignment_preview_card").assertIsDisplayed()

        // Two columns swap the horizontal row for column alignment
        runBlocking { facetRepository.setAppListLayout(facet().id, AppListLayout.TWO_COLUMN) }
        waitFor { isShown("appearance_app_list_column_alignment_row") }
        composeRule.onNodeWithTag("appearance_app_row_position_row").assertDoesNotExist()

        // A grid has only the list position
        runBlocking { facetRepository.setAppListLayout(facet().id, AppListLayout.GRID) }
        waitFor { !isShown("appearance_app_list_column_alignment_row") }
        composeRule.onNodeWithTag("appearance_app_row_position_row").assertDoesNotExist()
        scrollTo("appearance_app_list_vertical_alignment_row")
    }
}
