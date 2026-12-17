package com.facetlauncher.app.ui.nativewidget

import com.facetlauncher.app.data.CalendarPermissionRepository
import com.facetlauncher.app.data.LocationRepository
import com.facetlauncher.app.data.NotificationAccessRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.StepsRepository
import com.facetlauncher.app.data.UsageRepository
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.WeatherLocationMode
import com.facetlauncher.app.domain.NativeWidgetOverrides
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import com.facetlauncher.app.domain.SetNoteUseCase
import org.mockito.Mockito.`when`

@OptIn(ExperimentalCoroutinesApi::class)
class NativeWidgetAccessViewModelTest {

    private val calendar = mock(CalendarPermissionRepository::class.java)
    private val location = mock(LocationRepository::class.java)

    private val notifications = mock(NotificationAccessRepository::class.java)
    private val steps = mock(StepsRepository::class.java)
    private val usage = mock(UsageRepository::class.java)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        `when`(notifications.isGranted()).thenReturn(true)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(mode: WeatherLocationMode, usageGranted: Boolean = true): NativeWidgetAccessViewModel {
        val settings = mock(SettingsRepository::class.java)
        `when`(settings.settings).thenReturn(flowOf(LauncherSettings(weatherLocationMode = mode)))
        `when`(usage.isGranted()).thenReturn(usageGranted)
        return NativeWidgetAccessViewModel(settings, calendar, location, notifications, steps, usage, NativeWidgetOverrides { flowOf(emptyMap()) }, mock(SetNoteUseCase::class.java))
    }

    @Test
    fun `missing calendar access is reported`() = runTest {
        // Given no calendar permission
        `when`(calendar.isGranted()).thenReturn(false)
        `when`(location.isPermissionGranted()).thenReturn(true)

        // Then the widgets are told the calendar is missing
        assertEquals(NativeWidgetAccess(calendarMissing = true), viewModel(WeatherLocationMode.CURRENT).access.first())
    }

    @Test
    fun `missing location access matters only while the weather follows the position`() = runTest {
        // Given no location permission
        `when`(calendar.isGranted()).thenReturn(true)
        `when`(location.isPermissionGranted()).thenReturn(false)

        // Then it is missing for current location, and not for a chosen city
        assertEquals(NativeWidgetAccess(locationMissing = true), viewModel(WeatherLocationMode.CURRENT).access.first())
        assertEquals(NativeWidgetAccess(), viewModel(WeatherLocationMode.CITY).access.first())
    }

    @Test
    fun `missing notification access is reported`() = runTest {
        // Given calendar and location allowed, but no notification access
        `when`(calendar.isGranted()).thenReturn(true)
        `when`(location.isPermissionGranted()).thenReturn(true)
        `when`(notifications.isGranted()).thenReturn(false)

        // Then the widgets are told notification access is missing
        assertEquals(NativeWidgetAccess(notificationsMissing = true), viewModel(WeatherLocationMode.CURRENT).access.first())
    }

    @Test
    fun `missing step permission is reported only when the phone has a step counter`() = runTest {
        // Given everything else allowed and no activity recognition permission
        `when`(calendar.isGranted()).thenReturn(true)
        `when`(location.isPermissionGranted()).thenReturn(true)
        `when`(steps.isGranted()).thenReturn(false)

        // Then it is missing with a counter and not without one
        `when`(steps.isAvailable()).thenReturn(true)
        assertEquals(NativeWidgetAccess(stepsMissing = true), viewModel(WeatherLocationMode.CURRENT).access.first())
        `when`(steps.isAvailable()).thenReturn(false)
        assertEquals(NativeWidgetAccess(), viewModel(WeatherLocationMode.CURRENT).access.first())
    }

    @Test
    fun `missing usage access is reported`() = runTest {
        // Given calendar and location allowed, but no usage access
        `when`(calendar.isGranted()).thenReturn(true)
        `when`(location.isPermissionGranted()).thenReturn(true)

        // Then the widgets are told usage access is missing
        assertEquals(NativeWidgetAccess(usageMissing = true), viewModel(WeatherLocationMode.CURRENT, usageGranted = false).access.first())
    }
}
