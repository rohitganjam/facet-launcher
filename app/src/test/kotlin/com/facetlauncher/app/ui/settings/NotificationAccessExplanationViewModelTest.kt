package com.facetlauncher.app.ui.settings

import com.facetlauncher.app.data.NotificationAccessRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationAccessExplanationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val access = mock(NotificationAccessRepository::class.java)

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `initial state reflects the current grant`() = runTest {
        `when`(access.isGranted()).thenReturn(true)

        assertEquals(true, NotificationAccessExplanationViewModel(access).isGranted.value)
    }

    @Test
    fun `refresh picks up a grant made in system settings`() = runTest {
        `when`(access.isGranted()).thenReturn(false)
        val viewModel = NotificationAccessExplanationViewModel(access)

        `when`(access.isGranted()).thenReturn(true)
        viewModel.refresh()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(true, viewModel.isGranted.value)
    }
}
