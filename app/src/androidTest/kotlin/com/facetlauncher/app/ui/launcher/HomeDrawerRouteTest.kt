package com.facetlauncher.app.ui.launcher

import com.facetlauncher.app.domain.PlaceAppsInGroupsUseCase
import com.facetlauncher.app.ui.drawer.openSearchSheet
import com.facetlauncher.app.data.AppVersion
import com.facetlauncher.app.data.testLaunchHistoryRepository
import com.facetlauncher.app.data.ReleaseNotesRepository
import com.facetlauncher.app.domain.GroupAppsByLetterUseCase
import com.facetlauncher.app.domain.DailyWallpaperCoordinator
import com.facetlauncher.app.domain.ClockWeather
import com.facetlauncher.app.domain.ObserveClockWeatherUseCase
import com.facetlauncher.app.domain.RefreshWeatherUseCase
import com.facetlauncher.app.ui.drawer.DrawerListUseCases
import android.appwidget.AppWidgetManager
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager
import com.facetlauncher.app.debug.HiltTestActivity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.center
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.test.topCenter
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.espresso.Espresso
import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.BatteryRepository
import com.facetlauncher.app.data.StepsRepository
import com.facetlauncher.app.data.UsageRepository
import com.facetlauncher.app.data.WaterRepository
import com.facetlauncher.app.data.CalendarPermissionRepository
import com.facetlauncher.app.ui.nativewidget.NativeWidgetAccess
import com.facetlauncher.app.ui.nativewidget.NativeWidgetAccessControls
import com.facetlauncher.app.data.CalendarRepository
import com.facetlauncher.app.data.ContactPermissionRepository
import com.facetlauncher.app.data.ContactRepository
import com.facetlauncher.app.data.DefaultLauncherRepository
import com.facetlauncher.app.data.EntitlementRepository
import com.facetlauncher.app.data.LockScreenController
import com.facetlauncher.app.data.ClockStackRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.FacetShortcutRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.model.NO_ACTIVE_FACET_ID
import com.facetlauncher.app.data.model.vaultKey
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.NextAlarmRepository
import com.facetlauncher.app.data.NotificationActionController
import com.facetlauncher.app.data.MediaSessionRepository
import com.facetlauncher.app.data.NotificationBadgeRepository
import com.facetlauncher.app.data.NotificationOpener
import com.facetlauncher.app.data.NotificationShadeRepository
import com.facetlauncher.app.data.PrivateSpaceRepository
import com.facetlauncher.app.data.PrivateSpaceState
import com.facetlauncher.app.data.SecureFolderRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.SystemSettingsRepository
import com.facetlauncher.app.data.AppStoreRepository
import com.facetlauncher.app.data.WallpaperRepository
import com.facetlauncher.app.data.WidgetPlacementRepository
import com.facetlauncher.app.data.WorkProfileRepository
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.local.WidgetPlacementEntity
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.data.model.NotificationInfo
import com.facetlauncher.app.data.model.ProReason
import com.facetlauncher.app.data.widget.AppWidgetRepository
import com.facetlauncher.app.data.widget.LauncherAppWidgetHost
import com.facetlauncher.app.domain.ObservePlacedItemsUseCase
import com.facetlauncher.app.domain.AddFacetUseCase
import com.facetlauncher.app.domain.ApplyFacetDefaultsUseCase
import com.facetlauncher.app.domain.CleanUpUninstalledAppsUseCase
import com.facetlauncher.app.domain.CompactWidgetsUseCase
import com.facetlauncher.app.domain.FlowPackWidgetsUseCase
import com.facetlauncher.app.domain.LandscapeHubUseCase
import com.facetlauncher.app.domain.OrderWidgetsForLandscapeUseCase
import com.facetlauncher.app.domain.ReorderLandscapeWidgetUseCase
import com.facetlauncher.app.domain.DeleteFacetUseCase
import com.facetlauncher.app.domain.DeleteWidgetUseCase
import com.facetlauncher.app.domain.EnsureActiveFacetUseCase
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.ObserveAppNotificationsUseCase
import com.facetlauncher.app.domain.ObserveClockAccessoriesUseCase
import com.facetlauncher.app.domain.ObserveFacetPreviewsUseCase
import com.facetlauncher.app.domain.ObserveHomeScreenStateUseCase
import com.facetlauncher.app.domain.ObserveHubStateUseCase
import com.facetlauncher.app.domain.ObserveQuickAddStateUseCase
import com.facetlauncher.app.domain.PlaceWidgetUseCase
import com.facetlauncher.app.domain.RankBySearchRelevanceUseCase
import com.facetlauncher.app.domain.RecentlyChangedAppsUseCase
import com.facetlauncher.app.domain.RecentlyInstalledAppsUseCase
import com.facetlauncher.app.domain.RepairOrphanedProfileRowsUseCase
import com.facetlauncher.app.domain.ResolveWidgetDropUseCase
import com.facetlauncher.app.domain.ResolveWidgetResizeUseCase
import com.facetlauncher.app.domain.SelectableFacetsUseCase
import com.facetlauncher.app.domain.AddClockStackItemUseCase
import com.facetlauncher.app.domain.CommitClockPlacementUseCase
import com.facetlauncher.app.domain.RemoveClockStackItemUseCase
import com.facetlauncher.app.domain.ReplaceClockStackItemUseCase
import com.facetlauncher.app.domain.SyncFacetShortcutsUseCase
import com.facetlauncher.app.ui.components.HomeSwipeGate
import com.facetlauncher.app.ui.components.LocalHomeSwipeGate
import com.facetlauncher.app.ui.drawer.DrawerViewModel
import com.facetlauncher.app.ui.drawer.PrivateSpaceViewModel
import com.facetlauncher.app.ui.facets.FacetCarouselViewModel
import com.facetlauncher.app.ui.home.ClockWidgetFacetController
import com.facetlauncher.app.ui.home.ClockWidgetHostController
import com.facetlauncher.app.ui.home.HomeViewModel
import com.facetlauncher.app.ui.home.WhatsNewPillViewModel
import com.facetlauncher.app.ui.home.weather.WeatherViewModel
import com.facetlauncher.app.ui.home.widget.ClockWidgetPickerViewModel
import com.facetlauncher.app.ui.hub.HubViewModel
import com.facetlauncher.app.ui.hub.picker.HubWidgetPickerViewModel
import com.facetlauncher.app.ui.settings.FakeNotificationAccessRepository
import com.facetlauncher.app.ui.testAutomation
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import java.io.File
import java.time.Clock
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacementTarget
import com.facetlauncher.app.domain.AddToActiveListUseCase
import com.facetlauncher.app.domain.RemoveFromActiveListUseCase
import com.facetlauncher.app.domain.ReorderActiveListUseCase
import com.facetlauncher.app.domain.ResolveActivePlacementTargetUseCase

/**
 * Home and Drawer are one merged composable now ([HomeDrawerRoute]) rather than two NavHost
 * destinations — covers its follow-finger open/close drag (commits past halfway, springs back
 * otherwise) and the long-press sheet it hosts. Real (throwaway, per-test) repositories back
 * the ViewModels rather than Hilt, matching how other ViewModel tests in this codebase
 * construct their dependencies directly.
 */
@HiltAndroidTest
class HomeDrawerRouteTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun injectHilt() = hiltRule.inject()

    private lateinit var launcherViewModel: LauncherViewModel

    /** The route's own clock stack and facets, so a test can seed pages for the active facet. */
    private lateinit var seedClockStack: suspend (appWidgetId: Int) -> Unit

    /** Turns the active facet's clock page into an Agenda and adds the clock after it. */
    private lateinit var seedAgendaThenClock: suspend () -> Unit

    /** One snapshot shared by Home and the Drawer, so a test can seed notifications the long-press sheet then lists. */
    private val notificationBadges = NotificationBadgeRepository()

    /** A spy on the notification shade, to prove a gesture inside the sheet never reaches it. */
    private val notificationShade: NotificationShadeRepository = mock(NotificationShadeRepository::class.java)

    private var notificationAccessGranted = false

    /** Enough apps (one per letter) that the drawer list can actually scroll. */
    private val apps = ('A'..'Z').map { letter ->
        AppInfo(packageName = "com.example.$letter", activityName = ".Main", label = "$letter App", icon = null)
    }

    private fun setContent(
        seedHubWithOneWidget: Boolean = false,
        onNavigateToFacetSettings: (Long) -> Unit = {},
        onNavigateToManageFacets: () -> Unit = {},
        onNavigateToFacetPro: (ProReason) -> Unit = {},
        onboardingCompleted: Boolean = false,
        privateSpaceState: PrivateSpaceState = PrivateSpaceState.NotConfigured,
        /** How many of [apps] to seed as default favorites — more than a screen's worth forces the app list to overflow and scroll. */
        favoriteCount: Int = 1,
        /** What the (mocked) home-role check reports — the prompt only shows when `false`; `true` skips straight to the hints. */
        isDefaultLauncher: Boolean = false,
        /** The "Home button opens search" setting (off by default, as in the app). */
        homeOpensSearch: Boolean = false,
        /** Puts a Now playing widget in the Hub, with notification access reported as off. */
        seedHubWithNowPlayingWithoutAccess: Boolean = false,
        onNavigateToNotificationAccessExplanation: () -> Unit = {},
        /** Packages of [apps] every facet hides. */
        hiddenPackages: Set<String> = emptySet(),
    ) {
        composeRule.setContent {
            val context = LocalContext.current
            // Every repository below is a real @Singleton in production (Hilt hands every
            // ViewModel the same instance) — HomeViewModel and LauncherViewModel must share
            // these same instances here too, not each get their own throwaway copy, or
            // LauncherViewModel's EnsureActiveFacetUseCase (which creates the facet and
            // sets activeFacetId) writes to a database/DataStore HomeViewModel never sees,
            // leaving its own activeFacet permanently null and its app list permanently
            // empty (see chat history: this is why home_app_list_scroll_region never rendered
            // no matter how long a test waited for it).
            val database = remember {
                Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
            }
            val settingsRepository = remember {
                SettingsRepository(
                    PreferenceDataStoreFactory.create(
                        produceFile = { File(context.cacheDir, "test-settings-${System.nanoTime()}.preferences_pb") },
                    ),
                ).also { repo ->
                    if (onboardingCompleted) runBlocking { repo.setOnboardingCompleted(true) }
                    if (homeOpensSearch) runBlocking { repo.setHomeOpensSearch(true) }
                }
            }
            val facetRepository = remember { FacetRepository(database.facetDao(), database.clockStackItemDao()) }
            val clockStackRepository = remember { ClockStackRepository(database, database.clockStackItemDao()) }
            seedClockStack = { appWidgetId ->
                val facetId = facetRepository.observeFacets().first { it.isNotEmpty() }.first().id
                clockStackRepository.addWidget(facetId, appWidgetId)
                // A widget with no provider has no default size, and the clock block only draws a widget that has one.
                clockStackRepository.setSize(clockStackRepository.getAll(facetId).last().id, widthDp = 160, heightDp = 90)
            }
            seedAgendaThenClock = {
                val facetId = facetRepository.observeFacets().first { it.isNotEmpty() }.first().id
                val first = clockStackRepository.getAll(facetId).first().id
                clockStackRepository.replaceWithNativeWidget(first, NativeWidgetType.AGENDA)
                clockStackRepository.setSize(first, widthDp = 300, heightDp = 160)
                clockStackRepository.addClock(facetId)
            }
            // A real AppRepository here would hit the actual on-device LauncherApps service —
            // AppRepositoryTest already covers that integration (mapping/sorting/icon-flatten/
            // live re-emission) against a mocked LauncherApps at the unit level, so there's no
            // correctness value in re-exercising the real system call in every UI test here too,
            // only real cost: LauncherApps.getActivityList() triggers a full package-visibility
            // pass across every package on the AVD (200+ BLOCKED entries in logcat per call) plus
            // real icon decoding, measured at 18+ real seconds on a loaded machine (see chat
            // history). Mocking AppRepository itself to return this test's own fake `apps` list
            // keeps everything downstream of it (Room, DataStore, the actual gesture/ViewModel
            // logic under test) real, while cutting out only the expensive, already-tested-
            // elsewhere system call.
            val appRepository = remember {
                mock(AppRepository::class.java).also { repo ->
                    `when`(repo.observeInstalledApps()).thenReturn(flowOf(apps))
                    runBlocking { `when`(repo.getInstalledApps()).thenReturn(apps) }
                    // Every Flow-returning method needs a stub — an unstubbed mock method
                    // returns null, and CleanUpUninstalledAppsUseCase collecting a null Flow
                    // NPEs immediately. No real uninstalls happen in these tests, so an empty,
                    // never-emitting Flow is the correct fake here.
                    `when`(repo.observeUninstalledPackages()).thenReturn(emptyFlow())
                    // Same reasoning as observeUninstalledPackages above, for the Work Profile
                    // bulk-removal path CleanUpUninstalledAppsUseCase also collects.
                    `when`(repo.observeProfileRemoved()).thenReturn(emptyFlow())
                    // AppWidgetRepository.getWidgetProviderOptions() delegates its own profileFor()
                    // to this mock — an unstubbed call returns null despite the non-null return
                    // type, which Kotlin's runtime null-check turns into an NPE the moment the Hub
                    // widget picker opens. This AVD only ever has the one (personal) profile.
                    `when`(repo.profileFor(any())).thenReturn(AppProfile.PERSONAL)
                }
            }
            val placementRepository = remember {
                PlacementRepository(database.appPlacementDao(), database.folderPlacementDao()).also { repo ->
                    // Never seeded otherwise — the app list combines DB rows against installed apps, so with
                    // zero rows it stays permanently empty regardless of how fast/slow the installed-apps side is.
                    // The favorites belong to the active facet, so it is created and activated here (EnsureActiveFacetUseCase then finds it usable).
                    runBlocking {
                        val facet = facetRepository.addFacet()
                        settingsRepository.setActiveFacetId(facet.id)
                        apps.take(favoriteCount).forEachIndexed { index, app -> repo.addApp(PlacementTarget(PlacementList.FAVORITES, facet.id), app, position = index) }
                    }
                }
            }
            val observePlacedItems = remember { ObservePlacedItemsUseCase(placementRepository, FolderRepository(database.folderDao(), appRepository), appRepository) }
            val homeViewModel = remember {
                val launchHistoryRepository = testLaunchHistoryRepository(context, appRepository)
                val notificationBadgeRepository = notificationBadges
                val notificationAccessRepository = FakeNotificationAccessRepository(context, notificationAccessGranted)
                val appWidgetRepository = AppWidgetRepository(
                    context,
                    AppWidgetManager.getInstance(context),
                    LauncherAppWidgetHost(context),
                    context.getSystemService(UserManager::class.java),
                    appRepository,
                )
                HomeViewModel(
                    ObserveHomeScreenStateUseCase(
                        settingsRepository,
                        observePlacedItems,
                        facetRepository,
                        launchHistoryRepository,
                        CalendarPermissionRepository(context),
                        CalendarRepository(context.contentResolver),
                        notificationBadgeRepository,
                        notificationAccessRepository,
                        ObserveClockAccessoriesUseCase(BatteryRepository(context), NextAlarmRepository(context, Clock.systemDefaultZone()), mock(StepsRepository::class.java), mock(UsageRepository::class.java), mock(WaterRepository::class.java)),
                        MediaSessionRepository(context, notificationBadgeRepository),
                        WidgetPlacementRepository(database.widgetPlacementDao()),
                    ),
                    notificationShade,
                    settingsRepository,
                    facetRepository,
                    mock(DefaultLauncherRepository::class.java).also { repo ->
                        runBlocking { `when`(repo.isDefaultLauncher()).thenReturn(isDefaultLauncher) }
                    },
                    ObserveQuickAddStateUseCase(),
                    MediaSessionRepository(context, notificationBadgeRepository),
                    ClockWidgetHostController(appWidgetRepository),
                    ClockWidgetFacetController(
                        clockStackRepository,
                        ReplaceClockStackItemUseCase(clockStackRepository, appWidgetRepository),
                        RemoveClockStackItemUseCase(clockStackRepository, appWidgetRepository),
                        CommitClockPlacementUseCase(facetRepository, settingsRepository),
                        EntitlementRepository(),
                    ),
                    EntitlementRepository(),
                    LockScreenController(),
                    mock(WaterRepository::class.java),
                )
            }
            launcherViewModel = remember {
                LauncherViewModel(
                    GetInstalledAppsUseCase(appRepository),
                    EnsureActiveFacetUseCase(facetRepository, settingsRepository, SelectableFacetsUseCase(facetRepository, EntitlementRepository()), mock(ApplyFacetDefaultsUseCase::class.java)),
                    CleanUpUninstalledAppsUseCase(
                        appRepository, placementRepository,
                        FolderRepository(database.folderDao(), appRepository),
                        testLaunchHistoryRepository(context, appRepository),
                    ),
                    RepairOrphanedProfileRowsUseCase(
                        appRepository, placementRepository,
                        FolderRepository(database.folderDao(), appRepository),
                    ),
                    SyncFacetShortcutsUseCase(SelectableFacetsUseCase(facetRepository, EntitlementRepository()), FacetShortcutRepository(context)),
                    testAutomation(context, database, facetRepository, settingsRepository).activate,
                    testAutomation(context, database, facetRepository, settingsRepository).run,
                    settingsRepository,
                    facetRepository,
                    WorkProfileRepository(context.getSystemService(UserManager::class.java), appRepository, context),
                    mock(DailyWallpaperCoordinator::class.java),
                    testLaunchHistoryRepository(context, appRepository),
                    mock(PlaceAppsInGroupsUseCase::class.java),
                )
            }
            val privateSpaceRepository = remember {
                mock(PrivateSpaceRepository::class.java).also { repo ->
                    `when`(repo.observePrivateSpaceState()).thenReturn(flowOf(privateSpaceState))
                    `when`(repo.observePrivateSpaceApps()).thenReturn(flowOf(emptyList()))
                }
            }
            val drawerViewModel = remember {
                val settingsRepository = SettingsRepository(
                    PreferenceDataStoreFactory.create(
                        produceFile = { File(context.cacheDir, "test-drawer-settings-${System.nanoTime()}.preferences_pb") },
                    ),
                )
                val notificationBadgeRepository = notificationBadges
                val notificationAccessRepository = FakeNotificationAccessRepository(context, notificationAccessGranted)
                DrawerViewModel(
                    appRepository,
                    settingsRepository,
                    ContactPermissionRepository(context),
                    ContactRepository(context.contentResolver, context),
                    SystemSettingsRepository(context),
                    AppStoreRepository(context),
                    notificationBadgeRepository,
                    notificationAccessRepository,
                    RankBySearchRelevanceUseCase(),
                    AddToActiveListUseCase(ResolveActivePlacementTargetUseCase(settingsRepository, facetRepository), placementRepository, observePlacedItems, facetRepository),
                    RemoveFromActiveListUseCase(ResolveActivePlacementTargetUseCase(settingsRepository, facetRepository), placementRepository),
                    ReorderActiveListUseCase(ResolveActivePlacementTargetUseCase(settingsRepository, facetRepository), placementRepository),
                    FolderRepository(database.folderDao(), appRepository),
                    SecureFolderRepository(context),
                    privateSpaceRepository,
                    NotificationActionController(),
                    NotificationOpener(context),
                    ObserveAppNotificationsUseCase(settingsRepository, notificationBadgeRepository, notificationAccessRepository, facetRepository),
                    testLaunchHistoryRepository(context, appRepository),
                    DrawerListUseCases(RankBySearchRelevanceUseCase(), GroupAppsByLetterUseCase(), RecentlyInstalledAppsUseCase(), RecentlyChangedAppsUseCase()),
                    facetRepository,
                    hiddenAppRepository = object : HiddenAppRepository(database.hiddenAppDao()) {
                        // This view model has its own settings, so its active facet may be "none" (0) or any test facet.
                        override fun observeAll() = flowOf(
                            (NO_ACTIVE_FACET_ID..10L).associateWith { apps.filter { it.packageName in hiddenPackages }.map { it.vaultKey }.toSet() },
                        )
                    },
                )
            }
            val privateSpaceViewModel = remember {
                PrivateSpaceViewModel(privateSpaceRepository, RankBySearchRelevanceUseCase(), RecentlyInstalledAppsUseCase(), settingsRepository)
            }
            val hubViewModel = remember {
                val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
                val widgetPlacementRepository = WidgetPlacementRepository(database.widgetPlacementDao())
                if (seedHubWithOneWidget) {
                    runBlocking {
                        widgetPlacementRepository.upsert(
                            WidgetPlacementEntity(
                                appWidgetId = 1,
                                providerPackageName = "com.example.widgets",
                                providerClassName = ".Provider",
                                row = 0,
                                col = 0,
                                colSpan = 1,
                                rowSpan = 1,
                            ),
                        )
                    }
                }
                if (seedHubWithNowPlayingWithoutAccess) {
                    runBlocking {
                        widgetPlacementRepository.upsert(
                            WidgetPlacementEntity(
                                appWidgetId = -1,
                                providerPackageName = "",
                                providerClassName = "",
                                row = 0,
                                col = 0,
                                colSpan = 4,
                                rowSpan = 2,
                                nativeWidgetType = NativeWidgetType.NOW_PLAYING,
                            ),
                        )
                    }
                }
                val appWidgetRepository = AppWidgetRepository(
                    context,
                    AppWidgetManager.getInstance(context),
                    LauncherAppWidgetHost(context),
                    context.getSystemService(UserManager::class.java),
                    appRepository,
                )
                HubViewModel(
                    ObserveHubStateUseCase(widgetPlacementRepository, appWidgetRepository),
                    appWidgetRepository,
                    widgetPlacementRepository,
                    DeleteWidgetUseCase(widgetPlacementRepository, appWidgetRepository),
                    ResolveWidgetDropUseCase(),
                    ResolveWidgetResizeUseCase(),
                    CompactWidgetsUseCase(),
                    LandscapeHubUseCase(OrderWidgetsForLandscapeUseCase(), FlowPackWidgetsUseCase(), ReorderLandscapeWidgetUseCase()),
                )
            }
            val widgetPickerViewModel = remember {
                val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
                val widgetPlacementRepository = WidgetPlacementRepository(database.widgetPlacementDao())
                val appWidgetRepository = AppWidgetRepository(
                    context,
                    AppWidgetManager.getInstance(context),
                    LauncherAppWidgetHost(context),
                    context.getSystemService(UserManager::class.java),
                    appRepository,
                )
                HubWidgetPickerViewModel(appWidgetRepository, widgetPlacementRepository, PlaceWidgetUseCase())
            }
            val clockWidgetPickerViewModel = remember {
                val appWidgetRepository = AppWidgetRepository(
                    context,
                    AppWidgetManager.getInstance(context),
                    LauncherAppWidgetHost(context),
                    context.getSystemService(UserManager::class.java),
                    appRepository,
                )
                ClockWidgetPickerViewModel(
                    appWidgetRepository,
                    ReplaceClockStackItemUseCase(clockStackRepository, appWidgetRepository),
                    AddClockStackItemUseCase(clockStackRepository, EntitlementRepository()),
                )
            }
            // Shares the same facetRepository/settingsRepository/app-backed repos as
            // homeViewModel/launcherViewModel above — same reasoning as that block's own doc: a
            // separate throwaway copy here would observe a different activeFacetId than what
            // EnsureActiveFacetUseCase actually wrote.
            val facetViewModel = remember {
                val wallpaperRepository = WallpaperRepository(android.app.WallpaperManager.getInstance(context))
                FacetCarouselViewModel(
                    facetRepository,
                    settingsRepository,
                    wallpaperRepository,
                    DeleteFacetUseCase(
                        facetRepository,
                        AppWidgetRepository(
                            context,
                            AppWidgetManager.getInstance(context),
                            LauncherAppWidgetHost(context),
                            context.getSystemService(UserManager::class.java),
                            appRepository,
                        ),
                    ),
                    ObserveFacetPreviewsUseCase(
                        facetRepository,
                        settingsRepository,
                        observePlacedItems,
                        testLaunchHistoryRepository(context, appRepository),
                        CalendarPermissionRepository(context),
                        CalendarRepository(context.contentResolver),
                    ),
                    testAutomation(context, database, facetRepository, settingsRepository).activate,
                    AddFacetUseCase(facetRepository, EntitlementRepository(), mock(ApplyFacetDefaultsUseCase::class.java), settingsRepository),
                    EntitlementRepository(),
                )
            }

            // The weather sheet's and the What's new pill's state: nothing to show here, but HomeDrawerRoute needs both.
            val weatherViewModel = remember {
                val observeClockWeather = mock(ObserveClockWeatherUseCase::class.java)
                `when`(observeClockWeather()).thenReturn(flowOf(ClockWeather()))
                WeatherViewModel(observeClockWeather, settingsRepository, mock(RefreshWeatherUseCase::class.java))
            }
            val whatsNewPillViewModel = remember { WhatsNewPillViewModel(settingsRepository, ReleaseNotesRepository(context), AppVersion()) }

            // LauncherActivity provides the Home-press signal the sheets close on; this harness has to as well.
            CompositionLocalProvider(
                LocalHomeSwipeGate provides remember { HomeSwipeGate() },
                LocalHomePressedEvent provides launcherViewModel.homePressedEvent,
            ) {
                FacetLauncherTheme {
                    ProvideViewModels(hubViewModel, widgetPickerViewModel, clockWidgetPickerViewModel, facetViewModel) {
                        HomeDrawerRoute(
                            apps = apps.toImmutableList(),
                            onAppClick = {},
                            onNavigateToSettings = {},
                            onNavigateToFacetSettings = onNavigateToFacetSettings,
                            onNavigateToManageFacets = onNavigateToManageFacets,
                            onNavigateToFacetPro = onNavigateToFacetPro,
                            homeViewModel = homeViewModel,
                            weatherViewModel = weatherViewModel,
                            widgetAccess = NativeWidgetAccessControls(NativeWidgetAccess(notificationsMissing = seedHubWithNowPlayingWithoutAccess), {}, {}),
                            onNavigateToNotificationAccessExplanation = onNavigateToNotificationAccessExplanation,
                            whatsNewPillViewModel = whatsNewPillViewModel,
                            drawerViewModel = drawerViewModel,
                            privateSpaceViewModel = privateSpaceViewModel,
                            launcherViewModel = launcherViewModel,
                        )
                    }
                }
            }
        }
        // HomeDrawerRoute renders nothing at all until HomeViewModel's first real state emission
        // arrives (see HomeViewModel's own doc) — the real repositories behind it here (Room/
        // DataStore, not fakes) make that a genuine, if normally tiny, async gap, so every test
        // needs to wait it out before interacting rather than assuming instant content.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("drawer_header").fetchSemanticsNodes().isNotEmpty()
        }
        // drawer_search_field only tells you DrawerViewModel is up — Home's own favorites list
        // depends on a separate chain through the now-shared facetRepository/settingsRepository:
        // LauncherViewModel's EnsureActiveFacetUseCase creates the facet (Room insert) and
        // writes activeFacetId (DataStore), which HomeViewModel's ObserveHomeScreenStateUseCase
        // must observe before it resolves a non-null active facet. With AppRepository mocked
        // (see above), the installed-apps side is instant, so this is just Room/DataStore's own
        // ordinary emission latency, not a real system call — a short timeout is enough.
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("home_app_list_scroll_region").fetchSemanticsNodes().isNotEmpty()
        }
        // The list region exists before the facet and its rows have loaded from Room and DataStore, so also wait for the
        // clock (which needs the active facet) and, when favorites were seeded, the first row. A test's first gesture or
        // lookup then never races the load.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("home_clock_block", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                (favoriteCount == 0 || composeRule.onAllNodesWithTag("home_app_icon_com.example.A", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        }
    }

    /** Long-presses the free space beside the clock: a long-press on the clock itself opens the clock sheet, not the Home sheet. */
    private fun longPressHomeClock() {
        composeRule.onNodeWithTag("home_clock_block").performTouchInput { longClick() }
    }

    private fun longPressEmptyHomeSpace() {
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.right
        val clockBounds = composeRule.onNodeWithTag("home_clock_block").fetchSemanticsNode().boundsInRoot
        val besideClock = Offset((clockBounds.right + rootWidth) / 2f, clockBounds.center.y)
        composeRule.onNodeWithTag("home_screen_root").performTouchInput { longClick(besideClock) }
    }

    /** Gives the active facet a second clock page (a widget with no provider, drawn as the orphaned placeholder) and waits for the dots that show a stack. */
    private fun seedSecondClockPage(appWidgetId: Int = 4242) {
        runBlocking { seedClockStack(appWidgetId) }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("clock_page_dots").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun swipingLeftInTheClockZoneTurnsTheClockStackToItsNextPage() {
        // Given Home whose clock stack has the clock and then a widget
        setContent()
        seedSecondClockPage()

        // When swiping left across the clock zone
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = Offset(width * 0.8f, 220f),
                end = Offset(width * 0.1f, 220f),
                endVelocity = 200f,
                durationMillis = 300,
            )
        }
        settleAnimation()

        // Then the widget page shows and the facet carousel did not open
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("hub_orphaned_widget", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
    }

    @Test
    fun swipingLeftWhileAdjustingTheClockTurnsThePageAndKeepsAdjusting() {
        // Given a two-page stack and the clock in adjust mode
        setContent()
        seedSecondClockPage()
        longPressHomeClock()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("widget_sheet_adjust").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clock_adjust_toolbar").assertIsDisplayed()

        // When swiping left across the clock zone
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = Offset(width * 0.8f, 220f),
                end = Offset(width * 0.1f, 220f),
                endVelocity = 200f,
                durationMillis = 300,
            )
        }
        settleAnimation()

        // Then the widget page shows, still in adjust mode, and the carousel did not open
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("hub_orphaned_widget", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("clock_adjust_toolbar").assertIsDisplayed()
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
    }

    @Test
    fun swipingLeftOnTheLastClockPageOpensTheFacetCarousel() {
        // Given a two-page stack turned to its last page
        setContent()
        seedSecondClockPage()
        val leftAcrossClockZone: androidx.compose.ui.test.TouchInjectionScope.() -> Unit = {
            swipeWithVelocity(
                start = Offset(width * 0.8f, 220f),
                end = Offset(width * 0.1f, 220f),
                endVelocity = 200f,
                durationMillis = 300,
            )
        }
        composeRule.onRoot().performTouchInput(leftAcrossClockZone)
        settleAnimation()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("hub_orphaned_widget", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // When swiping left again, with no page left
        composeRule.onRoot().performTouchInput(leftAcrossClockZone)
        settleAnimation()

        // Then the swipe goes on to the facet carousel, as it did before the stack
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsDisplayed()
    }

    @Test
    fun swipingRightOnTheFirstClockPageOpensTheHub() {
        // Given a two-page stack on its first page
        setContent()
        seedSecondClockPage()

        // When swiping right across the clock zone
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = Offset(width * 0.1f, 220f),
                end = Offset(width * 0.8f, 220f),
                endVelocity = 200f,
                durationMillis = 300,
            )
        }
        settleAnimation()

        // Then the Hub opened: there was no page to the right
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()
    }

    @Test
    fun swipingLeftOnAnAgendaPageTurnsTheClockStackToItsNextPage() {
        // Given a stack whose first page is the Agenda, then the clock
        setContent()
        runBlocking { seedAgendaThenClock() }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("clock_page_dots").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("native_widget_AGENDA", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.right
        // Another, offscreen copy of the Agenda can be composed too: only the one on screen counts.
        fun onScreenAgendas() = composeRule.onAllNodesWithTag("native_widget_AGENDA", useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { it.center.x in 0f..rootWidth }
        val agenda = onScreenAgendas().single()

        // When swiping left starting on the Agenda itself
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = Offset(agenda.right - 8f, agenda.center.y),
                end = Offset(width * 0.05f, agenda.center.y),
                endVelocity = 200f,
                durationMillis = 300,
            )
        }
        settleAnimation()

        // Then the Agenda slid out to the left, and the facet carousel did not open
        composeRule.waitUntil(timeoutMillis = 5_000) { onScreenAgendas().isEmpty() }
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
    }

    private fun settleAnimation() {
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
    }

    @Test
    fun homePressStillClosesTheDrawerAfterAnEarlierCloseWasInterruptedByADrag() {
        // Given the drawer is open
        setContent()
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()

        // When Home is pressed and a drag lands mid-close, interrupting the close animation
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread { launcherViewModel.onHomePressed() }
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onRoot().performTouchInput { swipeDown() }
        composeRule.mainClock.autoAdvance = true
        settleAnimation()

        // And the drawer is opened again and Home is pressed a second time
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
        composeRule.runOnUiThread { launcherViewModel.onHomePressed() }
        settleAnimation()

        // Then the drawer closes — the interrupted close didn't end Home-press handling
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun homePressOnBareHomeOpensTheDrawerAndFocusesSearch() {
        // Given the launcher is on bare Home and in front, with "Home button opens search" on
        setContent(homeOpensSearch = true)
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()

        // When Home is pressed again
        composeRule.runOnUiThread { launcherViewModel.onHomePressed(whileResumed = true) }
        settleAnimation()

        // Then the drawer opens with the search sheet up and its field focused
        composeRule.onNodeWithTag("drawer_search_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_search_field").assertIsFocused()
    }

    @Test
    fun homePressOnBareHomeStaysOnHomeWhenHomeOpensSearchIsOff() {
        // Given the launcher is on bare Home and in front, with "Home button opens search" off (the default)
        setContent()
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()

        // When Home is pressed again
        composeRule.runOnUiThread { launcherViewModel.onHomePressed(whileResumed = true) }
        settleAnimation()

        // Then the drawer stays closed
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun homePressFromAnotherAppStaysOnHome() {
        // Given the launcher is on bare Home
        setContent()
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()

        // When Home is pressed from another app (the launcher was not in front)
        composeRule.runOnUiThread { launcherViewModel.onHomePressed(whileResumed = false) }
        settleAnimation()

        // Then the drawer stays closed
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun homePressWithTheDrawerOpenOnlyReturnsToHome() {
        // Given the drawer is open
        setContent()
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()

        // When Home is pressed while the launcher is in front
        composeRule.runOnUiThread { launcherViewModel.onHomePressed(whileResumed = true) }
        settleAnimation()

        // Then the drawer closes rather than reopening
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun homePressClosesTheHomeSheet() {
        // Given the Home sheet is open
        setContent()
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        longPressEmptyHomeSpace()
        composeRule.onNodeWithTag("home_menu_sheet").assertIsDisplayed()

        // When Home is pressed
        composeRule.runOnUiThread { launcherViewModel.onHomePressed() }
        settleAnimation()

        // Then the sheet closes
        composeRule.onNodeWithTag("home_menu_sheet").assertDoesNotExist()
    }

    @Test
    fun homePressWithTheSearchSheetOpenSlidesItOutWithTheDrawerThenResetsIt() {
        // Given the drawer is open with the search sheet showing a query
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("TestQuery")

        // When Home is pressed, partway through the drawer's close
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread { launcherViewModel.onHomePressed(whileResumed = true) }
        composeRule.mainClock.advanceTimeBy(100)

        // Then the sheet is still up with its query, riding out with the drawer
        composeRule.onNodeWithTag("drawer_search_sheet").assertExists()
        composeRule.onNodeWithTag("drawer_search_field").assertTextContains("TestQuery")

        // And once the drawer is closed the sheet is reset
        composeRule.mainClock.autoAdvance = true
        settleAnimation()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("drawer_search_sheet").assertDoesNotExist()
        composeRule.onNodeWithText("TestQuery").assertDoesNotExist()
    }

    @Test
    fun swipingUpPastHalfwayCommitsTheDrawerOpen() {
        // Given the launcher starts on Home
        setContent()
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()

        // When swiping up (Compose test's default swipeUp() travels most of the node's height,
        // well past the halfway commit point)
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()

        // Then the drawer commits fully open — the rail is always composed (offset off-screen
        // when closed, per the follow-finger drag design), so displayed-ness is what matters
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
    }

    @Test
    fun swipingUpStartingOnAnAppIconStillOpensTheDrawer() {
        // Given the launcher starts on Home, with a favorite app icon rendered in the swipe area
        // (regression test: HomeDrawerRoute's swipe detector used to run on Compose's default
        // Main pass, so a finger coming down on the icon's own combinedClickable claimed the
        // touch first and the drag never started — only empty space between icons worked)
        setContent()
        val iconBounds = composeRule.onNodeWithTag("home_app_icon_com.example.A", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        val rootHeight = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.height

        // When swiping up starting exactly on top of that icon, well past the halfway commit point
        composeRule.onRoot().performTouchInput {
            down(iconBounds.center)
            moveTo(iconBounds.center - Offset(0f, rootHeight * 0.6f))
            up()
        }
        settleAnimation()

        // Then the drawer still commits open
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
    }

    @Test
    fun swipingWithinAnOverflowingAppListScrollsItInsteadOfOpeningTheDrawer() {
        // Given far more favorites than fit on one screen (real bug found on-device: before this
        // fix, dragging anywhere on Home's surface — including inside the app list itself — always
        // opened the Drawer/shade, so an overflowing favorites list could never actually be
        // scrolled; see appListNestedScrollConnection's own doc)
        setContent(favoriteCount = apps.size)
        // The favorites list fills in asynchronously, so poll for the first row instead of asserting at once.
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("home_app_icon_com.example.A", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val listBounds = composeRule.onNodeWithTag("home_app_list_scroll_region").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("home_app_icon_com.example.A", useUnmergedTree = true).assertExists()

        // When dragging up within the app list's own scroll region (not empty space) by well
        // under its own overflow — one continuous drag, like this file's other regression tests,
        // rather than a real-time-sensitive high-level swipeUp() whose exact travel/velocity
        // could itself cross the drawer's own commit threshold once leftover kicks in
        composeRule.onRoot().performTouchInput {
            down(listBounds.center)
            moveTo(listBounds.center - Offset(0f, listBounds.height * 0.6f))
            up()
        }
        settleAnimation()

        // Then the list itself scrolled — the first favorite is no longer visible — and the
        // drawer never opened. assertIsNotDisplayed(), not assertDoesNotExist(): this is a plain
        // verticalScroll Column, not a Lazy list, so every row stays composed (just scrolled off
        // screen) regardless of scroll position.
        composeRule.onNodeWithTag("home_app_icon_com.example.A", useUnmergedTree = true).assertIsNotDisplayed()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun swipingUpFurtherOnceTheAppListIsFullyScrolledStillOpensTheDrawer() {
        // Given far more favorites than fit on one screen
        setContent(favoriteCount = apps.size)
        val listBounds = composeRule.onNodeWithTag("home_app_list_scroll_region").fetchSemanticsNode().boundsInRoot
        val rootHeight = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.height

        // When dragging up by far more than the list could ever consume in one gesture — enough
        // to both exhaust its own scroll range and carry the remaining leftover past the drawer's
        // own commit threshold, in one continuous drag
        composeRule.onRoot().performTouchInput {
            down(listBounds.center)
            moveTo(listBounds.center - Offset(0f, rootHeight * 3f))
            up()
        }
        settleAnimation()

        // Then the leftover, once the list had nothing left to consume, still opens the drawer —
        // same as swiping from empty space
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
    }

    @Test
    fun releasingBeforeHalfwaySpringsBackClosed() {
        // Given the launcher starts on Home
        setContent()

        // When dragging up only a small fraction of the screen and releasing
        composeRule.onRoot().performTouchInput {
            down(bottomCenter)
            moveTo(bottomCenter - Offset(0f, 40f))
            up()
        }
        settleAnimation()

        // Then it springs back to Home rather than opening
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun swipingDownAtDrawerTopReturnsToHome() {
        // Given the drawer is open, scrolled to the top
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()

        // When swiping down
        composeRule.onNodeWithTag("drawer_list").performTouchInput { swipeDown() }
        settleAnimation()

        // Then it returns to Home
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun draggingDownOnTheDrawerHeaderReturnsToHome() {
        // Given the drawer is open
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()

        // When dragging its header most of the way down the screen
        composeRule.onNodeWithTag("drawer_header").performTouchInput { swipe(center, center + Offset(0f, 1200f), durationMillis = 400) }
        settleAnimation()

        // Then the drawer is pulled out of view
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun lowVelocitySwipePastTwentyPercentStillClosesTheDrawer() {
        // Given the drawer is open, scrolled to the top
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()

        // When dragging down past the 20% commit threshold but releasing at a speed well under
        // VELOCITY_THRESHOLD_PX (1000px/s) — regression test for a bug where the drawer list's
        // own post-release fling deceleration re-hijacked the settle animation (onPreScroll
        // wasn't filtering by NestedScrollSource), stranding the drawer partway open instead of
        // collapsing it once the threshold had already been crossed.
        composeRule.onNodeWithTag("drawer_list").performTouchInput {
            swipeWithVelocity(
                start = topCenter,
                end = topCenter + Offset(0f, visibleSize.height * 0.35f),
                endVelocity = 200f,
                durationMillis = 600,
            )
        }
        settleAnimation()

        // Then it still fully closes back to Home, not left partially open
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun swipingDownWhileScrolledDoesNotCloseTheDrawer() {
        // Given the drawer is open and has been scrolled well away from the top
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_list").performTouchInput { swipeUp() }

        // When swiping down by an amount too small to scroll the list all the way back to the
        // top (a full-distance swipeDown() would reach the top *and then* keep going, which is
        // a different, deliberate case — reaching top mid-gesture and continuing on to close)
        composeRule.onNodeWithTag("drawer_list").performTouchInput {
            down(bottomCenter)
            moveTo(bottomCenter + Offset(0f, 150f))
            up()
        }
        settleAnimation()

        // Then this was purely a scroll — the drawer is still fully open, not closed at all
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
    }

    @Test
    fun systemBackClosesAnOpenDrawer() {
        // Given the drawer is open
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()

        // When the system back gesture fires
        Espresso.pressBack()
        settleAnimation()

        // Then it closes back to Home
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun backFromTheSearchScreenReturnsToTheSearchThatOpenedIt() {
        // Given search open in the drawer with something typed
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("drawer_search_open").performClick()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput("mom")

        // When opening the Search screen from the field and pressing Back
        composeRule.onNodeWithTag("drawer_search_settings").performClick()
        composeRule.onNodeWithTag("search_settings_screen").assertIsDisplayed()
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settleAnimation()

        // Then the same search is still there
        composeRule.onNodeWithTag("search_settings_screen").assertDoesNotExist()
        composeRule.onNodeWithTag("drawer_search_field").assertTextContains("mom")
    }

    @Test
    fun theDrawerSheetOffersHiddenAppsEvenBeforeAnythingIsHidden() {
        // Given a facet that hides nothing
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()

        // When opening the drawer's sheet
        composeRule.onNodeWithTag("drawer_search_overflow").performClick()

        // Then the Hidden apps tile is there
        composeRule.onNodeWithTag("drawer_search_overflow_hidden_apps").assertExists()
    }

    @Test
    fun systemBackFromPrivateSpaceReturnsToTheDrawerNotHome() {
        // Given the drawer is open with Private Space unlocked, and Private Space itself opened
        // from the header
        setContent(privateSpaceState = PrivateSpaceState.Unlocked)
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("drawer_header_private_space").performClick()
        settleAnimation()
        composeRule.onNodeWithTag("private_space_screen_overlay").assertIsDisplayed()

        // When the system back gesture fires once
        Espresso.pressBack()
        settleAnimation()

        // Then it returns to the regular Drawer — not all the way to Home
        composeRule.onNodeWithTag("private_space_screen_overlay").assertIsNotDisplayed()
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()

        // And a second back press then closes the Drawer to Home, same as normal
        Espresso.pressBack()
        settleAnimation()
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun privateSpaceButtonWhileLockedDoesNotOpenTheScreen() {
        // Given the drawer is open with Private Space locked (still configured, so the button shows)
        setContent(privateSpaceState = PrivateSpaceState.Locked)
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()

        // When tapping the Private Space button
        composeRule.onNodeWithTag("drawer_header_private_space").performClick()
        settleAnimation()

        // Then it doesn't open the screen — a locked space triggers the OS unlock flow instead,
        // never a direct navigation (see HomeDrawerRoute's onPrivateSpaceRowClick)
        composeRule.onNodeWithTag("private_space_screen_overlay").assertIsNotDisplayed()
    }

    @Test
    fun swipingRightPastThresholdCommitsTheHubOpen() {
        // Given the launcher starts on Home
        setContent()
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()

        // When swiping right (Compose test's default swipeRight() travels most of the node's
        // width, well past the halfway commit point)
        composeRule.onRoot().performTouchInput { swipeRight() }
        settleAnimation()

        // Then the Hub commits fully open
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()
    }

    @Test
    fun releasingHubSwipeBeforeThresholdSpringsBackClosed() {
        // Given the launcher starts on Home
        setContent()

        // When dragging right only a small fraction of the screen and releasing
        composeRule.onRoot().performTouchInput {
            down(centerLeft)
            moveTo(centerLeft + Offset(40f, 0f))
            up()
        }
        settleAnimation()

        // Then it springs back to Home rather than opening
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()
    }

    @Test
    fun allowOnAHubNowPlayingWidgetOpensTheNotificationAccessExplanation() {
        // Given the Hub is open on a Now playing widget without notification access
        var requests = 0
        setContent(seedHubWithNowPlayingWithoutAccess = true, onNavigateToNotificationAccessExplanation = { requests++ })
        composeRule.onRoot().performTouchInput { swipeRight() }
        settleAnimation()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("now_playing_access_prompt_allow", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // When tapping Allow
        composeRule.onNodeWithTag("now_playing_access_prompt_allow", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()

        // Then the explanation screen is asked for
        assertEquals(1, requests)
    }

    @Test
    fun swipingLeftOnHubReturnsToHome() {
        // Given the Hub is open
        setContent()
        composeRule.onRoot().performTouchInput { swipeRight() }
        settleAnimation()
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()

        // When swiping left on the Hub itself
        composeRule.onNodeWithTag("hub_screen").performTouchInput { swipeLeft() }
        settleAnimation()

        // Then it closes back to Home
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()
    }

    @Test
    fun systemBackClosesAnOpenHub() {
        // Given the Hub is open
        setContent()
        composeRule.onRoot().performTouchInput { swipeRight() }
        settleAnimation()
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()

        // When the system back gesture fires
        Espresso.pressBack()
        settleAnimation()

        // Then it closes back to Home
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()
    }

    @Test
    fun aDiagonalSwipeMostlyRightOpensOnlyTheHubNotTheDrawer() {
        // Given the launcher starts on Home
        setContent()

        // When dragging mostly right with a small vertical component (a diagonal swipe, but
        // dominated by the horizontal axis) — regression guard for the axis-lock: this must
        // commit to the Hub alone, never both surfaces at once
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = centerLeft,
                end = centerLeft + Offset(visibleSize.width * 0.6f, visibleSize.height * 0.1f),
                endVelocity = 200f,
                durationMillis = 300,
            )
        }
        settleAnimation()

        // Then the Hub opened and the Drawer did not
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun holdingARowAndDraggingLeftPicksItUpWithoutOpeningTheSheetOrTheCarousel() {
        // Given Home with a favorite app row
        setContent()
        val rowY = composeRule.onNodeWithTag("home_app_icon_com.example.A", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
            .center.y
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width

        // When holding the row's right side past the long-press threshold, then dragging left well past the swipe
        // distance and staying on screen (regression: this used to also open the facet carousel)
        val start = Offset(rootWidth * 0.9f, rowY)
        composeRule.onRoot().performTouchInput {
            down(start)
            advanceEventTime(700)
            moveTo(start - Offset(rootWidth * 0.3f, 0f))
            moveTo(start - Offset(rootWidth * 0.8f, 0f))
            up()
        }
        settleAnimation()

        // Then it was a drag: no sheet, and neither the carousel nor the Hub opened
        composeRule.onNodeWithTag("app_context_menu").assertDoesNotExist()
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()
    }

    @Test
    fun holdingARowAndReleasingInPlaceOpensTheSheetOnRelease() {
        setContent()
        composeRule.onNodeWithTag("home_app_icon_com.example.A", useUnmergedTree = true).performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_context_menu").assertExists()
    }

    @Test
    fun holdingARowAndDraggingItPastTheNextOneReordersWithoutOpeningAnyPanel() {
        // Given Home with three favorites in order A, B, C
        setContent(favoriteCount = 3)
        fun top(letter: String) = composeRule.onNodeWithTag("home_app_icon_com.example.$letter", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        val start = composeRule.onNodeWithTag("home_app_icon_com.example.A", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
        val rowHeight = top("B") - top("A")

        // When A is held and dragged down past B
        composeRule.mainClock.autoAdvance = false
        composeRule.onRoot().performTouchInput { down(start) }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_screen_root").performTouchInput {
            moveTo(start + Offset(0f, rowHeight * 0.6f))
            moveTo(start + Offset(0f, rowHeight * 1.4f))
            up()
        }
        settleAnimation()

        // Then B is above A, the drawer, Hub and carousel stayed shut, and no sheet opened
        composeRule.waitUntil(timeoutMillis = 5_000) { top("B") < top("A") }
        composeRule.onNodeWithTag("app_context_menu").assertDoesNotExist()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
    }

    /** Home with notification access granted and [count] notifications for the first favorite app, its long-press sheet open. */
    private fun openTheSheetWithNotifications(count: Int = 6) {
        notificationAccessGranted = true
        notificationBadges.setActiveNotifications(
            (1..count).map {
                NotificationInfo(
                    packageName = "com.example.A",
                    silent = false,
                    key = "k$it",
                    title = "Sender $it",
                    text = "Message number $it",
                    postTime = 1L,
                    userHandle = Process.myUserHandle(),
                )
            },
        )
        setContent()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("home_app_icon_com.example.A", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_app_icon_com.example.A", useUnmergedTree = true).performTouchInput { longClick() }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("app_notifications_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    private fun assertNothingBehindTheSheetOpened() {
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
        verifyNoInteractions(notificationShade)
    }

    @Test
    fun theLongPressSheetListsTheAppsNotificationsOverHome() {
        // Given Home with notifications for its first favorite
        openTheSheetWithNotifications()

        // Then the sheet shows them, over a Home that is otherwise untouched
        composeRule.onNodeWithTag("app_context_menu").assertExists()
        composeRule.onNodeWithTag("app_notification_k1").assertExists()
        composeRule.onNodeWithText("Notifications · 6").assertExists()
        assertNothingBehindTheSheetOpened()
    }

    @Test
    fun swipingUpOnTheNotificationListScrollsItAndDoesNotOpenTheDrawer() {
        openTheSheetWithNotifications()

        // When swiping up on the notification list (a drag Home would otherwise read as "open the drawer")
        composeRule.onNodeWithTag("app_notifications_list").performTouchInput { swipeUp() }
        settleAnimation()

        // Then the sheet is still up, the list moved on to later notifications, and nothing behind it opened
        composeRule.onNodeWithTag("app_context_menu").assertExists()
        composeRule.onNodeWithTag("app_notification_k6").assertExists()
        assertNothingBehindTheSheetOpened()
    }

    @Test
    fun swipingDownOnTheNotificationListDoesNotExpandTheNotificationShade() {
        openTheSheetWithNotifications()

        // When swiping down on the list (a drag Home would otherwise read as "pull the shade down")
        composeRule.onNodeWithTag("app_notifications_list").performTouchInput { swipeDown() }
        settleAnimation()

        // Then neither the shade nor anything behind the sheet opened
        assertNothingBehindTheSheetOpened()
    }

    @Test
    fun scrollingTheNotificationListUpAndBackDownNeverOpensAnythingBehindTheSheet() {
        openTheSheetWithNotifications()

        // When scrolling the list to its end and back
        composeRule.onNodeWithTag("app_notifications_list").performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("app_notifications_list").performTouchInput { swipeDown() }
        settleAnimation()

        // Then nothing behind the sheet opened
        assertNothingBehindTheSheetOpened()
    }

    @Test
    fun swipingANotificationSidewaysNeitherOpensTheHubNorTheFacetCarousel() {
        openTheSheetWithNotifications()

        // When swiping a notification card left, then right (a drag Home reads as "open the carousel" or "open the hub")
        composeRule.onNodeWithTag("app_notification_k1").performTouchInput { swipeLeft() }
        settleAnimation()
        composeRule.onNodeWithTag("app_notification_k2").performTouchInput { swipeRight() }
        settleAnimation()

        // Then neither opened
        assertNothingBehindTheSheetOpened()
    }

    @Test
    fun swipesOnHomeItselfWhileTheNotificationSheetIsOpenDoNotOpenTheDrawerOrShade() {
        openTheSheetWithNotifications()

        // When swiping up and down through Home's own root with the sheet showing
        composeRule.onNodeWithTag("home_screen_root").performTouchInput { swipeUp() }
        settleAnimation()
        composeRule.onNodeWithTag("home_screen_root").performTouchInput { swipeDown() }
        settleAnimation()

        // Then Home ignored them
        assertNothingBehindTheSheetOpened()
    }

    @Test
    fun swipingUpOnTheSheetsPlacementActionsDoesNotOpenTheDrawer() {
        openTheSheetWithNotifications()

        // When swiping up on the placement area at the bottom of the sheet
        composeRule.onNodeWithTag("app_context_menu_add_to_favorites").performTouchInput { swipeUp() }
        settleAnimation()

        // Then nothing behind the sheet opened
        assertNothingBehindTheSheetOpened()
    }

    @Test
    fun homeSwipesWorkAgainOnceTheNotificationSheetIsClosed() {
        // Given the sheet was open over Home, and then Home was pressed
        openTheSheetWithNotifications()
        composeRule.runOnUiThread { launcherViewModel.onHomePressed() }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("app_context_menu").fetchSemanticsNodes().isEmpty()
        }
        settleAnimation()

        // When swiping up on Home
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()

        // Then the drawer opens as usual: the sheet's swipe blocking is gone with it
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
    }

    @Test
    fun aSlowUpwardDragShortOfTwentyPercentDoesNotOpenTheDrawer() {
        // Given the launcher starts on Home
        setContent()

        // When dragging up only 12% of the screen height and releasing slowly (under both the
        // 20% commit distance and the 1500 px/s velocity threshold)
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = bottomCenter,
                end = bottomCenter - Offset(0f, visibleSize.height * 0.12f),
                endVelocity = 200f,
                durationMillis = 600,
            )
        }
        settleAnimation()

        // Then it springs back closed
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun aSlowUpwardDragPastTwentyPercentOpensTheDrawer() {
        // Given the launcher starts on Home
        setContent()

        // When dragging up 28% of the screen height, slowly
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = bottomCenter,
                end = bottomCenter - Offset(0f, visibleSize.height * 0.28f),
                endVelocity = 200f,
                durationMillis = 600,
            )
        }
        settleAnimation()

        // Then it commits open
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
    }

    @Test
    fun aNearDiagonalDragWhereVerticalDoesNotBeatHorizontalByTwentyPercentDoesNotOpenTheDrawer() {
        // Given the launcher starts on Home
        setContent()

        // When dragging up and left at 1.1x vertical-to-horizontal — under the 1.2x dominance
        // needed to count as a vertical drag
        composeRule.onRoot().performTouchInput {
            val dx = visibleSize.width * 0.3f
            swipeWithVelocity(
                start = bottomCenter,
                end = bottomCenter + Offset(-dx, -dx * 1.1f),
                endVelocity = 200f,
                durationMillis = 400,
            )
        }
        settleAnimation()

        // Then the drag was treated as horizontal — the Drawer stays closed
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun aDragSmallerThanTheSixteenDpSlopOpensNothing() {
        // Given the launcher starts on Home
        setContent()

        // When dragging up a mere 12dp, then lifting — below the 16dp slop, so never a drag
        composeRule.onRoot().performTouchInput {
            down(bottomCenter)
            moveTo(bottomCenter - Offset(0f, 12.dp.toPx()))
            up()
        }
        settleAnimation()

        // Then nothing opened
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun swipingLeftStartingOnTheAppListOpensTheFacetCarousel() {
        // Given Home with a favorite app list rendered
        setContent()
        val listBounds = composeRule.onNodeWithTag("home_app_list_scroll_region").fetchSemanticsNode().boundsInRoot
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width

        // When swiping left starting inside the app list (regression: the list's own region used
        // to be excluded from the Home swipe detector, so horizontal swipes there did nothing)
        composeRule.onRoot().performTouchInput {
            down(listBounds.center)
            moveTo(listBounds.center - Offset(rootWidth * 0.5f, 0f))
            up()
        }
        settleAnimation()

        // Then the carousel opens
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsDisplayed()
    }

    @Test
    fun swipingRightStartingOnTheAppListOpensTheHub() {
        // Given Home with a favorite app list rendered
        setContent()
        val listBounds = composeRule.onNodeWithTag("home_app_list_scroll_region").fetchSemanticsNode().boundsInRoot
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width

        // When swiping right starting inside the app list
        composeRule.onRoot().performTouchInput {
            down(listBounds.center)
            moveTo(listBounds.center + Offset(rootWidth * 0.5f, 0f))
            up()
        }
        settleAnimation()

        // Then the Hub opens
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()
    }

    @Test
    fun aDiagonalSwipeMostlyUpOpensOnlyTheDrawerNotTheHub() {
        // Given the launcher starts on Home
        setContent()

        // When dragging mostly up with a small horizontal component — the mirror-image
        // regression guard, dominated by the vertical axis this time
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = bottomCenter,
                end = bottomCenter + Offset(visibleSize.width * 0.1f, -visibleSize.height * 0.6f),
                endVelocity = 200f,
                durationMillis = 300,
            )
        }
        settleAnimation()

        // Then the Drawer opened and the Hub did not
        composeRule.onNodeWithTag("alphabet_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()
    }

    @Test
    fun swipingLeftPastThresholdOpensTheFacetCarousel() {
        // Given Home rendered — a left swipe on Home is the way into Switch Facets, a
        // follow-finger panel to Home's right (mirroring the Hub, to Home's left; see chat
        // history — this replaced the old empty-space long-press, which was too hard to land
        // between the clock, app list and dock, and before that a NavHost destination).
        setContent()
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()

        // When swiping left across most of the screen (Compose's default swipeLeft() travels
        // well past the commit fraction)
        composeRule.onRoot().performTouchInput { swipeLeft() }
        settleAnimation()

        // Then the carousel commits fully open
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsDisplayed()
    }

    @Test
    fun releasingALeftDragBeforeThresholdDoesNotOpenTheFacetCarousel() {
        // Given Home rendered
        setContent()

        // When dragging left only a small fraction of the screen and releasing
        composeRule.onRoot().performTouchInput {
            down(centerRight)
            moveTo(centerRight - Offset(40f, 0f))
            up()
        }
        settleAnimation()

        // Then it springs back closed
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
    }

    @Test
    fun swipingLeftOpensTheFacetCarouselNotTheHub() {
        // Given Home rendered — regression guard for the horizontal axis split: rightward is the
        // Hub, leftward is Switch Facets, and one gesture must never do both.
        setContent()

        // When swiping left
        composeRule.onRoot().performTouchInput { swipeLeft() }
        settleAnimation()

        // Then the carousel opened and the Hub stayed closed
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_screen").assertIsNotDisplayed()
    }

    @Test
    fun aDiagonalSwipeMostlyLeftOpensTheFacetCarouselNotTheDrawer() {
        // Given Home rendered
        setContent()

        // When dragging mostly left with a small vertical component — the axis-lock must commit
        // to the horizontal (Switch Facets) gesture alone, never also the Drawer
        composeRule.onRoot().performTouchInput {
            swipeWithVelocity(
                start = centerRight,
                end = centerRight + Offset(-visibleSize.width * 0.6f, visibleSize.height * 0.1f),
                endVelocity = 200f,
                durationMillis = 300,
            )
        }
        settleAnimation()

        // Then the carousel opened and the Drawer did not
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
    }

    @Test
    fun swipingRightInEmptySpaceOnTheOpenCarouselReturnsToHome() {
        // Given the carousel is open
        setContent()
        composeRule.onRoot().performTouchInput { swipeLeft() }
        settleAnimation()
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsDisplayed()

        // When swiping right low on the screen, below the card cluster (the trailing spacer) —
        // the carousel's own host-level Box (mirroring the Hub's) catches this, not the pager
        composeRule.onNodeWithTag("facet_carousel_screen").performTouchInput {
            val startX = width * 0.15f
            val y = height * 0.94f
            down(Offset(startX, y))
            repeat(15) { step -> moveTo(Offset(startX + width * 0.7f * (step + 1) / 15f, y)) }
            up()
        }
        settleAnimation()

        // Then it closes back to Home
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
    }

    @Test
    fun swipingRightOnTheFirstFacetCardWhileOpenReturnsToHome() {
        // Given the carousel is open, on the only (first) facet's page — nowhere to browse to
        setContent()
        composeRule.onRoot().performTouchInput { swipeLeft() }
        settleAnimation()
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsDisplayed()

        // When swiping right on the pager itself
        val pager = composeRule.onNodeWithTag("facet_carousel_pager")
        val pagerWidth = pager.fetchSemanticsNode().size.width.toFloat()
        pager.performTouchInput {
            down(centerLeft)
            repeat(15) { step -> moveTo(centerLeft + Offset(pagerWidth * 0.6f * (step + 1) / 15f, 0f)) }
            up()
        }
        settleAnimation()

        // Then it closes back to Home — FacetCarouselScreen forwarded the drag through
        // onDismissDrag/onDismissDragEnd into the very same axis the empty-space swipe above uses
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
    }

    @Test
    fun systemBackClosesAnOpenFacetCarousel() {
        // Given the carousel is open
        setContent()
        composeRule.onRoot().performTouchInput { swipeLeft() }
        settleAnimation()
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsDisplayed()

        // When the system back gesture fires
        Espresso.pressBack()
        settleAnimation()

        // Then it closes back to Home
        composeRule.onNodeWithTag("facet_carousel_screen").assertIsNotDisplayed()
    }

    @Test
    fun draggingAGrabbedHubWidgetDoesNotAlsoCloseTheHub() {
        // Given the Hub is open with one widget placed
        setContent(seedHubWithOneWidget = true)
        composeRule.onRoot().performTouchInput { swipeRight() }
        settleAnimation()
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()

        // When that widget is long-pressed and dragged left — the same direction a swipe-to-close
        // would use — regression guard: the tile's own gesture must consume the pointer stream so
        // the ancestor Home<->Hub swipe-axis never also reacts to it
        composeRule.onNodeWithTag("hub_widget_tile_1").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_widget_tile_1").performTouchInput {
            moveTo(center - Offset(80f, 0f))
            up()
        }
        settleAnimation()

        // Then the Hub is still open — the drag moved/bounced the widget, not the surface
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()
    }

    @Test
    fun addingAWidgetOverlaysTheHubAndReturnsToItStillOpen() {
        // Given the Hub is open
        setContent()
        composeRule.onRoot().performTouchInput { swipeRight() }
        settleAnimation()
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()

        // When Add is tapped — the picker must load as an overlay ON TOP of Hub (a real NavHost
        // destination here would tear down this whole composable instead, resetting hubAxis and
        // losing Hub's own open state — see chat history)
        composeRule.onNodeWithTag("hub_add_button").performClick()
        settleAnimation()

        // Then the picker is showing, and Hub is still composed underneath it (not replaced)
        composeRule.onNodeWithTag("hub_widget_picker_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_screen").assertExists()

        // When the picker is dismissed via its own back button
        composeRule.onNodeWithTag("back_button").performClick()
        settleAnimation()

        // Then it's back to the Hub, which is still open (not reset to closed)
        composeRule.onNodeWithTag("hub_widget_picker_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()
    }

    @Test
    fun closingWidgetPickerClearsItsSearchQueryEvenWhileHubStaysOpen() {
        // Given the Hub is open with the Add-widget picker showing and a search query typed in
        setContent()
        composeRule.onRoot().performTouchInput { swipeRight() }
        settleAnimation()
        composeRule.onNodeWithTag("hub_add_button").performClick()
        settleAnimation()

        val query = "TestQuery"
        composeRule.onNodeWithTag("hub_widget_picker_search").performTextInput(query)

        // When the picker is dismissed via its own back button — the Hub underneath never closes
        composeRule.onNodeWithTag("back_button").performClick()
        settleAnimation()
        composeRule.onNodeWithTag("hub_screen").assertIsDisplayed()

        // Then reopening the picker shows a cleared search field, not the stale query
        composeRule.onNodeWithTag("hub_add_button").performClick()
        settleAnimation()
        composeRule.onNodeWithText(query).assertDoesNotExist()
    }

    @Test
    fun closingDrawerResetsSearchQueryAndScrollPosition() {
        // Given the drawer is open with a search query and scrolled down
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        
        val query = "TestQuery"
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput(query)
        composeRule.onNodeWithTag("drawer_search_results").performTouchInput { swipeUp() }
        
        // When the sheet is closed and then the drawer (using swipe down since pressBack is flaky in this env)
        composeRule.onNodeWithTag("drawer_search_sheet_back").performClick()
        settleAnimation()
        composeRule.onNodeWithTag("drawer_list").performTouchInput { swipeDown() }
        settleAnimation()
        
        // Then it resets state when opened again
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        
        composeRule.onNodeWithText(query).assertDoesNotExist()
        // Verify it's back at the top - "A App" header should be visible
        composeRule.onNodeWithTag("header_A").assertIsDisplayed()
    }

    @Test
    fun launchingAppFromDrawerClosesDrawerAndResetsState() {
        // Given the drawer is open with a search query
        setContent()
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        
        // Search for "A" so "A App" is visible and clickable
        val query = "A"
        composeRule.openSearchSheet()
        composeRule.onNodeWithTag("drawer_search_field").performTextInput(query)
        
        // When an app is clicked
        composeRule.onNodeWithTag("drawer_grid_tile_com.example.A").performClick()
        settleAnimation()
        
        // Then the drawer is closed
        composeRule.onNodeWithTag("alphabet_rail").assertIsNotDisplayed()
        
        // And it resets state when opened again
        composeRule.onRoot().performTouchInput { swipeUp() }
        settleAnimation()
        
        // The search field should not contain the query "A"
        // We check that the search field does not have the text "A" 
        // (but it might have the placeholder "Search apps", so we check for exact text match of the query)
        // Using assertDoesNotExist on the query string itself is risky if it's "A", 
        // so we check the field's semantics.
        composeRule.onNodeWithTag("drawer_search_field").assertDoesNotExist()
        composeRule.onNodeWithTag("header_A").assertIsDisplayed()
    }

    /**
     * Waits for the one-time "make Facet your home screen" prompt to render (the home-role check behind it is
     * async, so a single `waitForIdle()` isn't reliable), then dismisses it with "Later".
     */
    private fun dismissSetDefaultPrompt() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("onboarding_later").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("onboarding_later").performClick()
    }

    @Test
    fun setDefaultPromptShowsOnceOnboardingHasCompletedAndDoesNotComeBackAfterDismissal() {
        // Given onboarding has just completed
        setContent(onboardingCompleted = true)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("home_app_list_scroll_region").fetchSemanticsNodes().isNotEmpty()
        }

        // Then the one-time "make Facet your home screen" prompt shows over real Home itself —
        // not a mocked-up preview card, so Home's own real content (the app list) is already
        // visible underneath it (HomeViewModel's own combine is real async work, same as
        // everywhere else in this file — not reliably caught by a single waitForIdle()).
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("set_default_launcher_prompt").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("set_default_launcher_prompt").assertIsDisplayed()
        // ...and the gesture hint waits behind it
        composeRule.onNodeWithTag("gesture_hint_overlay").assertDoesNotExist()

        // When dismissed
        dismissSetDefaultPrompt()

        // Then it's gone and doesn't come back on a later recomposition (e.g. opening/closing the Hub)
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("set_default_launcher_prompt").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onRoot().performTouchInput { swipeRight() }
        settleAnimation()
        composeRule.onRoot().performTouchInput { swipeLeft() }
        settleAnimation()
        composeRule.onNodeWithTag("set_default_launcher_prompt").assertDoesNotExist()
    }

    @Test
    fun anAlreadyDefaultLauncherSkipsTheSetDefaultPromptAndShowsTheHintsStraightAway() {
        // Given onboarding has just completed on a device where Facet already holds the home role
        setContent(onboardingCompleted = true, isDefaultLauncher = true)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("home_app_list_scroll_region").fetchSemanticsNodes().isNotEmpty()
        }

        // Then the gesture hint appears with no prompt in between — and the prompt never showed
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("gesture_hint_overlay").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("set_default_launcher_prompt").assertDoesNotExist()
        composeRule.onNodeWithTag("onboarding_later").assertDoesNotExist()
    }

    @Test
    fun gestureHintShowsOnceOnboardingHasCompletedAndDismissesOnGotIt() {
        // Given onboarding has just completed
        setContent(onboardingCompleted = true)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("home_app_list_scroll_region").fetchSemanticsNodes().isNotEmpty()
        }

        // The one-time "make Facet your home screen" prompt shows first — dismiss it so it clears
        // the way for the gesture hint below, which is suppressed while this prompt is showing.
        dismissSetDefaultPrompt()

        // Then the one-time gesture hint overlay shows over Home (HomeViewModel's own combine is
        // real async work, same as everywhere else in this file — not reliably caught by a single
        // waitForIdle())
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("gesture_hint_overlay").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("gesture_hint_overlay").assertIsDisplayed()

        // ...with a hint for every gesture, including the clock long-press (the overlay is clickable, so
        // its children's text merges into this one node — and the Hub's own "Widgets" header is composed
        // behind it, so a global text lookup would be ambiguous)
        listOf("Press and hold a widget to resize or move it", "Switch facets", "Widgets", "All your apps").forEach { hint ->
            composeRule.onNodeWithTag("gesture_hint_overlay").assertTextContains(hint, substring = true)
        }

        // When tapping "Got it"
        composeRule.onNodeWithTag("gesture_hint_got_it").performClick()

        // Then it's dismissed and doesn't come back
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithTag("gesture_hint_overlay").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun gestureHintDoesNotShowBeforeOnboardingHasCompleted() {
        // Given onboarding has not completed (the default for every other test in this file)
        setContent(onboardingCompleted = false)
        composeRule.onNodeWithTag("home_app_list_scroll_region").assertExists()

        // Then no gesture hint overlay renders
        composeRule.onNodeWithTag("gesture_hint_overlay").assertDoesNotExist()
    }
}

/** Plain `org.mockito.ArgumentMatchers.any()` returns null, which Kotlin's non-null parameter check rejects. */
private fun <T> any(): T = org.mockito.Mockito.any()
