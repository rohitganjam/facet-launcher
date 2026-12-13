package com.facetlauncher.app.ui.navigation

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.NO_ACTIVE_FACET_ID
import com.facetlauncher.app.data.model.ProReason
import com.facetlauncher.app.ui.appicon.AppIconEditorViewModel
import com.facetlauncher.app.ui.appicon.CustomIconsScreen
import com.facetlauncher.app.ui.appicon.LocalAppIconEditor
import com.facetlauncher.app.ui.components.AppHider
import com.facetlauncher.app.ui.components.GlassBackgroundPrompt
import com.facetlauncher.app.ui.components.LocalAppHider
import com.facetlauncher.app.ui.components.LocalGlassBackgroundPrompt
import com.facetlauncher.app.ui.dock.DockAppPickerScreen
import com.facetlauncher.app.ui.drawer.DrawerViewModel
import com.facetlauncher.app.ui.facets.FacetSettingsScreen
import com.facetlauncher.app.ui.facets.FavoritesPickerScreen
import com.facetlauncher.app.ui.facets.ManageFacetsScreen
import com.facetlauncher.app.ui.hidden.HiddenAppsRoute
import com.facetlauncher.app.ui.home.clock.ClockStyleGalleryRoute
import com.facetlauncher.app.ui.home.stack.ClockStackScreen
import com.facetlauncher.app.ui.launcher.HomeDrawerRoute
import com.facetlauncher.app.ui.launcher.LauncherViewModel
import com.facetlauncher.app.ui.pro.FacetProScreen
import com.facetlauncher.app.ui.settings.AccessibilityAccessExplanationScreen
import com.facetlauncher.app.ui.settings.AppDrawerSettingsScreen
import com.facetlauncher.app.ui.settings.SearchSettingsScreen
import com.facetlauncher.app.ui.settings.AppearanceSettingsScreen
import com.facetlauncher.app.ui.settings.ClockAccessoriesNavigation
import com.facetlauncher.app.ui.settings.ClockAccessoriesScreen
import com.facetlauncher.app.ui.settings.DockSettingsScreen
import com.facetlauncher.app.ui.settings.EditGroupsScreen
import com.facetlauncher.app.ui.settings.FolderAppPickerScreen
import com.facetlauncher.app.ui.settings.FolderDetailScreen
import com.facetlauncher.app.ui.settings.FoldersSettingsScreen
import com.facetlauncher.app.ui.settings.FontsScreen
import com.facetlauncher.app.ui.settings.GesturesScreen
import com.facetlauncher.app.ui.settings.GlassBackgroundPromptViewModel
import com.facetlauncher.app.ui.settings.GroupAppPickerScreen
import com.facetlauncher.app.ui.settings.HomeAppsListSettingsScreen
import com.facetlauncher.app.ui.settings.IconsScreen
import com.facetlauncher.app.ui.settings.LicenseTextScreen
import com.facetlauncher.app.ui.settings.LicensesScreen
import com.facetlauncher.app.ui.settings.NotificationAccessExplanationScreen
import com.facetlauncher.app.ui.settings.NotificationSettingsScreen
import com.facetlauncher.app.ui.settings.OrientationAlignmentScreen
import com.facetlauncher.app.ui.settings.PermissionsScreen
import com.facetlauncher.app.ui.settings.SettingsScreen
import com.facetlauncher.app.ui.settings.ThemesAndColorsScreen
import com.facetlauncher.app.ui.settings.UnitsAndLocationNavigation
import com.facetlauncher.app.ui.settings.UnitsAndLocationScreen
import com.facetlauncher.app.ui.settings.WallpaperCaptureScreen
import com.facetlauncher.app.ui.settings.WallpaperScreen
import com.facetlauncher.app.ui.settings.WeatherLocationScreen
import com.facetlauncher.app.ui.settings.WhatsNewScreen
import com.facetlauncher.app.ui.settings.automation.FacetAutomationScreen
import com.facetlauncher.app.ui.settings.backup.BackupRestoreScreen
import com.facetlauncher.app.ui.settings.openIconPackSearch
import com.facetlauncher.app.ui.theme.FACET_TRANSITION_DURATION_MS
import com.facetlauncher.app.ui.theme.FacetTransitionEasing
import com.facetlauncher.app.ui.theme.UnscaledTypography
import kotlinx.collections.immutable.ImmutableList

/**
 * [NavHostController.popBackStack] pops the current (start) destination too once nothing else
 * remains, leaving `currentDestination == null` rather than safely no-op'ing — a real hazard
 * here since a single swipe-to-close gesture can cross the close threshold more than once
 * (many synthetic/physical touch-move events per gesture), firing this callback repeatedly.
 * Guard by only popping when there's actually somewhere to go back to.
 */
fun NavHostController.popBackStackSafely() {
    if (previousBackStackEntry != null) popBackStack()
}

/** For two screens that link to each other: goes back to [routePattern] if it is the screen just left, so Back never loops. */
fun NavHostController.navigateOrReturnTo(routePattern: String, route: String) {
    if (previousBackStackEntry?.destination?.route == routePattern) popBackStack() else navigate(route)
}

/**
 * Single navigation graph for the whole app. Home and Drawer are merged into one route
 * ([HomeDrawerRoute]) rather than two separate destinations — their open/close transition is
 * a continuous follow-finger drag, which `NavHost`'s declarative enter/exit transitions can't
 * drive; see `HomeDrawerRoute` for the full rationale. Every other screen (Settings, pickers,
 * Facets) stays a real `NavHost` destination, reached from Home the same way as before.
 */
// The nav graph: one `composable(...)` entry per destination, so its length is the destination count.
// Home's route takes the same LauncherViewModel the host reacts to.
@Suppress("LongMethod", "ViewModelForwarding")
@Composable
fun FacetNavHost(
    apps: ImmutableList<AppInfo>,
    onAppClick: (AppInfo) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    launcherViewModel: LauncherViewModel = hiltViewModel(),
    promptViewModel: GlassBackgroundPromptViewModel = hiltViewModel(),
) {
    val animationSpec = tween<IntOffset>(durationMillis = FACET_TRANSITION_DURATION_MS, easing = FacetTransitionEasing)

    val rise = remember { RisingSettingsTransitions() }
    val keptHome = remember { KeptHomeState() }

    LaunchedEffect(launcherViewModel) {
        launcherViewModel.homePressedEvent.collect {
            navController.popBackStack(FacetDestinations.HOME, inclusive = false)
        }
    }

    val needsCopy by promptViewModel.needsCopy.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        promptViewModel.onResumed()
        onPauseOrDispose { }
    }
    val glassPrompt = remember(needsCopy, navController) {
        GlassBackgroundPrompt(
            needsCopy = needsCopy,
            onChooseImage = { navController.navigate(FacetDestinations.WALLPAPER) },
            onDecline = promptViewModel::decline,
        )
    }
    CompositionLocalProvider(LocalGlassBackgroundPrompt provides glassPrompt) {
        Box(modifier.onGloballyPositioned { keptHome.origin = it.positionInRoot() }) {
            // Under the graph, so a screen that rose from Home slides off a Home that is already there.
            KeptHome(keptHome, navController) {
                HomeDestination(apps, onAppClick, navController, launcherViewModel)
            }
            NavHost(
                navController = navController,
                startDestination = FacetDestinations.HOME,
                modifier = Modifier.fillMaxSize(),
                // Pure slide, no crossfade: the window shows the wallpaper through any partially-transparent
                // layer, so a fading-out screen briefly reveals it — reads as a flash of Home. Two opaque
                // screens sliding past each other always cover the full width, so there's nothing to bleed.
                // (Switch Facets no longer lives here — it's a follow-finger panel inside HomeDrawerRoute
                // itself now, like the Hub; see chat history.)
                enterTransition = { rise.enter(this) ?: slideInHorizontally(initialOffsetX = { it }, animationSpec = animationSpec) },
                exitTransition = { rise.exit(this) ?: slideOutHorizontally(targetOffsetX = { -it }, animationSpec = animationSpec) },
                popEnterTransition = { rise.popEnter(this) ?: slideInHorizontally(initialOffsetX = { -it }, animationSpec = animationSpec) },
                popExitTransition = { rise.popExit(this) ?: slideOutHorizontally(targetOffsetX = { it }, animationSpec = animationSpec) },
                // Back gesture: without these Navigation defaults to a scale-down "zoom out" for every screen.
                predictivePopEnterTransition = { rise.popEnter(this) ?: slideInHorizontally(initialOffsetX = { -it }, animationSpec = animationSpec) },
                predictivePopExitTransition = { rise.popExit(this) ?: slideOutHorizontally(targetOffsetX = { it }, animationSpec = animationSpec) },
            ) {
                composable(FacetDestinations.HOME) { HomePlaceholder(keptHome) }
                settingsComposable(FacetDestinations.SETTINGS) {
                    SettingsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onViewFacets = { navController.navigate(FacetDestinations.FACET_MANAGE) },
                        onViewFacetAutomation = { navController.navigate(FacetDestinations.FACET_AUTOMATION) },
                        onViewActiveFacetSettings = { facetId -> navController.navigate(FacetDestinations.facetSettings(facetId)) },
                        onViewFacetPro = { navController.navigate(FacetDestinations.facetPro(ProReason.ABOUT)) },
                        onNavigateToAppearance = { navController.navigate(FacetDestinations.APPEARANCE_SETTINGS) },
                        onNavigateToWallpaper = { navController.navigate(FacetDestinations.WALLPAPER) },
                        onNavigateToAppDrawerSettings = { navController.navigate(FacetDestinations.APP_DRAWER_SETTINGS) },
                        onNavigateToFolders = { navController.navigate(FacetDestinations.FOLDERS_SETTINGS) },
                        onNavigateToGestures = { navController.navigate(FacetDestinations.GESTURES) },
                        onNavigateToWeatherSettings = { navController.navigate(FacetDestinations.UNITS_AND_LOCATION) },
                        onNavigateToPermissions = { navController.navigate(FacetDestinations.PERMISSIONS) },
                        onNavigateToBackupRestore = { navController.navigate(FacetDestinations.BACKUP_RESTORE) },
                        onNavigateToWhatsNew = { navController.navigate(FacetDestinations.WHATS_NEW) },
                        onNavigateToLicenses = { navController.navigate(FacetDestinations.LICENSES) },
                    )
                }
                settingsComposable(FacetDestinations.WALLPAPER) { entry ->
                    val pickScreenshot by entry.savedStateHandle.getStateFlow(PICK_SCREENSHOT_KEY, false).collectAsStateWithLifecycle()
                    WallpaperScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenCapture = { navController.navigate(FacetDestinations.WALLPAPER_CAPTURE) },
                        pickScreenshotRequested = pickScreenshot,
                        onPickScreenshotConsume = { entry.savedStateHandle[PICK_SCREENSHOT_KEY] = false },
                        onOpenFacetPro = { reason -> navController.navigate(FacetDestinations.facetPro(reason)) },
                    )
                }
                // Not a settings screen: no background of its own, so the window's wallpaper shows through.
                composable(FacetDestinations.WALLPAPER_CAPTURE) {
                    WallpaperCaptureScreen(
                        onDone = { navController.popBackStackSafely() },
                        onChooseScreenshot = {
                            // Opened from Home's pill there is no wallpaper page behind this: go to it, and ask it to open the picker.
                            if (navController.previousBackStackEntry?.destination?.route != FacetDestinations.WALLPAPER) {
                                navController.popBackStackSafely()
                                navController.navigate(FacetDestinations.WALLPAPER)
                                navController.currentBackStackEntry?.savedStateHandle?.set(PICK_SCREENSHOT_KEY, true)
                            } else {
                                navController.previousBackStackEntry?.savedStateHandle?.set(PICK_SCREENSHOT_KEY, true)
                                navController.popBackStackSafely()
                            }
                        },
                        onReturn = { navController.popBackStackSafely() },
                    )
                }
                settingsComposable(FacetDestinations.LICENSES) {
                    LicensesScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenLicense = { id -> navController.navigate(FacetDestinations.licenseText(id)) },
                    )
                }
                settingsComposable(
                    FacetDestinations.LICENSE_TEXT,
                    arguments = listOf(navArgument("licenseId") { type = NavType.StringType }),
                ) {
                    LicenseTextScreen(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(FacetDestinations.BACKUP_RESTORE) {
                    BackupRestoreScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenFacetAutomation = { navController.navigate(FacetDestinations.FACET_AUTOMATION) },
                    )
                }
                settingsComposable(FacetDestinations.WHATS_NEW) {
                    WhatsNewScreen(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(FacetDestinations.APPEARANCE_SETTINGS) {
                    AppearanceSettingsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onNavigateToThemesAndColors = { navController.navigate(FacetDestinations.THEMES_AND_COLORS) },
                        onNavigateToFonts = { navController.navigate(FacetDestinations.FONTS) },
                        onNavigateToIcons = { navController.navigate(FacetDestinations.ICONS) },
                    )
                }
                settingsComposable(
                    FacetDestinations.CLOCK_ACCESSORIES,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType; defaultValue = NO_ACTIVE_FACET_ID }),
                ) { backStackEntry ->
                    val facetId = backStackEntry.arguments?.getLong("facetId") ?: NO_ACTIVE_FACET_ID
                    ClockAccessoriesScreen(
                        navigation = ClockAccessoriesNavigation(
                            onBack = { navController.popBackStackSafely() },
                            onOpenWeatherSettings = { navController.navigate(FacetDestinations.UNITS_AND_LOCATION) },
                        ),
                    )
                }
                settingsComposable(FacetDestinations.UNITS_AND_LOCATION) {
                    UnitsAndLocationScreen(
                        navigation = UnitsAndLocationNavigation(
                            onBack = { navController.popBackStackSafely() },
                            onOpenLocation = { navController.navigate(FacetDestinations.WEATHER_LOCATION) },
                            onOpenPermissions = { navController.navigate(FacetDestinations.PERMISSIONS) },
                        ),
                    )
                }
                settingsComposable(FacetDestinations.WEATHER_LOCATION) {
                    WeatherLocationScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenPermissions = { navController.navigate(FacetDestinations.PERMISSIONS) },
                    )
                }
                settingsComposable(FacetDestinations.THEMES_AND_COLORS) {
                    ThemesAndColorsScreen(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(FacetDestinations.FONTS) {
                    FontsScreen(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(FacetDestinations.ICONS) {
                    IconsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenCustomIcons = { navController.navigate(FacetDestinations.CUSTOM_ICONS) },
                    )
                }
                settingsComposable(FacetDestinations.CUSTOM_ICONS) {
                    CustomIconsScreen(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(
                    FacetDestinations.DOCK_SETTINGS,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType; defaultValue = NO_ACTIVE_FACET_ID }),
                ) { backStackEntry ->
                    val facetId = backStackEntry.arguments?.getLong("facetId") ?: NO_ACTIVE_FACET_ID
                    DockSettingsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onAddDockApp = { navController.navigate(FacetDestinations.dockPicker(facetId)) },
                    )
                }
                settingsComposable(
                    FacetDestinations.HOME_APPS_LIST_SETTINGS,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType; defaultValue = NO_ACTIVE_FACET_ID }),
                ) { backStackEntry ->
                    val facetId = backStackEntry.arguments?.getLong("facetId") ?: NO_ACTIVE_FACET_ID
                    HomeAppsListSettingsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onEditFavorites = { navController.navigate(FacetDestinations.favoritesPicker(facetId)) },
                        onOpenOrientation = {
                            navController.navigateOrReturnTo(FacetDestinations.ORIENTATION_ALIGNMENT, FacetDestinations.orientationAlignment(facetId))
                        },
                    )
                }
                settingsComposable(
                    FacetDestinations.ORIENTATION_ALIGNMENT,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType; defaultValue = NO_ACTIVE_FACET_ID }),
                ) { backStackEntry ->
                    val facetId = backStackEntry.arguments?.getLong("facetId") ?: NO_ACTIVE_FACET_ID
                    OrientationAlignmentScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenAppsList = {
                            navController.navigateOrReturnTo(FacetDestinations.HOME_APPS_LIST_SETTINGS, FacetDestinations.homeAppsListSettings(facetId))
                        },
                    )
                }
                settingsComposable(FacetDestinations.APP_DRAWER_SETTINGS) {
                    AppDrawerSettingsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenEditGroups = { navController.navigate(FacetDestinations.EDIT_GROUPS) },
                        onOpenSearchSettings = { navController.navigate(FacetDestinations.SEARCH_SETTINGS) },
                    )
                }
                settingsComposable(FacetDestinations.SEARCH_SETTINGS) {
                    SearchSettingsScreen(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(
                    FacetDestinations.FACET_CLOCK_STYLE_GALLERY,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType }),
                ) {
                    ClockStyleGalleryRoute(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(FacetDestinations.PERMISSIONS) {
                    PermissionsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onNavigateToNotificationAccessExplanation = {
                            navController.navigate(FacetDestinations.NOTIFICATION_ACCESS_EXPLANATION)
                        },
                        onNavigateToAccessibilityAccessExplanation = {
                            navController.navigate(FacetDestinations.ACCESSIBILITY_ACCESS_EXPLANATION)
                        },
                    )
                }
                settingsComposable(FacetDestinations.GESTURES) {
                    GesturesScreen(
                        onBack = { navController.popBackStackSafely() },
                        onNavigateToAccessibilityAccessExplanation = {
                            navController.navigate(FacetDestinations.ACCESSIBILITY_ACCESS_EXPLANATION)
                        },
                    )
                }
                settingsComposable(FacetDestinations.ACCESSIBILITY_ACCESS_EXPLANATION) {
                    AccessibilityAccessExplanationScreen(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(
                    FacetDestinations.NOTIFICATION_SETTINGS,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType; defaultValue = NO_ACTIVE_FACET_ID }),
                ) {
                    NotificationSettingsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onNavigateToNotificationAccessExplanation = {
                            navController.navigate(FacetDestinations.NOTIFICATION_ACCESS_EXPLANATION)
                        },
                    )
                }
                settingsComposable(FacetDestinations.NOTIFICATION_ACCESS_EXPLANATION) {
                    NotificationAccessExplanationScreen(onBack = { navController.popBackStackSafely() })
                }
                settingsComposable(FacetDestinations.FOLDERS_SETTINGS) {
                    FoldersSettingsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenFolder = { folderId -> navController.navigate(FacetDestinations.folderDetail(folderId)) },
                    )
                }
                settingsComposable(
                    FacetDestinations.FOLDER_DETAIL,
                    arguments = listOf(navArgument("folderId") { type = NavType.LongType }),
                ) { backStackEntry ->
                    val folderId = checkNotNull(backStackEntry.arguments?.getLong("folderId"))
                    FolderDetailScreen(
                        onBack = { navController.popBackStackSafely() },
                        onAddToFolder = { navController.navigate(FacetDestinations.folderAppPicker(folderId)) },
                    )
                }
                settingsComposable(
                    FacetDestinations.FOLDER_APP_PICKER,
                    arguments = listOf(navArgument("folderId") { type = NavType.LongType }),
                ) {
                    FolderAppPickerScreen(
                        onDone = { navController.popBackStackSafely() },
                    )
                }
                settingsComposable(FacetDestinations.EDIT_GROUPS) {
                    EditGroupsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenGroupApps = { groupId -> navController.navigate(FacetDestinations.groupAppPicker(groupId)) },
                    )
                }
                settingsComposable(
                    FacetDestinations.GROUP_APP_PICKER,
                    arguments = listOf(navArgument("groupId") { type = NavType.LongType }),
                ) {
                    GroupAppPickerScreen(onDone = { navController.popBackStackSafely() })
                }
                settingsComposable(
                    FacetDestinations.DOCK_PICKER,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType; defaultValue = NO_ACTIVE_FACET_ID }),
                ) {
                    DockAppPickerScreen(
                        onDone = { navController.popBackStackSafely() },
                    )
                }
                settingsComposable(FacetDestinations.FACET_AUTOMATION) {
                    FacetAutomationScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenFacetPro = { reason -> navController.navigate(FacetDestinations.facetPro(reason)) },
                    )
                }
                settingsComposable(
                    FacetDestinations.FACET_PRO,
                    arguments = listOf(navArgument("reason") { type = NavType.StringType }),
                ) { entry ->
                    val reason = entry.arguments?.getString("reason")?.let { name -> ProReason.entries.firstOrNull { it.name == name } } ?: ProReason.ABOUT
                    FacetProScreen(
                        reason = reason,
                        onBack = { navController.popBackStackSafely() },
                        onAddFacet = { navController.navigate(FacetDestinations.FACET_MANAGE) },
                    )
                }
                settingsComposable(
                    FacetDestinations.CLOCK_STACK,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType; defaultValue = NO_ACTIVE_FACET_ID }),
                ) {
                    // The widget stack: reorder, configure, remove and add the clock and widgets on Home.
                    ClockStackScreen(
                        onBack = { navController.popBackStackSafely() },
                        onOpenFacetPro = { reason -> navController.navigate(FacetDestinations.facetPro(reason)) },
                        onOpenClockStyle = { facetId -> navController.navigate(FacetDestinations.facetClockStyleGallery(facetId)) },
                        onOpenClockAccessories = { facetId -> navController.navigate(FacetDestinations.clockAccessories(facetId)) },
                    )
                }
                settingsComposable(FacetDestinations.FACET_MANAGE) {
                    // Settings → Facets (and the carousel's Reorder button): a normal settings screen.
                    ManageFacetsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onEditFacet = { facetId -> navController.navigate(FacetDestinations.facetSettings(facetId)) },
                        onFacetApply = { navController.popBackStack(FacetDestinations.HOME, inclusive = false) },
                        onOpenFacetPro = { reason -> navController.navigate(FacetDestinations.facetPro(reason)) },
                        onOpenFacetAutomation = { navController.navigate(FacetDestinations.FACET_AUTOMATION) },
                    )
                }
                settingsComposable(
                    FacetDestinations.FACET_SETTINGS,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType }),
                ) {
                    FacetSettingsScreen(
                        onBack = { navController.popBackStackSafely() },
                        onNavigateToAppsList = { facetId -> navController.navigate(FacetDestinations.homeAppsListSettings(facetId)) },
                        onNavigateToDockSettings = { facetId -> navController.navigate(FacetDestinations.dockSettings(facetId)) },
                        onNavigateToWidgets = { facetId -> navController.navigate(FacetDestinations.clockStack(facetId)) },
                        onNavigateToNotifications = { facetId -> navController.navigate(FacetDestinations.notificationSettings(facetId)) },
                        onFacetApply = { navController.popBackStack(FacetDestinations.HOME, inclusive = false) },
                        onNavigateToHiddenApps = { facetId -> navController.navigate(FacetDestinations.hiddenApps(facetId)) },
                        onNavigateToOrientation = { facetId -> navController.navigate(FacetDestinations.orientationAlignment(facetId)) },
                    )
                }
                settingsComposable(
                    FacetDestinations.HIDDEN_APPS,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType }),
                ) {
                    HiddenAppsRoute(onClose = { navController.popBackStackSafely() }, onAppClick = onAppClick)
                }
                settingsComposable(
                    FacetDestinations.FAVORITES_PICKER,
                    arguments = listOf(navArgument("facetId") { type = NavType.LongType; defaultValue = NO_ACTIVE_FACET_ID }),
                ) {
                    FavoritesPickerScreen(
                        onDone = { navController.popBackStackSafely() },
                    )
                }
            }
        }
    }
}

/** A non-Home destination: its text ignores the Font size option, which only Home and the previews follow. */
/** Set on the wallpaper screen's back stack entry by the capture screen: open the picker for the screenshot just taken. */
private const val PICK_SCREENSHOT_KEY = "wallpaper_pick_screenshot"

private fun NavGraphBuilder.settingsComposable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable(route, arguments = arguments) { entry -> UnscaledTypography { content(entry) } }
}

/** Home itself, composed by [KeptHome] with its destination's owners. */
@Composable
private fun HomeDestination(
    apps: ImmutableList<AppInfo>,
    onAppClick: (AppInfo) -> Unit,
    navController: NavHostController,
    launcherViewModel: LauncherViewModel,
    appIconEditorViewModel: AppIconEditorViewModel = hiltViewModel(),
    drawerViewModel: DrawerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val appIconEditor = remember(appIconEditorViewModel) { appIconEditorViewModel.editor(onFindPacks = { openIconPackSearch(context) }) }
    val facetName by drawerViewModel.activeFacetName.collectAsStateWithLifecycle()
    val hideApp = remember(drawerViewModel, facetName) { AppHider(facetName, drawerViewModel::hideApp) }
    CompositionLocalProvider(LocalAppIconEditor provides appIconEditor, LocalAppHider provides hideApp) {
        HomeDrawerRoute(
            apps = apps,
            onAppClick = onAppClick,
            onNavigateToSettings = { navController.navigate(FacetDestinations.SETTINGS) },
            onNavigateToEditGroups = { navController.navigate(FacetDestinations.EDIT_GROUPS) },
            onNavigateToFacetSettings = { facetId -> navController.navigate(FacetDestinations.facetSettings(facetId)) },
            onNavigateToManageFacets = { navController.navigate(FacetDestinations.FACET_MANAGE) },
            onNavigateToFacetPro = { reason -> navController.navigate(FacetDestinations.facetPro(reason)) },
            onNavigateToNotificationAccessExplanation = {
                navController.navigate(FacetDestinations.NOTIFICATION_ACCESS_EXPLANATION)
            },
            onNavigateToUnitsAndLocation = { navController.navigate(FacetDestinations.UNITS_AND_LOCATION) },
            onNavigateToClockAccessories = { facetId -> navController.navigate(FacetDestinations.clockAccessories(facetId)) },
            onNavigateToPermissions = { navController.navigate(FacetDestinations.PERMISSIONS) },
            onNavigateToWhatsNew = { navController.navigate(FacetDestinations.WHATS_NEW) },
            onNavigateToWallpaperCapture = { navController.navigate(FacetDestinations.WALLPAPER_CAPTURE) },
            onNavigateToClockStyle = { facetId -> navController.navigate(FacetDestinations.facetClockStyleGallery(facetId)) },
            onNavigateToClockStack = { navController.navigate(FacetDestinations.clockStack()) },
            launcherViewModel = launcherViewModel,
        )
    }
}
