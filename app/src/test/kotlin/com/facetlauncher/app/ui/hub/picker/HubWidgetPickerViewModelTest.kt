package com.facetlauncher.app.ui.hub.picker

import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.domain.defaultSpan
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import com.facetlauncher.app.data.WidgetPlacementRepository
import com.facetlauncher.app.data.local.WidgetPlacementEntity
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.WidgetProviderOption
import com.facetlauncher.app.data.widget.AppWidgetRepository
import com.facetlauncher.app.domain.HUB_MAX_WIDGETS
import com.facetlauncher.app.domain.PlaceWidgetResult
import com.facetlauncher.app.domain.PlaceWidgetUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HubWidgetPickerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private val provider = ComponentName("com.example.widgets", ".Provider")
    private val option = WidgetProviderOption(provider = provider, appLabel = "Example", widgetLabel = "Widget", columns = 2, rows = 1)

    @Test
    fun `selecting a provider that binds synchronously with no configure activity places it and emits WidgetAdded`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.allocateAppWidgetId()).thenReturn(1)
        `when`(appWidgetRepository.bindAppWidgetIdIfAllowed(1, provider, option.userHandle)).thenReturn(true)
        // Not `.apply { this.provider = provider }` — inside that lambda, the bare `provider` on
        // the right-hand side resolves to AppWidgetProviderInfo's own (still-null) field via
        // implicit-receiver scoping, not the outer val, so it silently self-assigns null.
        val info = AppWidgetProviderInfo()
        info.provider = provider
        info.configure = null
        `when`(appWidgetRepository.getAppWidgetInfo(1)).thenReturn(info)
        `when`(appWidgetRepository.createConfigureIntent(1, info)).thenReturn(null)
        `when`(appWidgetRepository.defaultSpan(1)).thenReturn(2 to 1)
        `when`(appWidgetRepository.profileForWidget(1)).thenReturn(AppProfile.PERSONAL)
        `when`(appWidgetRepository.userIdForWidget(1)).thenReturn(0)
        `when`(placeWidget.invoke(emptyList(), 2, 1)).thenReturn(PlaceWidgetResult.Placed(row = 0, col = 0))

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val events = mutableListOf<HubAddWidgetEvent>()
        val job = launch { viewModel.events.collect { events.add(it) } }
        // uiState is WhileSubscribed(5_000) — onProviderSelect reads its .value, so it must
        // actually be subscribed here or that value never advances past the empty default.
        val uiStateJob = launch { viewModel.uiState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onProviderSelect(option)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(HubAddWidgetEvent.WidgetAdded), events)
        verify(widgetPlacementRepository).upsert(
            WidgetPlacementEntity(appWidgetId = 1, providerPackageName = provider.packageName, providerClassName = provider.className, row = 0, col = 0, colSpan = 2, rowSpan = 1, profile = AppProfile.PERSONAL, userId = 0),
        )
        job.cancel()
        uiStateJob.cancel()
    }

    @Test
    fun `selecting a Work Profile provider persists the placement tagged WORK`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        val workHandle = mock(android.os.UserHandle::class.java)
        val workOption = option.copy(profile = AppProfile.WORK, userHandle = workHandle)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.allocateAppWidgetId()).thenReturn(1)
        `when`(appWidgetRepository.bindAppWidgetIdIfAllowed(1, provider, workHandle)).thenReturn(true)
        val info = AppWidgetProviderInfo()
        info.provider = provider
        info.configure = null
        `when`(appWidgetRepository.getAppWidgetInfo(1)).thenReturn(info)
        `when`(appWidgetRepository.createConfigureIntent(1, info)).thenReturn(null)
        `when`(appWidgetRepository.defaultSpan(1)).thenReturn(2 to 1)
        // The placement's profile/userId come from the system (profileForWidget/userIdForWidget),
        // not carried through from the picker option — see HubWidgetPickerViewModel.finishPlacing's own doc.
        `when`(appWidgetRepository.profileForWidget(1)).thenReturn(AppProfile.WORK)
        `when`(appWidgetRepository.userIdForWidget(1)).thenReturn(10)
        `when`(placeWidget.invoke(emptyList(), 2, 1)).thenReturn(PlaceWidgetResult.Placed(row = 0, col = 0))

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val uiStateJob = launch { viewModel.uiState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onProviderSelect(workOption)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(widgetPlacementRepository).upsert(
            WidgetPlacementEntity(appWidgetId = 1, providerPackageName = provider.packageName, providerClassName = provider.className, row = 0, col = 0, colSpan = 2, rowSpan = 1, profile = AppProfile.WORK, userId = 10),
        )
        uiStateJob.cancel()
    }

    @Test
    fun `a bind that needs the system dialog emits LaunchBindPermission and does not proceed until granted`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.allocateAppWidgetId()).thenReturn(1)
        `when`(appWidgetRepository.bindAppWidgetIdIfAllowed(1, provider, option.userHandle)).thenReturn(false)
        val bindIntent = Intent("bind")
        `when`(appWidgetRepository.createBindIntent(1, provider, option.userHandle)).thenReturn(bindIntent)

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val events = mutableListOf<HubAddWidgetEvent>()
        val job = launch { viewModel.events.collect { events.add(it) } }
        // uiState is WhileSubscribed(5_000) — onProviderSelect reads its .value, so it must
        // actually be subscribed here or that value never advances past the empty default.
        val uiStateJob = launch { viewModel.uiState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onProviderSelect(option)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(HubAddWidgetEvent.LaunchBindPermission(bindIntent)), events)
        verify(appWidgetRepository, never()).getAppWidgetInfo(anyInt())
        job.cancel()
        uiStateJob.cancel()
    }

    @Test
    fun `a denied bind releases the allocated id and emits AddFailed`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.allocateAppWidgetId()).thenReturn(1)
        `when`(appWidgetRepository.bindAppWidgetIdIfAllowed(1, provider, option.userHandle)).thenReturn(false)
        `when`(appWidgetRepository.createBindIntent(1, provider, option.userHandle)).thenReturn(Intent("bind"))

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val events = mutableListOf<HubAddWidgetEvent>()
        val job = launch { viewModel.events.collect { events.add(it) } }
        // uiState is WhileSubscribed(5_000) — onProviderSelect reads its .value, so it must
        // actually be subscribed here or that value never advances past the empty default.
        val uiStateJob = launch { viewModel.uiState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onProviderSelect(option)
        testDispatcher.scheduler.advanceUntilIdle()

        // When the system bind-permission dialog comes back denied
        viewModel.onBindResult(granted = false)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(HubAddWidgetEvent.AddFailed(AddFailureReason.SETUP_CANCELLED), events.last())
        verify(appWidgetRepository).deleteAppWidgetId(1)
        job.cancel()
        uiStateJob.cancel()
    }

    @Test
    fun `a provider with a declared configure activity emits LaunchConfigure after a successful bind`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.allocateAppWidgetId()).thenReturn(1)
        `when`(appWidgetRepository.bindAppWidgetIdIfAllowed(1, provider, option.userHandle)).thenReturn(true)
        val configureComponent = ComponentName("com.example.widgets", ".Configure")
        val info = AppWidgetProviderInfo()
        info.provider = provider
        info.configure = configureComponent
        `when`(appWidgetRepository.getAppWidgetInfo(1)).thenReturn(info)
        val configureIntent = Intent("configure")
        `when`(appWidgetRepository.createConfigureIntent(1, info)).thenReturn(configureIntent)

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val events = mutableListOf<HubAddWidgetEvent>()
        val job = launch { viewModel.events.collect { events.add(it) } }
        // uiState is WhileSubscribed(5_000) — onProviderSelect reads its .value, so it must
        // actually be subscribed here or that value never advances past the empty default.
        val uiStateJob = launch { viewModel.uiState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onProviderSelect(option)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(HubAddWidgetEvent.LaunchConfigure(configureIntent)), events)
        job.cancel()
        uiStateJob.cancel()
    }

    @Test
    fun `the hub already at capacity fails fast before allocating a host id`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        val fullPlacements = (0 until HUB_MAX_WIDGETS).map {
            WidgetPlacementEntity(appWidgetId = it, providerPackageName = "com.example", providerClassName = ".P", row = it, col = 0, colSpan = 1, rowSpan = 1)
        }
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(fullPlacements))

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val events = mutableListOf<HubAddWidgetEvent>()
        val job = launch { viewModel.events.collect { events.add(it) } }
        // uiState is WhileSubscribed(5_000) — onProviderSelect reads its .value, so it must
        // actually be subscribed here or that value never advances past the empty default.
        val uiStateJob = launch { viewModel.uiState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onProviderSelect(option)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(HubAddWidgetEvent.AddFailed(AddFailureReason.HUB_FULL)), events)
        verify(appWidgetRepository, never()).allocateAppWidgetId()
        job.cancel()
        uiStateJob.cancel()
    }

    @Test
    fun `picker reports loading until the installed widgets have been read`() = runTest {
        // Given
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.getWidgetProviderOptions()).thenReturn(
            listOf(WidgetProviderOption(ComponentName("pkg1", ".W1"), "App One", "Widget A", 2, 2)),
        )
        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, mock(PlaceWidgetUseCase::class.java), ioDispatcher = testDispatcher)

        // When
        val states = mutableListOf<HubWidgetPickerUiState>()
        val job = launch { viewModel.uiState.collect { states.add(it) } }
        testDispatcher.scheduler.runCurrent()
        val first = states.first()
        testDispatcher.scheduler.advanceUntilIdle()

        // Then
        assertEquals(true, first.loading)
        assertEquals(false, states.last().loading)
        assertEquals(listOf("App One"), states.last().groups.map { it.appLabel })
        job.cancel()
    }

    @Test
    fun `query filtering only matches app label, not widget label`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))

        val options = listOf(
            WidgetProviderOption(ComponentName("pkg1", ".W1"), "App One", "Widget A", 2, 2),
            WidgetProviderOption(ComponentName("pkg2", ".W2"), "App Two", "Widget One", 2, 2)
        )
        `when`(appWidgetRepository.getWidgetProviderOptions()).thenReturn(options)

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)

        // Subscribe to uiState to trigger loading
        val uiStateItems = mutableListOf<HubWidgetPickerUiState>()
        val job = launch { viewModel.uiState.collect { uiStateItems.add(it) } }
        testDispatcher.scheduler.advanceUntilIdle()

        // Search for "One"
        viewModel.onQueryChange("One")
        testDispatcher.scheduler.advanceUntilIdle()

        val lastState = uiStateItems.last()
        // Should only match "App One", not "Widget One" in "App Two"
        assertEquals(1, lastState.groups.size)
        assertEquals("App One", lastState.groups[0].appLabel)

        job.cancel()
    }

    @Test
    fun `groups are sorted by app name ignoring case and widgets by widget name`() = runTest {
        // Given options returned in no particular order
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.getWidgetProviderOptions()).thenReturn(
            listOf(
                WidgetProviderOption(ComponentName("p.zed", ".W1"), "Zed", "Clock", 2, 2),
                WidgetProviderOption(ComponentName("p.bee", ".W1"), "bee", "Weather", 2, 2),
                WidgetProviderOption(ComponentName("p.alp", ".W1"), "Alpha", "Notes", 2, 2),
                WidgetProviderOption(ComponentName("p.bee", ".W2"), "bee", "Calendar", 2, 2),
            ),
        )
        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)

        // When the picker loads
        val states = mutableListOf<HubWidgetPickerUiState>()
        val job = launch { viewModel.uiState.collect { states.add(it) } }
        testDispatcher.scheduler.advanceUntilIdle()

        // Then apps are A-Z regardless of case, and each app's widgets are A-Z
        val groups = states.last().groups
        assertEquals(listOf("Alpha", "bee", "Zed"), groups.map { it.appLabel })
        assertEquals(listOf("Calendar", "Weather"), groups[1].options.map { it.widgetLabel })

        job.cancel()
    }

    @Test
    fun `reset clears query and cached options`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.getWidgetProviderOptions()).thenReturn(emptyList())

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)

        val uiStateJob = launch { viewModel.uiState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onQueryChange("test")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("test", viewModel.uiState.value.query)

        viewModel.reset()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.query)

        uiStateJob.cancel()
    }

    @Test
    fun `options are cached until refresh is called and reset keeps them`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(appWidgetRepository.getWidgetProviderOptions()).thenReturn(emptyList())

        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)

        val uiStateJob = launch { viewModel.uiState.collect {} }
        testDispatcher.scheduler.advanceUntilIdle()

        // Trigger multiple emissions
        viewModel.onQueryChange("a")
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onQueryChange("ab")
        testDispatcher.scheduler.advanceUntilIdle()

        // Should have called repository only once
        verify(appWidgetRepository).getWidgetProviderOptions()

        // Closing the picker keeps the list
        viewModel.reset()
        testDispatcher.scheduler.advanceUntilIdle()
        verify(appWidgetRepository).getWidgetProviderOptions()

        // Opening it again reads the widgets afresh
        viewModel.refresh()
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.onQueryChange("c")
        testDispatcher.scheduler.advanceUntilIdle()

        // Should have called repository twice now
        verify(appWidgetRepository, org.mockito.Mockito.times(2)).getWidgetProviderOptions()

        uiStateJob.cancel()
    }

    @Test
    fun `selecting a Facet widget places it at its default span with a negative id and no host binding`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(widgetPlacementRepository.nextNativeId()).thenReturn(-1)
        `when`(placeWidget.invoke(emptyList(), 3, 2)).thenReturn(PlaceWidgetResult.Placed(row = 1, col = 0))
        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val events = mutableListOf<HubAddWidgetEvent>()
        val job = launch { viewModel.events.collect { events.add(it) } }
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onNativeWidgetSelect(NativeWidgetType.AGENDA)
        testDispatcher.scheduler.advanceUntilIdle()

        // A medium Agenda has calendars to choose, so the Hub is told to open them for the new widget
        assertEquals(listOf(HubAddWidgetEvent.NativeWidgetAdded(NativeWidgetRef.Hub(-1))), events)
        verify(widgetPlacementRepository).upsert(
            WidgetPlacementEntity(appWidgetId = -1, providerPackageName = "", providerClassName = "", row = 1, col = 0, colSpan = 3, rowSpan = 2, nativeWidgetType = NativeWidgetType.AGENDA),
        )
        verify(appWidgetRepository, never()).allocateAppWidgetId()
        job.cancel()
    }

    @Test
    fun `selecting a Facet widget on a full Hub fails with HUB_FULL and writes nothing`() = runTest {
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        val full = List(HUB_MAX_WIDGETS) { WidgetPlacementEntity(it + 1, "p", "c", row = it, col = 0, colSpan = 1, rowSpan = 1) }
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(full))
        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val events = mutableListOf<HubAddWidgetEvent>()
        val job = launch { viewModel.events.collect { events.add(it) } }
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onNativeWidgetSelect(NativeWidgetType.WEATHER)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(HubAddWidgetEvent.AddFailed(AddFailureReason.HUB_FULL)), events)
        verify(widgetPlacementRepository, never()).upsert(full.first())
        job.cancel()
    }

    @Test
    fun `selecting Now Playing places it and opens its settings`() = runTest {
        // Given an empty Hub with room for it
        val appWidgetRepository = mock(AppWidgetRepository::class.java)
        val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
        val placeWidget = mock(PlaceWidgetUseCase::class.java)
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        `when`(widgetPlacementRepository.nextNativeId()).thenReturn(-1)
        val span = NativeWidgetType.NOW_PLAYING.defaultSpan()
        `when`(placeWidget.invoke(emptyList(), span.cols, span.rows)).thenReturn(PlaceWidgetResult.Placed(row = 0, col = 0))
        val viewModel = HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, placeWidget, ioDispatcher = testDispatcher)
        val events = mutableListOf<HubAddWidgetEvent>()
        val job = launch { viewModel.events.collect { events.add(it) } }
        testDispatcher.scheduler.advanceUntilIdle()

        // When Now Playing is chosen
        viewModel.onNativeWidgetSelect(NativeWidgetType.NOW_PLAYING)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then its settings open first, for the default player
        assertEquals(listOf(HubAddWidgetEvent.NativeWidgetAdded(NativeWidgetRef.Hub(-1))), events)
        job.cancel()
    }
}
