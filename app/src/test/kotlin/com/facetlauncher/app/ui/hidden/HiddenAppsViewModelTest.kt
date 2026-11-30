package com.facetlauncher.app.ui.hidden

import androidx.lifecycle.SavedStateHandle
import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.LaunchHistoryRepository
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacementTarget
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.vaultKey
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.SortAppsForPickerUseCase
import com.facetlauncher.app.domain.ObservePlacedItemsUseCase
import com.facetlauncher.app.domain.UnhideAppUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HiddenAppsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun app(name: String) = AppInfo(packageName = "com.example.$name", activityName = ".Main", label = name, icon = null)

    private val chat = app("chat")
    private val maps = app("maps")

    /** In memory, so the test drives the view model without a database thread. */
    private class FakeHidden(initial: Map<Long, Set<String>>) : HiddenAppRepository(mock(com.facetlauncher.app.data.local.HiddenAppDao::class.java)) {
        val stored = MutableStateFlow(initial)
        override fun observeAll(): Flow<Map<Long, Set<String>>> = stored
        override fun observe(facetId: Long): Flow<Set<String>> = stored.map { it[facetId].orEmpty() }
        override suspend fun hide(facetId: Long, keys: Collection<String>) = stored.update { it + (facetId to (it[facetId].orEmpty() + keys)) }
        override suspend fun unhide(facetId: Long, key: String) = stored.update { it + (facetId to (it[facetId].orEmpty() - key)) }
    }

    private fun emptyPlacements(): ObservePlacedItemsUseCase = mock(ObservePlacedItemsUseCase::class.java).also {
        for (list in PlacementList.entries) `when`(it.items(PlacementTarget(list, 1L))).thenReturn(flowOf(emptyList()))
    }

    private fun TestScope.viewModel(hidden: FakeHidden, facetIdArgument: Long?): HiddenAppsViewModel {
        val facets = mock(FacetRepository::class.java)
        `when`(facets.observeFacets()).thenReturn(flowOf(listOf(Facet(id = 1, name = "Work", position = 0), Facet(id = 2, name = "Home", position = 1))))
        val settings = mock(SettingsRepository::class.java)
        `when`(settings.settings).thenReturn(flowOf(LauncherSettings(activeFacetId = 2)))
        val installed = mock(GetInstalledAppsUseCase::class.java)
        `when`(installed.observe()).thenReturn(flowOf(listOf(chat, maps)))
        val unhide = UnhideAppUseCase(hidden, mock(PlacementRepository::class.java), emptyPlacements())
        val viewModel = HiddenAppsViewModel(
            SavedStateHandle(facetIdArgument?.let { mapOf("facetId" to it) } ?: emptyMap()),
            facets, settings, hidden, installed,
            SortAppsForPickerUseCase(mock(LaunchHistoryRepository::class.java)), mock(AppRepository::class.java), unhide,
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    @Test
    fun `without an argument it shows the active facet's hidden apps`() = runTest(dispatcher) {
        // Given facet 1 hiding chat and the active facet 2 hiding maps
        val viewModel = viewModel(FakeHidden(mapOf(1L to setOf(chat.vaultKey), 2L to setOf(maps.vaultKey))), facetIdArgument = null)

        // Then facet 2's list shows
        assertEquals("Home", viewModel.uiState.value.facetName)
        assertEquals(listOf(maps), viewModel.uiState.value.apps)
    }

    @Test
    fun `ticking in the picker hides in the argument's facet, and unticking unhides`() = runTest(dispatcher) {
        // Given facet 1's screen with its picker open
        val hidden = FakeHidden(emptyMap())
        val viewModel = viewModel(hidden, facetIdArgument = 1L)
        viewModel.onAddApps()
        runCurrent()
        assertEquals(listOf(chat, maps), viewModel.uiState.value.pickerOthers)

        // When chat is ticked
        viewModel.onToggle(chat)
        runCurrent()
        // Then facet 1 hides it
        assertEquals(setOf(chat.vaultKey), hidden.stored.value[1L])
        assertEquals(listOf(chat), viewModel.uiState.value.apps)

        // When it is ticked off again
        viewModel.onToggle(chat)
        runCurrent()
        // Then it is shown again
        assertEquals(emptySet<String>(), hidden.stored.value[1L])
    }

    @Test
    fun `back closes the picker once, then leaves it to the screen`() = runTest(dispatcher) {
        val viewModel = viewModel(FakeHidden(emptyMap()), facetIdArgument = 1L)
        viewModel.onAddApps()
        runCurrent()

        assertTrue(viewModel.onBack())
        assertFalse(viewModel.onBack())
    }
}
