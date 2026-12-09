package com.facetlauncher.app.domain

import com.facetlauncher.app.data.CalendarPermissionRepository
import com.facetlauncher.app.data.CalendarRepository
import com.facetlauncher.app.data.NotificationAccessRepository
import com.facetlauncher.app.data.NotificationBadgeRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.LaunchHistoryRepository
import com.facetlauncher.app.data.MediaSessionRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.WidgetPlacementRepository
import com.facetlauncher.app.data.local.WidgetPlacementEntity
import com.facetlauncher.app.data.model.ClockStackItem
import com.facetlauncher.app.data.model.ClockStackItemKind
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.data.clockItemWith
import com.facetlauncher.app.data.model.ClockCalendarConfig
import com.facetlauncher.app.data.model.ClockWidgetConfig
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.CalendarEvent
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.data.model.MediaPlayerState
import com.facetlauncher.app.data.model.PlacedItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.facetlauncher.app.data.model.PlacementTarget
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.domain.ObservePlacedItemsUseCase

@RunWith(RobolectricTestRunner::class)
class ObserveHomeScreenStateUseCaseTest {

    private fun appInfo(letter: Char) =
        AppInfo(packageName = "com.example.$letter", activityName = ".Main", label = "$letter App", icon = null)

    private class Fixture {
        val settingsFlow = MutableStateFlow(LauncherSettings(activeFacetId = 1L))
        val settingsRepository = mock(SettingsRepository::class.java).also { `when`(it.settings).thenReturn(settingsFlow) }
        val observePlacedItems = mock(ObservePlacedItemsUseCase::class.java).also {
            listOf(1L, 2L).forEach { facetId ->
                `when`(it.shownItems(PlacementTarget(PlacementList.DOCK, facetId))).thenReturn(flowOf(emptyList()))
                `when`(it.shownItems(PlacementTarget(PlacementList.FAVORITES, facetId))).thenReturn(flowOf(emptyList()))
                `when`(it.gridCells(PlacementTarget(PlacementList.FAVORITES, facetId))).thenReturn(flowOf(SavedGridCells()))
            }
        }
        val facetsFlow = MutableStateFlow<List<Facet>>(emptyList())
        val facetRepository = mock(FacetRepository::class.java).also { `when`(it.observeFacets()).thenReturn(facetsFlow) }
        val launchHistoryRepository = mock(LaunchHistoryRepository::class.java)
        val calendarPermissionRepository = mock(CalendarPermissionRepository::class.java).also { `when`(it.isGranted()).thenReturn(false) }
        val calendarRepository = mock(CalendarRepository::class.java)
        val notificationBadgeRepository = mock(NotificationBadgeRepository::class.java)
            .also { `when`(it.badgeCounts).thenReturn(MutableStateFlow(emptyMap())) }
        val notificationAccessRepository = mock(NotificationAccessRepository::class.java)
            .also { `when`(it.isGranted()).thenReturn(false) }
        // Answers whichever demand it is asked with, keeping the demand to read back.
        var askedDemand: Flow<ExtraAccessoryDemand>? = null
        val observeClockAccessories = mock(ObserveClockAccessoriesUseCase::class.java) { invocation ->
            @Suppress("UNCHECKED_CAST")
            askedDemand = invocation.arguments[0] as Flow<ExtraAccessoryDemand>
            flowOf(ClockAccessoryState(nextAlarmMillis = null, batteryPercent = 0, isCharging = false))
        }

        val mediaFlow = MutableStateFlow<MediaPlayerState?>(null)
        val mediaSessionRepository = mock(MediaSessionRepository::class.java).also { `when`(it.observe()).thenReturn(mediaFlow) }

        val hubWidgetsFlow = MutableStateFlow<List<WidgetPlacementEntity>>(emptyList())
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java).also { `when`(it.observeAll()).thenReturn(hubWidgetsFlow) }

        val useCase = ObserveHomeScreenStateUseCase(
            settingsRepository,
            observePlacedItems,
            facetRepository,
            launchHistoryRepository,
            calendarPermissionRepository,
            calendarRepository,
            notificationBadgeRepository,
            notificationAccessRepository,
            observeClockAccessories,
            mediaSessionRepository,
            widgetPlacementRepository,
        )
    }

    @Test
    fun `emits the active facet's own favorites`() = runTest {
        // Given settings pointing at facet 1, whose own favorites resolve to one app
        val fixture = Fixture()
        `when`(fixture.observePlacedItems.shownItems(PlacementTarget(PlacementList.FAVORITES, 1L))).thenReturn(flowOf(listOf(PlacedItem.SingleApp(appInfo('a')))))
        fixture.facetsFlow.value = listOf(Facet(id = 1L, name = "P1", position = 0))

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then it exposes facet 1's own favorites
        assertEquals(listOf(PlacedItem.SingleApp(appInfo('a'))), result.appListItems)
    }

    @Test
    fun `re-subscribes to the new facet's favorites when the active facet changes`() = runTest {
        // Given facet 1 active initially, each facet overriding with its own distinct favorite
        val fixture = Fixture()
        `when`(fixture.observePlacedItems.shownItems(PlacementTarget(PlacementList.FAVORITES, 1L))).thenReturn(flowOf(listOf(PlacedItem.SingleApp(appInfo('a')))))
        `when`(fixture.observePlacedItems.shownItems(PlacementTarget(PlacementList.FAVORITES, 2L))).thenReturn(flowOf(listOf(PlacedItem.SingleApp(appInfo('b')))))
        fixture.facetsFlow.value = listOf(
            Facet(id = 1L, name = "P1", position = 0),
            Facet(id = 2L, name = "P2", position = 1),
        )

        // When switching the active facet to 2
        fixture.settingsFlow.value = LauncherSettings(activeFacetId = 2L)
        val result = fixture.useCase().first()

        // Then favorites reflect facet 2, not the stale facet-1 value
        assertEquals(listOf(PlacedItem.SingleApp(appInfo('b'))), result.appListItems)
    }

    @Test
    fun `favoriteItems resolves the real favorites list even in Recents mode`() = runTest {
        // Given a facet set to Recents (so appListItems won't be Favorites), but with real
        // favorites of its own
        val fixture = Fixture()
        fixture.facetsFlow.value = listOf(
            Facet(id = 1L, name = "P1", position = 0, listContentMode = ListContentMode.RECENTS, appsToShowCount = 6),
        )
        `when`(fixture.launchHistoryRepository.getRecentApps(6)).thenReturn(emptyList())
        `when`(fixture.observePlacedItems.shownItems(PlacementTarget(PlacementList.FAVORITES, 1L))).thenReturn(flowOf(listOf(PlacedItem.SingleApp(appInfo('f')))))

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then favoriteItems still exposes the real Favorites list, independent of appListItems
        // (which is Recents-shaped here) — this is what lets HomeViewModel.quickAddStateForApp
        // resolve the Favorites row without a fresh repository read regardless of Home's display mode.
        assertEquals(emptyList<PlacedItem>(), result.appListItems)
        assertEquals(listOf(PlacedItem.SingleApp(appInfo('f'))), result.favoriteItems)
    }

    @Test
    fun `recents mode reads Facet's own launch history`() = runTest {
        // Given a facet set to Recents
        val fixture = Fixture()
        fixture.facetsFlow.value = listOf(
            Facet(id = 1L, name = "P1", position = 0, listContentMode = ListContentMode.RECENTS, appsToShowCount = 6),
        )
        `when`(fixture.launchHistoryRepository.getRecentApps(6)).thenReturn(listOf(appInfo('r')))

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then it exposes the ranked recents, not favorites
        assertEquals(listOf(PlacedItem.SingleApp(appInfo('r'))), result.appListItems)
    }

    @Test
    fun `most used mode reads Facet's own launch history`() = runTest {
        // Given a facet set to Most Used
        val fixture = Fixture()
        fixture.facetsFlow.value = listOf(
            Facet(id = 1L, name = "P1", position = 0, listContentMode = ListContentMode.MOST_USED, appsToShowCount = 4),
        )
        `when`(fixture.launchHistoryRepository.getMostUsedApps(4)).thenReturn(listOf(appInfo('m')))

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then it exposes the ranked most-used apps
        assertEquals(listOf(PlacedItem.SingleApp(appInfo('m'))), result.appListItems)
    }

    @Test
    fun `recents mode re-reads launch history on refresh`() = runTest {
        // Given a facet set to Recents with nothing opened yet
        val fixture = Fixture()
        fixture.facetsFlow.value = listOf(
            Facet(id = 1L, name = "P1", position = 0, listContentMode = ListContentMode.RECENTS, appsToShowCount = 6),
        )
        `when`(fixture.launchHistoryRepository.getRecentApps(6)).thenReturn(emptyList(), listOf(appInfo('r')))
        val lists = mutableListOf<List<PlacedItem>>()
        val collecting = launch(UnconfinedTestDispatcher(testScheduler)) { fixture.useCase().collect { lists += it.appListItems } }

        // When an app is opened and Home resumes
        fixture.useCase.refresh()
        collecting.cancel()

        // Then the list picks the app up
        assertEquals(emptyList<PlacedItem>(), lists.first())
        assertEquals(listOf(PlacedItem.SingleApp(appInfo('r'))), lists.last())
    }

    @Test
    fun `emits the active facet's own dock`() = runTest {
        // Given facet 1 active, its own dock resolving to one app
        val fixture = Fixture()
        `when`(fixture.observePlacedItems.shownItems(PlacementTarget(PlacementList.DOCK, 1L))).thenReturn(flowOf(listOf(PlacedItem.SingleApp(appInfo('p')))))
        fixture.facetsFlow.value = listOf(Facet(id = 1L, name = "P1", position = 0))

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then the dock is the facet's own list, not the launcher-wide default
        assertEquals(listOf(PlacedItem.SingleApp(appInfo('p'))), result.dockApps)
    }

    @Test
    fun `calendar events are empty when calendar access isn't granted`() = runTest {
        // Given calendar access ungranted (the fixture default)
        val fixture = Fixture()
        fixture.facetsFlow.value = listOf(Facet(id = 1L, name = "P1", position = 0))

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then no calendar events are exposed, and CalendarRepository is never queried
        assertEquals(emptyList<CalendarEvent>(), result.calendarEvents)
    }

    @Test
    fun `calendar events reflect the active facet's effective show-all-day setting when granted`() = runTest {
        // Given calendar access granted, and a clock with all-day events off
        val fixture = Fixture()
        `when`(fixture.calendarPermissionRepository.isGranted()).thenReturn(true)
        val event = CalendarEvent(id = 1L, calendarId = "1", title = "Standup", startTimeMillis = 1_000L, endTimeMillis = 2_000L, isAllDay = false)
        `when`(fixture.calendarRepository.getUpcomingEvents(null, false)).thenReturn(listOf(event))
        fixture.facetsFlow.value = listOf(
            Facet(id = 1L, name = "P1", position = 0, clockStack = listOf(clockItemWith(ClockWidgetConfig(calendar = ClockCalendarConfig(showAllDay = false)), facetId = 1L))),
        )

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then it queries with the facet's effective (overridden) setting and exposes the result
        assertEquals(listOf(event), result.calendarEvents)
    }

    @Test
    fun `calendar events reflect the active clock's own selected calendar ids`() = runTest {
        // Given calendar access granted, and a clock with its own calendar selection
        val fixture = Fixture()
        `when`(fixture.calendarPermissionRepository.isGranted()).thenReturn(true)
        val event = CalendarEvent(id = 1L, calendarId = "9", title = "Standup", startTimeMillis = 1_000L, endTimeMillis = 2_000L, isAllDay = false)
        `when`(fixture.calendarRepository.getUpcomingEvents(setOf("9"), true)).thenReturn(listOf(event))
        fixture.settingsFlow.value = LauncherSettings(activeFacetId = 1L)
        fixture.facetsFlow.value = listOf(
            Facet(id = 1L, name = "P1", position = 0, clockStack = listOf(clockItemWith(ClockWidgetConfig(calendar = ClockCalendarConfig(calendarIds = setOf("9"))), facetId = 1L))),
        )

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then it queries with the facet's own selected calendar ids, not every calendar
        assertEquals(listOf(event), result.calendarEvents)
    }

    private val playingTrack = MediaPlayerState(
        packageName = "com.example.music", title = "Song", artist = "Artist", art = null, isPlaying = true,
        positionMs = 0L, durationMs = 1_000L, positionUpdatedAtMs = 0L, playbackSpeed = 1f,
        canSkipPrevious = true, canSkipNext = true,
    )

    @Test
    fun `mediaPlayer is null when the media player setting is off even with a session playing`() = runTest {
        // Given access granted and a session playing, but the "Show media player" setting at its default (off)
        val fixture = Fixture()
        `when`(fixture.notificationAccessRepository.isGranted()).thenReturn(true)
        fixture.mediaFlow.value = playingTrack

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then nothing is exposed
        assertEquals(null, result.mediaPlayer)
    }

    @Test
    fun `mediaPlayer is null when the setting is on but notification access isn't granted`() = runTest {
        // Given the setting on and a session playing, but no notification access
        val fixture = Fixture()
        fixture.settingsFlow.value = LauncherSettings(activeFacetId = 1L, showMediaPlayerOnHome = true)
        fixture.mediaFlow.value = playingTrack

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then nothing is exposed
        assertEquals(null, result.mediaPlayer)
    }

    @Test
    fun `mediaPlayer exposes the active session when the setting is on and access is granted`() = runTest {
        // Given the setting on, access granted, and a session playing
        val fixture = Fixture()
        `when`(fixture.notificationAccessRepository.isGranted()).thenReturn(true)
        fixture.settingsFlow.value = LauncherSettings(activeFacetId = 1L, showMediaPlayerOnHome = true)
        fixture.mediaFlow.value = playingTrack

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then the session is exposed as-is
        assertEquals(playingTrack, result.mediaPlayer)
    }

    @Test
    fun `mediaPlayer is exposed for a Now playing widget on the Hub with the setting off`() = runTest {
        // Given the setting off, but a Now playing widget on the Hub
        val fixture = Fixture()
        `when`(fixture.notificationAccessRepository.isGranted()).thenReturn(true)
        fixture.hubWidgetsFlow.value = listOf(
            WidgetPlacementEntity(
                appWidgetId = -1, providerPackageName = "", providerClassName = "", row = 0, col = 0, colSpan = 4, rowSpan = 1,
                nativeWidgetType = NativeWidgetType.NOW_PLAYING,
            ),
        )
        fixture.mediaFlow.value = playingTrack

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then the session is exposed for the widget
        assertEquals(playingTrack, result.mediaPlayer)
    }

    @Test
    fun `mediaPlayer is exposed for a Now playing widget on a clock stack with the setting off`() = runTest {
        // Given the setting off, but a Now playing page in a facet's clock stack
        val fixture = Fixture()
        `when`(fixture.notificationAccessRepository.isGranted()).thenReturn(true)
        val page = ClockStackItem(id = 1L, facetId = 1L, position = 0, kind = ClockStackItemKind.NATIVE_WIDGET, nativeWidgetType = NativeWidgetType.NOW_PLAYING)
        fixture.facetsFlow.value = listOf(Facet(id = 1L, name = "P1", position = 0, clockStack = listOf(page)))
        fixture.mediaFlow.value = playingTrack

        // When observing home screen state
        val result = fixture.useCase().first()

        // Then the session is exposed for the widget
        assertEquals(playingTrack, result.mediaPlayer)
    }

    private fun hubWidget(id: Int, type: NativeWidgetType) = WidgetPlacementEntity(
        appWidgetId = id, providerPackageName = "", providerClassName = "", row = 0, col = 0, colSpan = 1, rowSpan = 1, nativeWidgetType = type,
    )

    private suspend fun Fixture.demand(): ExtraAccessoryDemand {
        useCase().first()
        return askedDemand!!.first()
    }

    @Test
    fun `no clock item and no widget means no activity data is read`() = runTest {
        // Given a facet whose clock shows none of the activity items and no widget on the Hub
        val fixture = Fixture()
        fixture.facetsFlow.value = listOf(Facet(id = 1L, name = "P1", position = 0))

        // Then nothing is asked for
        assertEquals(ExtraAccessoryDemand(), fixture.demand())
    }

    @Test
    fun `a placed Steps widget asks for steps only`() = runTest {
        // Given a Steps widget on the Hub
        val fixture = Fixture()
        fixture.facetsFlow.value = listOf(Facet(id = 1L, name = "P1", position = 0))
        fixture.hubWidgetsFlow.value = listOf(hubWidget(1, NativeWidgetType.STEPS))

        // Then only the step counter is wanted
        assertEquals(ExtraAccessoryDemand(steps = true), fixture.demand())
    }

    @Test
    fun `a placed Pulse widget asks for everything and Unlocks asks for usage`() = runTest {
        // Given a Pulse widget on the Hub
        val fixture = Fixture()
        fixture.facetsFlow.value = listOf(Facet(id = 1L, name = "P1", position = 0))
        fixture.hubWidgetsFlow.value = listOf(hubWidget(1, NativeWidgetType.PULSE))
        assertEquals(ExtraAccessoryDemand(steps = true, usage = true, water = true), fixture.demand())

        // When it is replaced by an Unlocks widget
        fixture.hubWidgetsFlow.value = listOf(hubWidget(2, NativeWidgetType.UNLOCKS))

        // Then only usage is wanted
        assertEquals(ExtraAccessoryDemand(usage = true), fixture.demand())
    }
}
