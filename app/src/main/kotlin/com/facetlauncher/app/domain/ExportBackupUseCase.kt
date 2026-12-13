package com.facetlauncher.app.domain

import android.net.Uri
import com.facetlauncher.app.data.AutomationRuleRepository
import com.facetlauncher.app.data.BackupRepository
import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.WidgetPlacementRepository
import com.facetlauncher.app.data.model.BackupBundle
import com.facetlauncher.app.data.model.BackupGroupAssignment
import com.facetlauncher.app.data.model.BackupSettings
import com.facetlauncher.app.data.model.BackupWeatherCity
import com.facetlauncher.app.data.model.LauncherSettings
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.model.PlacementTarget
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.SwipeAction

/**
 * F14 Backup & Restore export — composes every settings/data `Repository` into one [BackupBundle]
 * and hands it to [BackupRepository] to write. See [BackupBundle]'s own doc comment for exactly
 * what is and isn't included and why.
 */
class ExportBackupUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val facetRepository: FacetRepository,
    private val placementRepository: PlacementRepository,
    private val widgetPlacementRepository: WidgetPlacementRepository,
    private val folderRepository: FolderRepository,
    private val backupRepository: BackupRepository,
    private val automationRuleRepository: AutomationRuleRepository,
    // Defaulted so tests that don't cover custom icons needn't build one; Hilt always supplies it.
    private val iconOverrideBackup: IconOverrideBackupUseCase? = null,
    private val hiddenAppsBackup: HiddenAppsBackupUseCase? = null,
    private val drawerGroupRepository: DrawerGroupRepository? = null,
) {
    /** Returns the bundle it wrote — mainly so callers (and tests) can inspect exactly what got exported without re-deriving it. */
    suspend operator fun invoke(uri: Uri): BackupBundle {
        val settings = settingsRepository.settings.first()
        val facets = facetRepository.observeFacets().first()
        val activeFacetIndex = facets.indexOfFirst { it.id == settings.activeFacetId }.takeIf { it >= 0 }

        // The whole folder library, exported once, globally — every placement list below
        // references a folder by its index into this list rather than its (non-portable) row id.
        val rawFolders = folderRepository.getRawFolders()
        val folderIndexById = rawFolders.mapIndexed { index, it -> it.folder.id to index }.toMap()
        val backupFolders = rawFolders.map { it.toBackupFolder() }

        val uuidByFacetId = facets.associate { it.id to it.uuid }
        val backupFacets = facets.map { facet ->
            val favoritesTarget = PlacementTarget(PlacementList.FAVORITES, facet.id)
            val dockTarget = PlacementTarget(PlacementList.DOCK, facet.id)
            val favorites = placementRepository.getRawApps(favoritesTarget).map { it.toBackupEntry() }
            val dockApps = placementRepository.getRawApps(dockTarget).map { it.toBackupEntry() }
            val dockFolderPlacements = placementRepository.getRawFolderPlacements(dockTarget)
                .mapNotNull { it.toBackupPlacement(folderIndexById) }
            val favoriteFolderPlacements = placementRepository.getRawFolderPlacements(favoritesTarget)
                .mapNotNull { it.toBackupPlacement(folderIndexById) }
            facet.toBackupFacet(favorites, dockApps, dockFolderPlacements, favoriteFolderPlacements)
                .copy(hiddenApps = hiddenAppsBackup?.export(facet.id).orEmpty())
        }

        val groups = drawerGroupRepository?.getGroups().orEmpty()
        val assignments = drawerGroupRepository?.getAssignments().orEmpty()
        val bundle = BackupBundle(
            exportedAtEpochMillis = System.currentTimeMillis(),
            settings = settings.toBackupSettings(activeFacetIndex),
            facets = backupFacets,
            widgetPlacements = widgetPlacementRepository.observeAll().first().map { it.toBackupPlacement() },
            folders = backupFolders,
            automationRules = automationRuleRepository.getRules().mapNotNull { it.toBackupRule(uuidByFacetId) },
            iconOverrides = iconOverrideBackup?.export().orEmpty(),
            drawerGroups = groups.map { it.toBackupGroup() },
            groupAssignments = assignments.entries.sortedBy { it.key }.mapNotNull { (pkg, a) -> groups.indexOfFirst { it.id == a.groupId }.takeIf { it >= 0 }?.let { BackupGroupAssignment(pkg, it, a.source.name) } },
        )
        backupRepository.writeBackup(uri, bundle)
        return bundle
    }
}

// One setting per line, so it grows with every setting; splitting it would only scatter the list.
private fun LauncherSettings.toBackupSettings(activeFacetIndex: Int?): BackupSettings = BackupSettings(
    use24HourTime = use24HourTime,
    dockDisplayMode = dockDisplayMode.name,
    drawerPresentation = drawerPresentation.name,
    drawerGridSize = drawerGridDensity.name,
    drawerListItemSize = drawerListItemSize.name,
    notificationDotsEnabled = notificationDotsEnabled,
    notificationBadgeStyle = notificationBadgeStyle.name,
    showMediaPlayerOnHome = showMediaPlayerOnHome,
    showMediaSkipButtons = showMediaSkipButtons,
    mediaPlayerGlass = mediaPlayerGlass.name,
    showNotificationsInAppMenu = showNotificationsInAppMenu,
    homeOpensSearch = homeOpensSearch,
    doubleTapToLock = doubleTapToLock,
    swipeLeftEnabled = swipeActions.left != SwipeAction.NONE,
    swipeRightEnabled = swipeActions.right != SwipeAction.NONE,
    swipeDownEnabled = swipeActions.down != SwipeAction.NONE,
    swapSwipeSides = swipeActions.left == SwipeAction.HUB || swipeActions.right == SwipeAction.SWITCH_FACETS,
    swipeUpAction = swipeActions.up.name,
    swipeDownAction = swipeActions.down.name,
    swipeLeftAction = swipeActions.left.name,
    swipeRightAction = swipeActions.right.name,
    showDrawerIcons = showDrawerIcons,
    showDrawerLabels = showDrawerLabels,
    searchBarPosition = searchBarPosition.name,
    drawerFolderDisplayMode = drawerFolderDisplayMode.name,
    activeFacetIndex = activeFacetIndex,
    showAllDayEvents = showAllDayEvents,
    searchContactsEnabled = searchContactsEnabled,
    themeMode = themeMode.name,
    systemBarIconStyle = systemBarIconStyle.name,
    accentFromSystem = accentFromSystem,
    customAccentSwatch = customAccentSwatch,
    wallpaperAccentRole = wallpaperAccentRole.name,
    iconRenderMode = iconRenderMode.name,
    iconShape = iconShape.name,
    iconPackPackage = iconPackPackage, iconPackFallback = iconPackFallback.name, forceIconShape = forceIconShape, iconScalePercent = iconScalePercent,
    launcherFontOption = launcherFontOption.name,
    fontScaleOption = fontScaleOption.name,
    appLabelColorOption = appLabelColorOption.name,
    appRowPosition = appRowPosition.name,
    appRowPresentation = appRowPresentation.name,
    appListLayout = appListLayout.name,
    appListColumnAlignment = appListColumnAlignment.name,
    landscapeAppRowPosition = landscape.appRowPosition?.name,
    landscapeAppListColumnAlignment = landscape.appListColumnAlignment?.name,
    appListGridColumns = appListGridColumns.name,
    appListGridDisplayMode = appListGridDisplayMode.name, appListShrinkToFit = appListShrinkToFit.name,
    listContentMode = listContentMode.name,
    appsToShowCount = appsToShowCount,
    homeAppsFontWeight = homeAppsFontWeight.name,
    recentlyInstalledPosition = recentlyInstalledPosition.name,
    searchSettingsEnabled = searchSettingsEnabled,
    searchHiddenAppsEnabled = searchHiddenAppsEnabled,
    clockAlignment = clockAlignment.name,
    clockZoneHeightDp = clockZoneHeightDp,
    appListVerticalAlignment = appListVerticalAlignment.name,
    landscapeClockAlignment = landscape.clockAlignment?.name,
    landscapeClockZoneHeightDp = landscape.clockZoneHeightDp,
    landscapeAppListVerticalAlignment = landscape.appListVerticalAlignment?.name,
).withAccessoriesAndWeather(this)

/** The clock accessory switches and weather options; the chosen city goes out as four flat fields, the current location never. */
private fun BackupSettings.withAccessoriesAndWeather(settings: LauncherSettings): BackupSettings = copy(
    showWeather = settings.showWeather,
    temperatureUnit = settings.temperatureUnit.name,
    windSpeedUnit = settings.windSpeedUnit.name,
    rainUnit = settings.rainUnit.name,
    pressureUnit = settings.pressureUnit.name,
    weatherLocationMode = settings.weatherLocationMode.name,
    weatherIconStyle = settings.weatherIconStyle.name,
    weatherCityName = settings.weatherCity?.name,
    weatherCityLatitude = settings.weatherCity?.latitude,
    weatherCityLongitude = settings.weatherCity?.longitude,
    weatherCityTimezone = settings.weatherCity?.timezone,
    savedWeatherCities = settings.savedWeatherCities.map { BackupWeatherCity(it.name, it.latitude, it.longitude, it.timezone) },
)
