package com.facetlauncher.app.ui.onboarding

import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.domain.SelectPreviewAppsUseCase
import com.facetlauncher.app.data.model.HomeWallpaper
import com.facetlauncher.app.data.model.FacetLayoutPreset
import com.facetlauncher.app.data.WallpaperRepository
import com.facetlauncher.app.data.DefaultAppRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.SearchBarPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacementTarget
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.AppRepository
import kotlinx.coroutines.flow.flowOf
import com.facetlauncher.app.domain.ApplyFacetDefaultsUseCase
import com.facetlauncher.app.domain.FacetDefaultsScope
import com.facetlauncher.app.domain.ObservePlacedItemsUseCase

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class OnboardingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private val facetId = 5L
    private val favoritesTarget = PlacementTarget(PlacementList.FAVORITES, facetId)
    private val dockTarget = PlacementTarget(PlacementList.DOCK, facetId)

    private fun appInfo(name: String) = AppInfo("com.example.$name", ".Main", name, icon = null)

    private class Fixture(
        val favorites: MutableStateFlow<List<AppInfo>>,
        val dockApps: MutableStateFlow<List<AppInfo>>,
        val placementRepository: PlacementRepository,
        val settingsRepository: SettingsRepository,
        val viewModel: OnboardingViewModel,
        val applyFacetDefaults: ApplyFacetDefaultsUseCase,
        val facetRepository: FacetRepository,
    )

    private suspend fun fixture(
        favorites: List<AppInfo> = emptyList(),
        dockApps: List<AppInfo> = emptyList(),
        settings: LauncherSettings = LauncherSettings(),
        installedApps: List<AppInfo> = emptyList(),
    ): Fixture {
        val favoritesFlow = MutableStateFlow(favorites)
        val dockFlow = MutableStateFlow(dockApps)
        val placementRepository = mock(PlacementRepository::class.java)
        val observePlacedItems = mock(ObservePlacedItemsUseCase::class.java)
        `when`(observePlacedItems.apps(favoritesTarget)).thenReturn(favoritesFlow)
        `when`(observePlacedItems.apps(dockTarget)).thenReturn(dockFlow)
        val settingsRepository = mock(SettingsRepository::class.java)
        `when`(settingsRepository.settings).thenReturn(MutableStateFlow(settings.copy(activeFacetId = facetId)))
        val applyFacetDefaults = mock(ApplyFacetDefaultsUseCase::class.java)
        val appRepository = mock(AppRepository::class.java)
        `when`(appRepository.observeInstalledApps()).thenReturn(flowOf(installedApps))
        val facetRepository = mock(FacetRepository::class.java)
        val wallpaperRepository = mock(WallpaperRepository::class.java)
        `when`(wallpaperRepository.currentHomeWallpaper()).thenReturn(HomeWallpaper.Unavailable)
        val defaultAppRepository = mock(DefaultAppRepository::class.java)
        `when`(defaultAppRepository.getDefaultAppPackages()).thenReturn(emptyList())
        val viewModel = OnboardingViewModel(
            placementRepository,
            observePlacedItems,
            settingsRepository,
            applyFacetDefaults,
            facetRepository,
            wallpaperRepository,
            defaultAppRepository,
            SelectPreviewAppsUseCase(),
            appRepository,
        )
        testDispatcher.scheduler.advanceUntilIdle()
        return Fixture(favoritesFlow, dockFlow, placementRepository, settingsRepository, viewModel, applyFacetDefaults, facetRepository)
    }

    @Test
    fun `starts from the live favorites and dock`() = runTest {
        // Given an already-seeded dock and one existing favorite
        val browser = appInfo("browser")
        val messages = appInfo("messages")
        val f = fixture(favorites = listOf(messages), dockApps = listOf(browser))
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then the ui state reflects both live lists
        assertEquals(listOf(messages), f.viewModel.uiState.value.favoriteApps)
        assertEquals(listOf(browser), f.viewModel.uiState.value.dockApps)
    }

    @Test
    fun `finish applies the content defaults to the first facet only, then leaves`() = runTest {
        // Given the first facet is active
        val f = fixture()
        var left = false

        // When onboarding finishes
        f.viewModel.finish { left = true }
        testDispatcher.scheduler.advanceUntilIdle()

        // Then only its content mode and count are applied: its lists are its own, so the Dock is not reseeded
        verify(f.applyFacetDefaults).invoke(facetId, FacetDefaultsScope.APPS_LIST)
        verify(f.applyFacetDefaults, org.mockito.Mockito.never()).invoke(facetId, FacetDefaultsScope.DOCK)
        verify(f.applyFacetDefaults, org.mockito.Mockito.never()).invoke(facetId, FacetDefaultsScope.LOOK)
        assertEquals(true, left)
    }

    @Test
    fun `uiState names the first facet whose lists are being set up`() = runTest {
        val f = fixture()
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(facetId, f.viewModel.uiState.value.facetId)
    }

    @Test
    fun `uiState carries the installed apps for the drawer preview`() = runTest {
        val apps = listOf(appInfo("a"), appInfo("b"))
        val f = fixture(installedApps = apps)
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) { f.viewModel.uiState.collect {} }

        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(apps, f.viewModel.uiState.value.installedApps.toList())
        collector.cancel()
    }

    @Test
    fun `uiState reflects the current list content mode`() = runTest {
        // Given settings already set to Most used
        val f = fixture(settings = LauncherSettings(listContentMode = ListContentMode.MOST_USED))
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(ListContentMode.MOST_USED, f.viewModel.uiState.value.listContentMode)
    }

    @Test
    fun `setListContentMode delegates to the settings repository`() = runTest {
        val f = fixture()
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()

        f.viewModel.setListContentMode(ListContentMode.RECENTS)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(f.settingsRepository).setListContentMode(ListContentMode.RECENTS)
    }

    @Test
    fun `uiState reflects the current apps-to-show count`() = runTest {
        // Given settings already set to a non-default count
        val f = fixture(settings = LauncherSettings(appsToShowCount = 4))
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(4, f.viewModel.uiState.value.appsToShowCount)
    }

    @Test
    fun `setAppsToShowCount delegates to the settings repository`() = runTest {
        val f = fixture()
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()

        f.viewModel.setAppsToShowCount(4)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(f.settingsRepository).setAppsToShowCount(4)
    }

    @Test
    fun `uiState reflects the current drawer presentation`() = runTest {
        // Given settings already set to Grid (the default is List)
        val f = fixture(settings = LauncherSettings(drawerPresentation = DrawerPresentation.GRID))
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(DrawerPresentation.GRID, f.viewModel.uiState.value.drawerPresentation)
    }

    @Test
    fun `setDrawerPresentation delegates to the settings repository`() = runTest {
        val f = fixture()
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()

        f.viewModel.setDrawerPresentation(DrawerPresentation.GRID)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(f.settingsRepository).setDrawerPresentation(DrawerPresentation.GRID)
    }

    @Test
    fun `uiState reflects the current search settings`() = runTest {
        // Given search bar at the bottom with both search toggles already on (defaults: top, off, off)
        val f = fixture(
            settings = LauncherSettings(
                searchBarPosition = SearchBarPosition.BOTTOM,
                searchContactsEnabled = true,
                searchSettingsEnabled = true,
            ),
        )
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = f.viewModel.uiState.value
        assertEquals(SearchBarPosition.BOTTOM, state.searchBarPosition)
        assertEquals(true, state.searchContactsEnabled)
        assertEquals(true, state.searchSettingsEnabled)
    }

    @Test
    fun `search setters delegate to the settings repository`() = runTest {
        val f = fixture()
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()

        f.viewModel.setSearchBarPosition(SearchBarPosition.BOTTOM)
        f.viewModel.setSearchContactsEnabled(true)
        f.viewModel.setSearchSettingsEnabled(true)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(f.settingsRepository).setSearchBarPosition(SearchBarPosition.BOTTOM)
        verify(f.settingsRepository).setSearchContactsEnabled(true)
        verify(f.settingsRepository).setSearchSettingsEnabled(true)
    }

    @Test
    fun `reorderDockApps delegates to the dock repository`() = runTest {
        val apps = listOf(appInfo("a"), appInfo("b"))
        val f = fixture(dockApps = apps)
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()

        val reordered = apps.reversed()
        f.viewModel.reorderDockApps(reordered)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(f.placementRepository).reorderItems(dockTarget, reordered.map { PlacedItem.SingleApp(it) })
    }

    @Test
    fun `reorderFavorites writes the first facet's favorites`() = runTest {
        val apps = listOf(appInfo("a"), appInfo("b"))
        val f = fixture(favorites = apps)
        backgroundScope.launch { f.viewModel.uiState.collect {} }
        runCurrent()

        val reordered = apps.reversed()
        f.viewModel.reorderFavorites(reordered)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(f.placementRepository).reorderItems(favoritesTarget, reordered.map { PlacedItem.SingleApp(it) })
    }

    @Test
    fun `applyLayout arranges the first facet as chosen`() = runTest {
        val f = fixture()
        f.viewModel.selectLayout(FacetLayoutPreset.GRID)

        f.viewModel.applyLayout()
        // Moving the cards afterwards does not change what Next applied
        f.viewModel.selectLayout(FacetLayoutPreset.FOCUS)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(f.facetRepository).applyLayout(facetId, FacetLayoutPreset.GRID, com.facetlauncher.app.data.model.FacetNotifications())
    }

    @Test
    fun `finish applies a layout chosen but not yet applied`() = runTest {
        val f = fixture()
        f.viewModel.selectLayout(FacetLayoutPreset.CENTERED)

        f.viewModel.finish {}
        testDispatcher.scheduler.advanceUntilIdle()

        verify(f.facetRepository).applyLayout(facetId, FacetLayoutPreset.CENTERED, com.facetlauncher.app.data.model.FacetNotifications())
    }

    @Test
    fun `uiState carries the chosen layout and sample apps for its previews`() = runTest {
        val apps = listOf(appInfo("a"), appInfo("b"))
        val f = fixture(installedApps = apps)
        backgroundScope.launch { f.viewModel.uiState.collect {} }

        f.viewModel.selectLayout(FacetLayoutPreset.FOCUS)
        testDispatcher.scheduler.advanceUntilIdle()
        runCurrent()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(FacetLayoutPreset.FOCUS, f.viewModel.uiState.value.layout)
        assertEquals(apps, f.viewModel.uiState.value.layoutPreviewApps.toList())
    }
}
