package com.facetlauncher.app.ui.launcher

import com.facetlauncher.app.data.model.SwipeActions
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.LaunchHistoryRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.WorkProfileInfo
import com.facetlauncher.app.data.WorkProfileRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.FontScaleOption
import com.facetlauncher.app.data.model.FontWeightOption
import com.facetlauncher.app.data.model.IconRenderMode
import com.facetlauncher.app.data.model.IconShape
import com.facetlauncher.app.data.model.LauncherFontOption
import com.facetlauncher.app.data.model.SystemBarIconStyle
import com.facetlauncher.app.data.model.ThemeMode
import com.facetlauncher.app.data.model.WallpaperAccentRole
import com.facetlauncher.app.data.model.parseFacetIdFromDeepLink
import com.facetlauncher.app.domain.ActivateFacetByIdUseCase
import com.facetlauncher.app.domain.CleanUpUninstalledAppsUseCase
import com.facetlauncher.app.domain.DailyWallpaperCoordinator
import com.facetlauncher.app.domain.EnsureActiveFacetUseCase
import com.facetlauncher.app.domain.PlaceAppsInGroupsUseCase
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.RepairOrphanedProfileRowsUseCase
import com.facetlauncher.app.domain.RunFacetAutomationUseCase
import com.facetlauncher.app.domain.SyncFacetShortcutsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * [LauncherUiState.isLoading] starts `true` and flips `false` on this ViewModel's first real
 * emission — [com.facetlauncher.app.LauncherActivity] renders nothing at all while it's `true`
 * rather than a frame styled with these defaults (see chat history: previously visible as a flash
 * of default theme/font/icon on cold start, since these defaults feed [com.facetlauncher.app.ui.theme.FacetLauncherTheme]
 * directly). The `init` block's timeout coroutine is a safety net, not the expected path — the
 * underlying flows normally emit within milliseconds — so a bug in one of them can never leave the
 * launcher permanently blank, since unlike an ordinary app there is no "force quit and reopen" for
 * the actual home screen.
 */
data class LauncherUiState(
    val apps: ImmutableList<AppInfo> = persistentListOf(),
    val isLoading: Boolean = true,
    /** F11 — all threaded into [com.facetlauncher.app.ui.theme.FacetLauncherTheme] so it resolves correctly app-wide. */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val systemBarIconStyle: SystemBarIconStyle = SystemBarIconStyle.MATCH_THEME,
    val accentFromSystem: Boolean = true,
    /** An `AccentSwatch` enum name — see [com.facetlauncher.app.data.model.LauncherSettings.customAccentSwatch]. */
    val customAccentSwatch: String? = null,
    val wallpaperAccentRole: WallpaperAccentRole = WallpaperAccentRole.PRIMARY,
    val iconRenderMode: IconRenderMode = IconRenderMode.SYSTEM_DEFAULT,
    val iconShape: IconShape = IconShape.SQUIRCLE,
    val forceIconShape: Boolean = false,
    /** `LauncherSettings.iconScalePercent` as a factor. */
    val iconScale: Float = 1f,
    val launcherFontOption: LauncherFontOption = LauncherFontOption.SYSTEM,
    val homeAppsFontWeight: FontWeightOption = FontWeightOption.REGULAR,
    val fontScaleOption: FontScaleOption = FontScaleOption.DEFAULT,
    /** The active facet's `allowLandscape`: off keeps Home in portrait and locks the screen's orientation. */
    val allowLandscape: Boolean = true,
    /** `LauncherSettings.hideStatusBar`: hides the status bar over Home, Hub and Drawer. */
    val hideStatusBar: Boolean = false,
    /** `LauncherSettings.homeOpensSearch`: a Home press on bare Home opens the Drawer with search focused. */
    val homeOpensSearch: Boolean = false,
    val swipeActions: SwipeActions = SwipeActions(),
    /**
     * Gates [com.facetlauncher.app.LauncherActivity]'s onboarding branch — see [LauncherSettings.onboardingCompleted][com.facetlauncher.app.data.model.LauncherSettings.onboardingCompleted].
     * `null` until DataStore has answered, so onboarding never shows on a default.
     */
    val onboardingCompleted: Boolean? = null,
    /**
     * Every genuine Work Profile currently on this device — sourced from [WorkProfileRepository]
     * rather than inferred from `apps.any { it.profile == WORK }`, so the App Drawer's Work tab(s)
     * stay visible (with an empty/paused state) while a profile is paused, instead of disappearing
     * just because its apps momentarily aren't enumerable. List-shaped (not a boolean) so it stays
     * correct even in the (today, rare) case of more than one — see [WorkProfileInfo]'s own doc.
     */
    val workProfiles: ImmutableList<WorkProfileInfo> = persistentListOf(),
)

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val getInstalledApps: GetInstalledAppsUseCase,
    private val ensureActiveFacet: EnsureActiveFacetUseCase,
    private val cleanUpUninstalledApps: CleanUpUninstalledAppsUseCase,
    private val repairOrphanedProfileRows: RepairOrphanedProfileRowsUseCase,
    private val syncFacetShortcuts: SyncFacetShortcutsUseCase,
    private val activateFacetById: ActivateFacetByIdUseCase,
    private val runFacetAutomation: RunFacetAutomationUseCase,
    private val settingsRepository: SettingsRepository,
    private val facetRepository: FacetRepository,
    private val workProfileRepository: WorkProfileRepository,
    private val dailyWallpaperCoordinator: DailyWallpaperCoordinator,
    private val launchHistoryRepository: LaunchHistoryRepository,
    private val placeAppsInGroups: PlaceAppsInGroupsUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private val _homePressedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val homePressedEvent: SharedFlow<Unit> = _homePressedEvent.asSharedFlow()

    /** True when the latest Home press arrived while the launcher was already in front (not from another app). */
    var homePressedWhileResumed = false
        private set

    fun onHomePressed(whileResumed: Boolean = false) {
        homePressedWhileResumed = whileResumed
        _homePressedEvent.tryEmit(Unit)
    }

    /**
     * Ingests an incoming `facetlauncher://facet/{id}` deep link — the shared entry point for both
     * an external deep link and a dynamic shortcut's launch intent (see
     * [com.facetlauncher.app.LauncherActivity]'s cold-start/`onNewIntent` callers). A `Uri` that
     * isn't this scheme, or whose id doesn't resolve to a real facet, is a no-op (see
     * [ActivateFacetByIdUseCase]'s own doc).
     */
    fun activateFacetFromDeepLink(uri: Uri) {
        val facetId = parseFacetIdFromDeepLink(uri) ?: return
        viewModelScope.launch { activateFacetById(facetId) }
    }

    /** The launcher came back to the front: midnight may have passed while the screen was off. */
    fun onResumed() {
        getInstalledApps.recheckDate()
        dailyWallpaperCoordinator.onLauncherResumed()
    }

    /** An app was opened from Facet: feeds Recents, Most used and search ranking. */
    fun onAppLaunched(app: AppInfo) {
        viewModelScope.launch { launchHistoryRepository.recordLaunch(app) }
    }

    /** Called once, from the final onboarding step ("Set as default" or "Later") — see [com.facetlauncher.app.LauncherActivity]. */
    fun completeOnboarding() {
        viewModelScope.launch { settingsRepository.setOnboardingCompleted(true) }
    }

    init {
        // Live, not one-shot — an install/uninstall/update while Facet is in the foreground
        // (including via the app long-press menu's Uninstall action) must be reflected without
        // requiring a process restart; see AppRepository.observeInstalledApps.
        combine(getInstalledApps.observe(), settingsRepository.settings, workProfileRepository.observeWorkProfiles(), facetRepository.observeFacets()) { apps, settings, workProfiles, facets ->
            _uiState.value.copy(
                apps = apps.toImmutableList(),
                isLoading = false,
                themeMode = settings.themeMode,
                systemBarIconStyle = settings.systemBarIconStyle,
                accentFromSystem = settings.accentFromSystem,
                customAccentSwatch = settings.customAccentSwatch,
                wallpaperAccentRole = settings.wallpaperAccentRole,
                iconRenderMode = settings.effectiveIconRenderMode,
                iconShape = settings.iconShape,
                forceIconShape = settings.forceIconShape && settings.iconPackPackage != null,
                iconScale = settings.iconScalePercent / 100f,
                launcherFontOption = settings.launcherFontOption,
                homeAppsFontWeight = settings.homeAppsFontWeight,
                fontScaleOption = settings.fontScaleOption,
                allowLandscape = facets.firstOrNull { it.id == settings.activeFacetId }?.allowLandscape ?: true,
                hideStatusBar = settings.hideStatusBar,
                homeOpensSearch = settings.homeOpensSearch,
                swipeActions = settings.swipeActions,
                workProfiles = workProfiles.toImmutableList(),
            )
        }.onEach { combined -> _uiState.update { combined.copy(onboardingCompleted = it.onboardingCompleted) } }.launchIn(viewModelScope)
        // Own collector: the onboarding gate must not wait on the app list or work profiles.
        settingsRepository.settings
            .map { it.onboardingCompleted }
            .distinctUntilChanged()
            .onEach { completed -> _uiState.update { it.copy(onboardingCompleted = completed) } }
            .launchIn(viewModelScope)
        // Not one-shot: the active facet must stay a usable one when facets or the entitlement change.
        viewModelScope.launch { ensureActiveFacet.keepUsable() }
        // Runs for the app's whole lifetime, deleting Favorites/Dock rows on a genuine uninstall
        // rather than just filtering them from view — see CleanUpUninstalledAppsUseCase.
        viewModelScope.launch { cleanUpUninstalledApps() }
        // A single one-time pass, not a live collector (unlike the launches above/below it) — see
        // RepairOrphanedProfileRowsUseCase's own doc.
        viewModelScope.launch { repairOrphanedProfileRows() }
        // Live: a new app lands in its smart group (else the fallback) once, as it is first seen.
        viewModelScope.launch { placeAppsInGroups.keepPlaced() }
        // Runs for the app's whole lifetime, republishing the full dynamic-shortcut set on every
        // facet add/rename/reorder/delete — see SyncFacetShortcutsUseCase.
        viewModelScope.launch { syncFacetShortcuts() }
        // Runs for the app's whole lifetime, applying automation rules whenever Home is about to be
        // seen — see RunFacetAutomationUseCase.
        viewModelScope.launch { runFacetAutomation(homePressedEvent) }
        // Sets a prepared daily wallpaper at screen-off; runs in the application's scope.
        dailyWallpaperCoordinator.start()

        viewModelScope.launch {
            delay(LOADING_TIMEOUT_MS)
            // Unknown onboarding state falls back to "done": Home beats a spurious onboarding.
            _uiState.update {
                if (it.isLoading) it.copy(isLoading = false, onboardingCompleted = it.onboardingCompleted ?: true) else it
            }
        }
    }

    private companion object {
        const val LOADING_TIMEOUT_MS = 3_000L
    }
}
