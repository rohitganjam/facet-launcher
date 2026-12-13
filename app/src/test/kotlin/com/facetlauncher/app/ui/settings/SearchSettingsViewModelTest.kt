package com.facetlauncher.app.ui.settings

import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.data.model.LauncherSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class SearchSettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val settingsRepository = mock(SettingsRepository::class.java)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        `when`(settingsRepository.settings).thenReturn(flowOf(LauncherSettings()))
    }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `changing what search covers saves it`() = runTest {
        val viewModel = SearchSettingsViewModel(settingsRepository)

        viewModel.change(DrawerSettingChange.SearchContacts(true))
        viewModel.change(DrawerSettingChange.SearchSettings(true))
        testDispatcher.scheduler.advanceUntilIdle()

        verify(settingsRepository).setSearchContactsEnabled(true)
        verify(settingsRepository).setSearchSettingsEnabled(true)
    }

    @Test
    fun `the Home button option saves`() = runTest {
        val viewModel = SearchSettingsViewModel(settingsRepository)

        viewModel.setHomeOpensSearch(true)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(settingsRepository).setHomeOpensSearch(true)
    }
}
