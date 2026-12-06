package com.facetlauncher.app.domain

import com.facetlauncher.app.data.CalendarPermissionRepository
import com.facetlauncher.app.data.CalendarRepository
import com.facetlauncher.app.data.NotificationAccessRepository
import com.facetlauncher.app.data.NotificationBadgeRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.LaunchHistoryRepository
import com.facetlauncher.app.data.MediaSessionRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.WidgetPlacementRepository
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.CalendarDisplayOptions
import com.facetlauncher.app.data.model.CalendarEvent
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.data.model.MediaPlayerState
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.data.model.PlacedItem
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import com.facetlauncher.app.data.model.notificationsFor
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.placementTarget

data class HomeScreenState(
    val settings: LauncherSettings,
    val dockApps: List<PlacedItem>,
    val appListItems: List<PlacedItem>,
    /** The active facet's real Favorites contents, resolved unconditionally — independent of
     *  [appListItems], which only holds Favorites when the active list mode actually is
     *  `FAVORITES`. Lets [com.facetlauncher.app.ui.components.AppContextMenu]'s Add/Remove
     *  Favorites row resolve instantly from already-live state instead of a fresh repository
     *  read on every long-press, regardless of which mode Home is currently showing. */
    val favoriteItems: List<PlacedItem>,
    /** Where the active facet's Favorites sit on the grid layout, once moved there. */
    val favoriteCells: SavedGridCells = SavedGridCells(),
    val facets: List<Facet>,
    /** Upcoming events (midnight today to noon tomorrow) for the active facet's effective calendar settings — empty when ungranted or none selected. */
    val calendarEvents: List<CalendarEvent>,
    /** The active facet's effective calendar indicator / item-count settings. */
    val calendarDisplay: CalendarDisplayOptions = CalendarDisplayOptions(),
    /** F13 — notification count per package, empty unless both the "Notification badges" setting is on and access is granted. */
    val badgeCounts: Map<String, Int>,
    /** The clock's next-alarm/battery accessory row state — see `ui/home/clock/ClockAccessoryRow.kt`. */
    val clockAccessories: ClockAccessoryState,
    /** The active media session — `null` unless "Show media player in home screen" is on, access is granted, and a session is playing or paused. */
    val mediaPlayer: MediaPlayerState?,
)

/**
 * Combines [SettingsRepository], [ObservePlacedItemsUseCase], [LaunchHistoryRepository]
 * (scoped to the active facet's [ListContentMode]), [CalendarRepository], and [FacetRepository]
 * into the Home screen's state — spans more than one repository, so it's a UseCase rather than
 * being called directly from [com.facetlauncher.app.ui.home.HomeViewModel].
 */
@ViewModelScoped
class ObserveHomeScreenStateUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val observePlacedItems: ObservePlacedItemsUseCase,
    private val facetRepository: FacetRepository,
    private val launchHistoryRepository: LaunchHistoryRepository,
    private val calendarPermissionRepository: CalendarPermissionRepository,
    private val calendarRepository: CalendarRepository,
    private val notificationBadgeRepository: NotificationBadgeRepository,
    private val notificationAccessRepository: NotificationAccessRepository,
    private val observeClockAccessories: ObserveClockAccessoriesUseCase,
    private val mediaSessionRepository: MediaSessionRepository,
    private val widgetPlacementRepository: WidgetPlacementRepository,
    // Defaulted so tests that don't cover hidden apps needn't build one; Hilt always supplies it.
    private val hiddenAppRepository: HiddenAppRepository? = null,
) {
    // Home calls refresh() on resume: READ_CALENDAR has no grant-change callback, and Recents/Most used change while you're in other apps.
    private val refreshTrigger = MutableSharedFlow<Unit>(replay = 1).apply { tryEmit(Unit) }

    fun refresh() {
        refreshTrigger.tryEmit(Unit)
    }

    private fun observeCalendarEventsAndDisplay(activeFacet: Flow<Facet?>): Flow<Pair<List<CalendarEvent>, CalendarDisplayOptions>> {
        val calendarDisplay = combine(activeFacet, settingsRepository.settings) { facet, settings ->
            resolveFacetStyle(facet, settings).calendarDisplay
        }.distinctUntilChanged()
        val calendarEvents = combine(activeFacet, settingsRepository.settings, refreshTrigger) { facet, settings, _ ->
            facet to settings
        }.flatMapLatest { (facet, settings) -> observeCalendarEvents(facet, settings) }
        return combine(calendarEvents, calendarDisplay) { events, display -> events to display }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<HomeScreenState> {
        val activeFacet = combine(settingsRepository.settings, facetRepository.observeFacets()) { settings, facets ->
            facets.find { it.id == settings.activeFacetId }
        }

        val hidden = activeFacet.map { it?.id }.distinctUntilChanged().flatMapLatest { id -> observeHidden(id) }

        val appListItems = combine(activeFacet, refreshTrigger, hidden) { facet, _, hiddenKeys -> facet to hiddenKeys }
            .flatMapLatest { (facet, hiddenKeys) -> observeAppListItems(facet, hiddenKeys) }

        val dockApps = activeFacet.flatMapLatest { facet ->
            facet?.let { observePlacedItems.shownItems(it.placementTarget(PlacementList.DOCK)) } ?: flowOf(emptyList())
        }

        // Unconditional — unlike appListItems, which only resolves Favorites when the active list
        // mode actually is FAVORITES. Paired with dockApps below purely to stay within combine()'s
        // supported arity (see badgeCountsAndAccessories' own comment further down).
        val favoriteItems = activeFacet.flatMapLatest { facet ->
            facet?.let { observePlacedItems.shownItems(it.placementTarget(PlacementList.FAVORITES)) } ?: flowOf(emptyList())
        }
        val favoriteCells = activeFacet.flatMapLatest { facet ->
            facet?.let { observePlacedItems.gridCells(it.placementTarget(PlacementList.FAVORITES)) } ?: flowOf(SavedGridCells())
        }
        val dockAndFavoriteItems = combine(dockApps, favoriteItems, favoriteCells) { dock, favorites, cells -> Triple(dock, favorites, cells) }

        val eventsAndDisplay = observeCalendarEventsAndDisplay(activeFacet)

        // Gated only on the grant here; each facet's own switch is applied by the Home state builder, previews included.
        val badgeCounts = combine(settingsRepository.settings, notificationBadgeRepository.badgeCounts) { _, counts ->
            if (notificationAccessRepository.isGranted()) counts else emptyMap()
        }

        // Paired with badgeCounts (rather than added as a 7th argument below) purely to stay
        // within the combine() overload's supported arity — unrelated to badgeCounts otherwise.
        // The activity items are read only while some facet's clock shows them; refreshTrigger re-checks the access on resume.
        val extraDemand = observeExtraDemand()
        val badgeCountsAndAccessories = combine(badgeCounts, observeClockAccessories(extraDemand)) { badges, accessories -> badges to accessories }

        // Only subscribes to the framework while something shows the track and access is granted: a facet's media row,
        // or a Now playing widget, which needs no setting. refreshTrigger re-evaluates the grant on resume.
        val anythingShowsPlayer = combine(
            settingsRepository.settings, facetRepository.observeFacets(), widgetPlacementRepository.observeAll(),
        ) { settings, facets, hubWidgets ->
            facets.ifEmpty { listOf(null) }.any { notificationsFor(it, settings).showMediaPlayer } ||
                facets.any { facet -> facet.clockStack.any { it.nativeWidgetType == NativeWidgetType.NOW_PLAYING } } ||
                hubWidgets.any { it.nativeWidgetType == NativeWidgetType.NOW_PLAYING }
        }.distinctUntilChanged()
        val mediaPlayer = combine(anythingShowsPlayer, refreshTrigger) { shown, _ -> shown }.flatMapLatest { shown ->
            if (shown && notificationAccessRepository.isGranted()) mediaSessionRepository.observe() else flowOf(null)
        }

        return combine(
            settingsRepository.settings,
            dockAndFavoriteItems,
            appListItems,
            facetRepository.observeFacets(),
            eventsAndDisplay,
            badgeCountsAndAccessories,
            mediaPlayer,
        ) { settings, (dockApps, favoriteItems, favoriteCells), items, facets, (events, display), (badges, accessories), media ->
            HomeScreenState(
                settings = settings,
                dockApps = dockApps,
                appListItems = items,
                favoriteItems = favoriteItems,
                favoriteCells = favoriteCells,
                facets = facets,
                calendarEvents = events,
                calendarDisplay = display,
                badgeCounts = badges,
                clockAccessories = accessories,
                mediaPlayer = media,
            )
        }
    }

    /** The activity items are read only while a facet's clock or a placed widget shows them; [refreshTrigger] re-checks the access on resume. */
    private fun observeExtraDemand(): Flow<ExtraAccessoryDemand> =
        combine(settingsRepository.settings, facetRepository.observeFacets(), widgetPlacementRepository.observeAll(), refreshTrigger) { settings, facets, hubWidgets, _ ->
            val clocks = facets.ifEmpty { listOf(null) }.map { effectiveClockConfig(it, settings) }
            val placed = facets.flatMap { facet -> facet.clockStack.mapNotNull { it.nativeWidgetType } } + hubWidgets.mapNotNull { it.nativeWidgetType }
            ExtraAccessoryDemand(
                steps = clocks.any { it.showSteps } || placed.any { it.readsSteps() },
                usage = clocks.any { it.showScreenTime || it.showUnlocks } || placed.any { it.readsUsage() },
                water = clocks.any { it.showWater } || placed.any { it.readsWater() },
            )
        }

    private fun observeHidden(facetId: Long?): Flow<Set<String>> =
        if (facetId == null) flowOf(emptySet()) else hiddenAppRepository?.observe(facetId) ?: flowOf(emptySet())

    private fun observeAppListItems(facet: Facet?, hidden: Set<String>): Flow<List<PlacedItem>> {
        if (facet == null) return flowOf(emptyList())
        val mode = facet.listContentMode
        val appsToShowCount = facet.appsToShowCount
        return when {
            mode == ListContentMode.FAVORITES -> observePlacedItems.shownItems(facet.placementTarget(PlacementList.FAVORITES))
            mode == ListContentMode.RECENTS -> flow { emit(launchHistoryRepository.getRecentApps(appsToShowCount, hidden).map { PlacedItem.SingleApp(it) }) }
            else -> flow { emit(launchHistoryRepository.getMostUsedApps(appsToShowCount, hidden).map { PlacedItem.SingleApp(it) }) }
        }
    }

    private fun observeCalendarEvents(facet: Facet?, settings: LauncherSettings): Flow<List<CalendarEvent>> {
        if (!calendarPermissionRepository.isGranted()) return flowOf(emptyList())
        val calendar = effectiveClockConfig(facet, settings).calendar
        return flow { emit(calendarRepository.getUpcomingEvents(calendar.calendarIds, calendar.showAllDay)) }
    }
}
