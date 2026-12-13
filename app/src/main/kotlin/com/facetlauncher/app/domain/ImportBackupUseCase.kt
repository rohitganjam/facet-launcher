package com.facetlauncher.app.domain

import com.facetlauncher.app.data.model.GlassStyle
import com.facetlauncher.app.data.model.isLauncherDark
import com.facetlauncher.app.data.model.newFacetUuid
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.BackupBundle
import com.facetlauncher.app.data.model.BackupFacet
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.GroupSource
import com.facetlauncher.app.data.model.StarterGroup
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.data.WidgetPlacementRepository
import com.facetlauncher.app.data.ClockStackRepository
import android.net.Uri
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.BackupRepository
import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.SystemThemeRepository
import com.facetlauncher.app.data.model.AppListColumnAlignment
import com.facetlauncher.app.data.model.AppListGridColumns
import com.facetlauncher.app.data.model.AppListGridDisplayMode
import com.facetlauncher.app.data.model.AppListShrinkToFit
import com.facetlauncher.app.data.model.AppListLayout
import com.facetlauncher.app.data.model.AppRowPosition
import com.facetlauncher.app.data.model.AppRowPresentation
import com.facetlauncher.app.data.model.BackupSettings
import com.facetlauncher.app.data.model.BackupWidgetPlacement
import com.facetlauncher.app.data.model.AppListVerticalAlignment
import com.facetlauncher.app.data.model.ClockAlignment
import com.facetlauncher.app.data.model.ClockColorOption
import com.facetlauncher.app.data.model.RecentlyInstalledPosition
import com.facetlauncher.app.data.model.CURRENT_BACKUP_VERSION
import com.facetlauncher.app.data.model.DockDisplayMode
import com.facetlauncher.app.data.model.DrawerFolderDisplayMode
import com.facetlauncher.app.data.model.DrawerGridDensity
import com.facetlauncher.app.data.model.DrawerListItemSize
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.FontScaleOption
import com.facetlauncher.app.data.model.FontWeightOption
import com.facetlauncher.app.data.model.IconRenderMode
import com.facetlauncher.app.data.model.IconPackFallback
import com.facetlauncher.app.data.model.IconShape
import com.facetlauncher.app.data.model.LauncherFontOption
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.data.model.NotificationBadgeStyle
import com.facetlauncher.app.data.model.PressureUnit
import com.facetlauncher.app.data.model.RainUnit
import com.facetlauncher.app.data.model.SearchBarPosition
import com.facetlauncher.app.data.model.SystemBarIconStyle
import com.facetlauncher.app.data.model.TemperatureUnit
import com.facetlauncher.app.data.model.ThemeMode
import com.facetlauncher.app.data.model.WallpaperAccentRole
import com.facetlauncher.app.data.model.WeatherIconStyle
import com.facetlauncher.app.data.model.WeatherLocationMode
import com.facetlauncher.app.data.model.WindSpeedUnit
import com.facetlauncher.app.data.model.WeatherCity
import com.facetlauncher.app.data.model.weatherCityOrNull
import com.facetlauncher.app.data.model.SwipeActions
import com.facetlauncher.app.data.model.SwipeDirection
import com.facetlauncher.app.data.AppVaultRepository
import com.facetlauncher.app.data.model.parseVaultKey
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.model.PlacementTarget

sealed interface ImportBackupResult {
    data class Success(
        val facetCount: Int,
        /** Never auto-restored — see [com.facetlauncher.app.data.model.BackupWidgetPlacement]'s own doc comment. Empty when the backup had none. */
        val pendingWidgetPlacements: List<BackupWidgetPlacement>,
        val automationRules: AutomationRestoreSummary,
    ) : ImportBackupResult

    /** [uri] wasn't valid JSON, or wasn't shaped like a backup at all. */
    data object InvalidFile : ImportBackupResult

    /** From a newer app version than this one understands — refuse rather than silently dropping fields it doesn't recognize. */
    data class UnsupportedVersion(val backupVersion: Int) : ImportBackupResult
}

/**
 * F14 Backup & Restore import — replaces every current facet/dock/default-favorite and automation rule with the
 * backup's own (a destructive, full-replace restore, not a merge — the caller must confirm this
 * with the user before invoking; see `BackupRestoreScreen.kt`), then applies every setting field.
 * Widget placements are surfaced back to the caller rather than written automatically — see
 * [ImportBackupResult.Success.pendingWidgetPlacements].
 *
 * Not wrapped in a single Room transaction (a failure partway leaves a partially-restored state)
 * — a deliberate scope trade-off for a rare, user-initiated, already-confirmed operation, not an
 * oversight; revisit if this ever needs a stronger guarantee.
 */
class ImportBackupUseCase @Inject constructor(
    private val backupRepository: BackupRepository,
    private val settingsRepository: SettingsRepository,
    private val facetRepository: FacetRepository,
    private val placementRepository: PlacementRepository,
    private val folderRepository: FolderRepository,
    private val repairOrphanedProfileRows: RepairOrphanedProfileRowsUseCase,
    private val clockStackRepository: ClockStackRepository,
    private val widgetPlacementRepository: WidgetPlacementRepository,
    private val restoreAutomationRules: RestoreAutomationRulesUseCase,
    // Defaulted so tests that don't cover custom icons needn't build one; Hilt always supplies it.
    private val iconOverrideBackup: IconOverrideBackupUseCase? = null,
    // The vault is never in a backup, but a restored placement of an app vaulted on this phone must not come back to Home.
    private val appVaultRepository: AppVaultRepository? = null,
    // Decides what an older file's "Theme inverted" becomes; defaulted like the two above, Hilt always supplies it.
    private val systemTheme: SystemThemeRepository? = null,
    private val hiddenAppsBackup: HiddenAppsBackupUseCase? = null,
    private val drawerGroupRepository: DrawerGroupRepository? = null,
) {
    suspend operator fun invoke(uri: Uri): ImportBackupResult {
        val read = backupRepository.readBackup(uri) ?: return ImportBackupResult.InvalidFile
        if (read.backupVersion > CURRENT_BACKUP_VERSION) return ImportBackupResult.UnsupportedVersion(read.backupVersion)
        val themeMode = read.settings.themeMode
        val bundle = read.withoutThemeInverted(systemTheme?.isLauncherDark(themeMode) ?: isLauncherDark(themeMode, systemDark = false)).upgradedToCurrent()

        applySettings(bundle.settings)

        // Folders are restored first, before anything that places them — deleteAllFolders also
        // wipes every placement table via FK cascade, so this alone clears the old folder state.
        folderRepository.deleteAllFolders()
        val newFolderIdByIndex = bundle.folders.mapIndexed { index, backupFolder ->
            index to folderRepository.restoreFolder(backupFolder.toFolderEntity(), backupFolder.apps.map { it.toFolderAppEntity() })
        }.toMap()

        // Deleting the facets also deletes their automation rules (foreign-key cascade); the backup's own come back below.
        facetRepository.deleteAllFacets()
        var activeFacetId: Long? = null
        val facetIdByUuid = mutableMapOf<String, Long>()
        bundle.facets.forEachIndexed { index, backupFacet ->
            // A UUID already taken in this restore (a damaged file) gets a fresh one; rules match the first facet that had it.
            val uuid = backupFacet.uuid?.takeIf { it.isNotBlank() && it !in facetIdByUuid } ?: newFacetUuid()
            val newId = restoreFacet(backupFacet.copy(uuid = uuid), newFolderIdByIndex)
            facetIdByUuid[uuid] = newId
            if (index == bundle.settings.activeFacetIndex) activeFacetId = newId
        }
        activeFacetId?.let { settingsRepository.setActiveFacetId(it) }
        val automationRules = restoreAutomationRules(bundle.automationRules, facetIdByUuid, activeFacetId)

        val hostedPlacements = restoreNativeHubWidgets(bundle.widgetPlacements)
        iconOverrideBackup?.restore(bundle.iconOverrides)
        if (bundle.drawerGroups.isNotEmpty()) drawerGroupRepository?.let { restoreGroups(it, bundle) }

        // BackupAppEntry has no portable userId (see BackupBundle's own doc comment), so every
        // restored row lands at the -1 orphaned sentinel and won't hydrate against installed apps
        // until resolved — same repair LauncherViewModel.init runs once per app launch, but run
        // here too so restored apps/folders show up immediately instead of needing a restart.
        repairOrphanedProfileRows()
        appVaultRepository?.vaultedKeys?.first()?.mapNotNull(::parseVaultKey)?.forEach { (packageName, userId) ->
            placementRepository.removeByPackage(packageName, userId)
            folderRepository.removeByPackage(packageName, userId)
        }

        return ImportBackupResult.Success(
            facetCount = bundle.facets.size,
            pendingWidgetPlacements = hostedPlacements,
            automationRules = automationRules,
        )
    }

    /** Restores one facet: its row, clock and widget pages, favorites and dock; returns the new row id. */
    private suspend fun restoreFacet(backupFacet: BackupFacet, newFolderIdByIndex: Map<Int, Long>): Long {
        val newId = facetRepository.restoreFacet(backupFacet.toFacet())
        hiddenAppsBackup?.restore(newId, backupFacet.hiddenApps)
        clockStackRepository.restoreClock(
            newId, backupFacet.clockConfig, backupFacet.clockWidthDp, backupFacet.clockHeightDp,
            backupFacet.clockLandscapeWidthDp, backupFacet.clockLandscapeHeightDp,
        )
        clockStackRepository.restoreNativeWidgets(newId, backupFacet.nativeStackPages.mapNotNull { it.toStackItem() })
        val favoritesTarget = PlacementTarget(PlacementList.FAVORITES, newId)
        val dockTarget = PlacementTarget(PlacementList.DOCK, newId)
        backupFacet.favorites.forEach { entry ->
            placementRepository.restoreApp(entry.toAppPlacementEntity(PlacementList.FAVORITES, newId))
        }
        backupFacet.dockApps.forEach { entry ->
            placementRepository.restoreApp(entry.toAppPlacementEntity(PlacementList.DOCK, newId))
        }
        backupFacet.dockFolderPlacements.forEach { placement ->
            newFolderIdByIndex[placement.folderIndex]?.let { folderId ->
                placementRepository.restoreFolderPlacement(dockTarget, folderId, placement.position)
                placement.gridCells?.let { placementRepository.restoreFolderCells(dockTarget, folderId, it) }
            }
        }
        backupFacet.favoriteFolderPlacements.forEach { placement ->
            newFolderIdByIndex[placement.folderIndex]?.let { folderId ->
                placementRepository.restoreFolderPlacement(favoritesTarget, folderId, placement.position)
                placement.gridCells?.let { placementRepository.restoreFolderCells(favoritesTarget, folderId, it) }
            }
        }
        return newId
    }

    /** A widget Facet draws itself has no binding to redo, so it goes straight back on the Hub; returns the hosted ones, which wait in the re-add queue. */
    private suspend fun restoreNativeHubWidgets(placements: List<BackupWidgetPlacement>): List<BackupWidgetPlacement> {
        widgetPlacementRepository.deleteAllNative()
        val (native, hosted) = placements.partition { it.nativeWidgetType != null }
        native.forEach { placement ->
            val type = placement.nativeWidgetType?.toEnumOrNull<NativeWidgetType>() ?: return@forEach
            widgetPlacementRepository.upsert(placement.toNativePlacement(widgetPlacementRepository.nextNativeId(), type))
        }
        return hosted
    }

    private suspend fun applySettings(settings: BackupSettings) {
        with(settingsRepository) {
            setUse24HourTime(settings.use24HourTime)
            setDockDisplayMode(settings.dockDisplayMode.toEnumOrDefault(DockDisplayMode.ICONS))
            setDrawerPresentation(settings.drawerPresentation.toEnumOrDefault(DrawerPresentation.LIST))
            setDrawerGridDensity(DrawerGridDensity.fromStored(settings.drawerGridSize) ?: DrawerGridDensity.COMPACT)
            setDrawerListItemSize(settings.drawerListItemSize.toEnumOrDefault(DrawerListItemSize.REGULAR))
            setNotificationDotsEnabled(settings.notificationDotsEnabled)
            setNotificationBadgeStyle(settings.notificationBadgeStyle.toEnumOrDefault(NotificationBadgeStyle.DOT))
            setShowMediaPlayerOnHome(settings.showMediaPlayerOnHome)
            setShowMediaSkipButtons(settings.showMediaSkipButtons)
            setMediaPlayerGlass(settings.mediaPlayerGlass.toEnumOrDefault(GlassStyle.OFF))
            setShowNotificationsInAppMenu(settings.showNotificationsInAppMenu)
            setHomeOpensSearch(settings.homeOpensSearch)
            setDoubleTapToLock(settings.doubleTapToLock)
            setSwipeActions(settings.swipeActions())
            setShowDrawerIcons(settings.showDrawerIcons)
            setShowDrawerLabels(settings.showDrawerLabels)
            setSearchBarPosition(settings.searchBarPosition.toEnumOrDefault(SearchBarPosition.TOP))
            setDrawerFolderDisplayMode(settings.drawerFolderDisplayMode.toEnumOrDefault(DrawerFolderDisplayMode.DO_NOT_SHOW))
            setShowAllDayEvents(settings.showAllDayEvents)
            setSearchContactsEnabled(settings.searchContactsEnabled)
            setThemeMode(settings.themeMode.toEnumOrDefault(ThemeMode.SYSTEM))
            setSystemBarIconStyle(settings.systemBarIconStyle.toEnumOrDefault(SystemBarIconStyle.MATCH_THEME))
            setAccentFromSystem(settings.accentFromSystem)
            settings.customAccentSwatch?.let { setCustomAccentSwatch(it) }
            setWallpaperAccentRole(settings.wallpaperAccentRole.toEnumOrDefault(WallpaperAccentRole.PRIMARY))
            setIconRenderMode(settings.iconRenderMode.toEnumOrDefault(IconRenderMode.SYSTEM_DEFAULT))
            setIconShape(settings.iconShape.toEnumOrDefault(IconShape.SQUIRCLE))
            setIconPack(settings.iconPackPackage)
            setIconScalePercent(settings.iconScalePercent)
            setIconPackFallback(settings.iconPackFallback.toEnumOrDefault(IconPackFallback.MATCH_PACK))
            setForceIconShape(settings.forceIconShape)
            setLauncherFontOption(settings.launcherFontOption.toEnumOrDefault(LauncherFontOption.SYSTEM))
            setFontScaleOption(settings.fontScaleOption.toEnumOrDefault(FontScaleOption.DEFAULT))
            setAppLabelColorOption(settings.appLabelColorOption.toEnumOrDefault(ClockColorOption.THEME))
            setAppRowPosition(settings.appRowPosition.toEnumOrDefault(AppRowPosition.LEFT))
            setAppRowPresentation(settings.appRowPresentation.toEnumOrDefault(AppRowPresentation.ICON_AND_TEXT))
            setAppListLayout(settings.appListLayout.toEnumOrDefault(AppListLayout.SINGLE_COLUMN))
            setAppListColumnAlignment(settings.appListColumnAlignment.toEnumOrDefault(AppListColumnAlignment.BOTH_LEFT))
            setAppListVerticalAlignment(settings.appListVerticalAlignment.toEnumOrDefault(AppListVerticalAlignment.BOTTOM))
            setRecentlyInstalledPosition(settings.recentlyInstalledPosition.toEnumOrDefault(RecentlyInstalledPosition.SHOW_FIRST))
            setSearchSettingsEnabled(settings.searchSettingsEnabled)
            setSearchHiddenAppsEnabled(settings.searchHiddenAppsEnabled)
            applyClockPlacement(settings)
            setAppListGridColumns(settings.appListGridColumns.toEnumOrDefault(AppListGridColumns.FOUR))
            setAppListGridDisplayMode(settings.appListGridDisplayMode.toEnumOrDefault(AppListGridDisplayMode.ICONS))
            setAppListShrinkToFit(settings.appListShrinkToFit.toEnumOrDefault(AppListShrinkToFit.OFF))
            setListContentMode(settings.listContentMode.toEnumOrDefault(ListContentMode.FAVORITES))
            setAppsToShowCount(settings.appsToShowCount)
            setHomeAppsFontWeight(settings.homeAppsFontWeight.toEnumOrDefault(FontWeightOption.REGULAR))
        }
    }

    /** The clock accessory switches and the weather options; the chosen city comes back only when all four of its fields are present. */
    private suspend fun applyAccessoriesAndWeather(settings: BackupSettings) {
        with(settingsRepository) {
            setShowWeather(settings.showWeather)
            setTemperatureUnit(settings.temperatureUnit.toEnumOrDefault(TemperatureUnit.AUTO))
            setWindSpeedUnit(settings.windSpeedUnit.toEnumOrDefault(WindSpeedUnit.AUTO))
            setRainUnit(settings.rainUnit.toEnumOrDefault(RainUnit.AUTO))
            setPressureUnit(settings.pressureUnit.toEnumOrDefault(PressureUnit.AUTO))
            setWeatherLocationMode(settings.weatherLocationMode.toEnumOrDefault(WeatherLocationMode.CURRENT))
            setWeatherIconStyle(settings.weatherIconStyle.toEnumOrDefault(WeatherIconStyle.COLORED))
            setSavedWeatherCities(settings.savedWeatherCities.map { WeatherCity(it.name, it.latitude, it.longitude, it.timezone) })
            setWeatherCity(weatherCityOrNull(settings.weatherCityName, settings.weatherCityLatitude, settings.weatherCityLongitude, settings.weatherCityTimezone))
        }
    }

    /** The clock's look and placement, and the whole landscape group, which a full restore replaces. */
    private suspend fun applyClockPlacement(settings: BackupSettings) {
        with(settingsRepository) {
            applyAccessoriesAndWeather(settings)
            setClockAlignment(settings.clockAlignment.toEnumOrDefault(ClockAlignment.LEFT))
            // A null height means the divider was never dragged; a restore must clear a height set since.
            if (settings.clockZoneHeightDp != null) setClockZoneHeight(settings.clockZoneHeightDp) else resetClockZoneHeight()
            updateLandscape {
                it.copy(
                    clockAlignment = settings.landscapeClockAlignment?.toEnumOrNull(),
                    clockZoneHeightDp = settings.landscapeClockZoneHeightDp,
                    appRowPosition = settings.landscapeAppRowPosition?.toEnumOrNull(),
                    appListVerticalAlignment = settings.landscapeAppListVerticalAlignment?.toEnumOrNull(),
                    appListColumnAlignment = settings.landscapeAppListColumnAlignment?.toEnumOrNull(),
                )
            }
        }
    }

    /** Replaces the groups and every app's choice; an assignment whose group index is out of range is dropped. */
    private suspend fun restoreGroups(repository: DrawerGroupRepository, bundle: BackupBundle) {
        val groups = bundle.drawerGroups.mapIndexed { index, g ->
            DrawerGroup(
                id = index.toLong(),
                name = g.name,
                starter = StarterGroup.fromKey(g.starter),
                iconKey = g.iconKey,
                categories = g.categories.mapNotNullTo(mutableSetOf()) { AppCategory.fromName(it) },
            )
        }
        val assignments = bundle.groupAssignments.filter { it.groupIndex in groups.indices }.associate {
            it.packageName to GroupAssignment(it.groupIndex.toLong(), GroupSource.entries.firstOrNull { s -> s.name == it.source } ?: GroupSource.USER)
        }
        repository.replaceAll(groups, assignments)
    }
}

/** The backup's per-swipe actions; a backup from before them is read through its on/off switches and "Swap left and right". */
internal fun BackupSettings.swipeActions(): SwipeActions {
    val stored = listOf(swipeUpAction, swipeDownAction, swipeLeftAction, swipeRightAction)
    if (stored.all { it == null }) return SwipeActions.fromLegacy(swipeLeftEnabled, swipeRightEnabled, swipeDownEnabled, swapSwipeSides)
    val defaults = SwipeActions()
    fun read(name: String?, direction: SwipeDirection) = SwipeActions.parse(name) ?: defaults.actionFor(direction)
    return SwipeActions(
        up = read(swipeUpAction, SwipeDirection.UP),
        down = read(swipeDownAction, SwipeDirection.DOWN),
        left = read(swipeLeftAction, SwipeDirection.LEFT),
        right = read(swipeRightAction, SwipeDirection.RIGHT),
    )
}
