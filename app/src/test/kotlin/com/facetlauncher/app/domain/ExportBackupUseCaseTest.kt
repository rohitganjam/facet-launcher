package com.facetlauncher.app.domain

import com.facetlauncher.app.data.model.AppRowPosition
import com.facetlauncher.app.data.model.LandscapeOverrides
import android.net.Uri
import com.facetlauncher.app.data.BackupRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.WidgetPlacementRepository
import com.facetlauncher.app.data.local.AppPlacementEntity
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.local.WidgetPlacementEntity
import com.facetlauncher.app.data.model.AppListColumnAlignment
import com.facetlauncher.app.data.model.AppListGridColumns
import com.facetlauncher.app.data.model.AppListGridDisplayMode
import com.facetlauncher.app.data.model.AppListLayout
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.RecentlyInstalledPosition
import com.facetlauncher.app.data.model.ClockAlignment
import com.facetlauncher.app.data.model.AppListVerticalAlignment
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.facetlauncher.app.data.model.AutomationRule
import com.facetlauncher.app.data.model.AutomationTrigger
import com.facetlauncher.app.data.model.BackupAutomationRule
import com.facetlauncher.app.data.model.RuleEndBehavior
import com.facetlauncher.app.data.AutomationRuleRepository
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import com.facetlauncher.app.data.model.PlacementTarget
import com.facetlauncher.app.data.PlacementRepository

class ExportBackupUseCaseTest {

    private val settingsRepository = mock(SettingsRepository::class.java)
    private val facetRepository = mock(FacetRepository::class.java)
    private val placementRepository = mock(PlacementRepository::class.java)
    private val widgetPlacementRepository = mock(WidgetPlacementRepository::class.java)
    private val folderRepository = mock(FolderRepository::class.java).also {
        runBlocking { `when`(it.getRawFolders()).thenReturn(emptyList()) }
    }
    private val backupRepository = mock(BackupRepository::class.java)
    private val automationRuleRepository = mock(AutomationRuleRepository::class.java).also {
        runBlocking { `when`(it.getRules()).thenReturn(emptyList()) }
    }

    private val useCase = ExportBackupUseCase(
        settingsRepository,
        facetRepository,
        placementRepository,
        widgetPlacementRepository,
        folderRepository,
        backupRepository,
        automationRuleRepository,
    )

    @Test
    fun `bundles every repository's data and hands it to BackupRepository`() = runTest {
        // Given one active facet with a favorite, one dock app, one default favorite, one widget
        val facet = Facet(
            id = 7,
            name = "Work",
            position = 0,
            appListLayout = AppListLayout.TWO_COLUMN,
            appListColumnAlignment = AppListColumnAlignment.MIRRORED,
            appListGridColumns = AppListGridColumns.SIX,
            appListGridDisplayMode = AppListGridDisplayMode.TEXT,
            appListShrinkToFit = com.facetlauncher.app.data.model.AppListShrinkToFit.ON,
        )
        `when`(settingsRepository.settings).thenReturn(
            flowOf(
                LauncherSettings(
                    activeFacetId = 7,
                    appListLayout = AppListLayout.GRID,
                    appListColumnAlignment = AppListColumnAlignment.BOTH_RIGHT,
                    appListGridColumns = AppListGridColumns.FIVE,
                    appListGridDisplayMode = AppListGridDisplayMode.TEXT,
                    appListShrinkToFit = com.facetlauncher.app.data.model.AppListShrinkToFit.ON,
                    iconScalePercent = 112,
                    showNotificationsInAppMenu = false,
                    homeOpensSearch = true,
                    doubleTapToLock = true,
                ),
            ),
        )
        `when`(facetRepository.observeFacets()).thenReturn(flowOf(listOf(facet)))
        `when`(placementRepository.getRawApps(PlacementTarget(PlacementList.FAVORITES, 7))).thenReturn(
            listOf(AppPlacementEntity(list = PlacementList.FAVORITES, id = 1, facetId = 7, packageName = "com.example.a", activityName = ".Main", position = 0)),
        )
        `when`(placementRepository.getRawApps(PlacementTarget(PlacementList.DOCK, 7))).thenReturn(
            listOf(AppPlacementEntity(list = PlacementList.DOCK, id = 1, facetId = 7, packageName = "com.example.d", activityName = ".Main", position = 0)),
        )
        `when`(placementRepository.getRawFolderPlacements(PlacementTarget(PlacementList.DOCK, 7))).thenReturn(emptyList())
        `when`(placementRepository.getRawFolderPlacements(PlacementTarget(PlacementList.FAVORITES, 7))).thenReturn(emptyList())
        `when`(widgetPlacementRepository.observeAll()).thenReturn(
            flowOf(listOf(WidgetPlacementEntity(appWidgetId = 42, providerPackageName = "com.example.widgets", providerClassName = ".W", row = 1, col = 2, colSpan = 2, rowSpan = 1, landscapeOrder = 3))),
        )
        val uri = mock(Uri::class.java)

        // When exporting
        val bundle = useCase(uri)

        // Then the returned (and written) bundle reflects every source, with the active facet resolved to its index
        verify(backupRepository).writeBackup(uri, bundle)
        assertEquals(1, bundle.facets.size)
        assertEquals("Work", bundle.facets[0].name)
        assertEquals(1, bundle.facets[0].favorites.size)
        assertEquals("com.example.a", bundle.facets[0].favorites[0].packageName)
        assertEquals("TWO_COLUMN", bundle.facets[0].appListLayout)
        assertEquals("MIRRORED", bundle.facets[0].appListColumnAlignment)
        assertEquals("SIX", bundle.facets[0].appListGridColumns)
        assertEquals("TEXT", bundle.facets[0].appListGridDisplayMode)
        assertEquals("ON", bundle.facets[0].appListShrinkToFit)
        assertEquals("ON", bundle.settings.appListShrinkToFit)
        assertEquals(112, bundle.settings.iconScalePercent)
        assertEquals("GRID", bundle.settings.appListLayout)
        assertEquals("BOTH_RIGHT", bundle.settings.appListColumnAlignment)
        assertEquals("FIVE", bundle.settings.appListGridColumns)
        assertEquals(false, bundle.settings.showNotificationsInAppMenu)
        assertEquals(true, bundle.settings.homeOpensSearch)
        assertEquals(true, bundle.settings.doubleTapToLock)
        assertEquals("TEXT", bundle.settings.appListGridDisplayMode)
        assertEquals(0, bundle.settings.activeFacetIndex)
        assertEquals(1, bundle.facets[0].dockApps.size)
        assertEquals("com.example.d", bundle.facets[0].dockApps[0].packageName)
        // The launcher-wide lists no longer exist, so none is written
        assertEquals(0, bundle.dockApps.size)
        assertEquals(0, bundle.defaultFavoriteApps.size)
        assertEquals(1, bundle.widgetPlacements.size)
        assertEquals("com.example.widgets", bundle.widgetPlacements[0].providerPackageName)
        assertEquals(2, bundle.widgetPlacements[0].colSpan)
        assertEquals(3, bundle.widgetPlacements[0].landscapeOrder)
    }

    @Test
    fun `no active facet leaves activeFacetIndex null`() = runTest {
        `when`(settingsRepository.settings).thenReturn(flowOf(LauncherSettings()))
        `when`(facetRepository.observeFacets()).thenReturn(flowOf(emptyList()))
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        val uri = mock(Uri::class.java)

        val bundle = useCase(uri)

        assertNull(bundle.settings.activeFacetIndex)
    }

    @Test
    fun `exports the landscape row position and column alignment for the launcher and each facet`() = runTest {
        val facet = Facet(
            id = 7, name = "Work", position = 0,
            landscapeAppRowPosition = AppRowPosition.RIGHT, landscapeAppListColumnAlignment = AppListColumnAlignment.BOTH_RIGHT,
        )
        `when`(settingsRepository.settings).thenReturn(
            flowOf(LauncherSettings(landscape = LandscapeOverrides(appRowPosition = AppRowPosition.CENTER, appListColumnAlignment = AppListColumnAlignment.MIRRORED))),
        )
        `when`(facetRepository.observeFacets()).thenReturn(flowOf(listOf(facet)))
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        for (target in listOf(PlacementTarget(PlacementList.FAVORITES, 7), PlacementTarget(PlacementList.DOCK, 7))) {
            `when`(placementRepository.getRawApps(target)).thenReturn(emptyList())
            `when`(placementRepository.getRawFolderPlacements(target)).thenReturn(emptyList())
        }

        val bundle = useCase(mock(Uri::class.java))

        assertEquals("CENTER", bundle.settings.landscapeAppRowPosition)
        assertEquals("MIRRORED", bundle.settings.landscapeAppListColumnAlignment)
        assertEquals("RIGHT", bundle.facets[0].landscapeAppRowPosition)
        assertEquals("BOTH_RIGHT", bundle.facets[0].landscapeAppListColumnAlignment)
    }

    @Test
    fun `exports the clock and list settings for the launcher and each facet`() = runTest {
        val facet = Facet(
            id = 7, name = "Work", position = 0,
            clockAlignment = ClockAlignment.RIGHT, clockZoneHeightDp = 210f,
            appListVerticalAlignment = AppListVerticalAlignment.TOP,
            landscapeClockAlignment = ClockAlignment.CENTER, landscapeClockZoneHeightDp = 300f,
            landscapeAppListVerticalAlignment = AppListVerticalAlignment.BOTTOM,
        )
        `when`(settingsRepository.settings).thenReturn(
            flowOf(
                LauncherSettings(
                    clockAlignment = ClockAlignment.RIGHT, clockZoneHeightDp = 240f,
                    appListVerticalAlignment = AppListVerticalAlignment.TOP, recentlyInstalledPosition = RecentlyInstalledPosition.SHOW_LAST,
                    searchSettingsEnabled = true,
                    searchHiddenAppsEnabled = true,
                    iconPackPackage = "com.example.pack", iconPackFallback = com.facetlauncher.app.data.model.IconPackFallback.KEEP_DEFAULT, forceIconShape = true,
                    landscape = LandscapeOverrides(clockAlignment = ClockAlignment.LEFT, clockZoneHeightDp = 280f, appListVerticalAlignment = AppListVerticalAlignment.TOP),
                ),
            ),
        )
        `when`(facetRepository.observeFacets()).thenReturn(flowOf(listOf(facet)))
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        for (target in listOf(PlacementTarget(PlacementList.FAVORITES, 7), PlacementTarget(PlacementList.DOCK, 7))) {
            `when`(placementRepository.getRawApps(target)).thenReturn(emptyList())
            `when`(placementRepository.getRawFolderPlacements(target)).thenReturn(emptyList())
        }

        val bundle = useCase(mock(Uri::class.java))

        val settings = bundle.settings
        assertEquals("RIGHT", settings.clockAlignment)
        assertEquals(240f, settings.clockZoneHeightDp)
        assertEquals("TOP", settings.appListVerticalAlignment)
        assertEquals("SHOW_LAST", settings.recentlyInstalledPosition)
        assertEquals(true, settings.searchSettingsEnabled)
        assertEquals(true, settings.searchHiddenAppsEnabled)
        assertEquals("com.example.pack", settings.iconPackPackage)
        assertEquals("KEEP_DEFAULT", settings.iconPackFallback)
        assertEquals(true, settings.forceIconShape)
        assertEquals("LEFT", settings.landscapeClockAlignment)
        assertEquals(280f, settings.landscapeClockZoneHeightDp)
        assertEquals("TOP", settings.landscapeAppListVerticalAlignment)
        val exported = bundle.facets[0]
        assertEquals("RIGHT", exported.clockAlignment)
        assertEquals(210f, exported.clockZoneHeightDp)
        assertEquals("TOP", exported.appListVerticalAlignment)
        assertEquals("CENTER", exported.landscapeClockAlignment)
        assertEquals(300f, exported.landscapeClockZoneHeightDp)
        assertEquals("BOTTOM", exported.landscapeAppListVerticalAlignment)
    }

    @Test
    fun `exports each facet's UUID and the automation rules in order pointing at those UUIDs`() = runTest {
        // Given two facets and two rules, one switching to the other facet when it ends
        val work = Facet(id = 7, uuid = "work-uuid", name = "Work", position = 0)
        val home = Facet(id = 8, uuid = "home-uuid", name = "Home", position = 1)
        val headphones = AutomationRule(id = 3, targetFacetId = 7, trigger = AutomationTrigger.Headphones(), endBehavior = RuleEndBehavior.SwitchTo(8))
        val wifi = AutomationRule(id = 1, targetFacetId = 8, trigger = AutomationTrigger.Wifi("Home"), enabled = false)
        `when`(settingsRepository.settings).thenReturn(flowOf(LauncherSettings()))
        `when`(facetRepository.observeFacets()).thenReturn(flowOf(listOf(work, home)))
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        for (facetId in listOf(7L, 8L)) {
            for (target in listOf(PlacementTarget(PlacementList.FAVORITES, facetId), PlacementTarget(PlacementList.DOCK, facetId))) {
                `when`(placementRepository.getRawApps(target)).thenReturn(emptyList())
                `when`(placementRepository.getRawFolderPlacements(target)).thenReturn(emptyList())
            }
        }
        `when`(automationRuleRepository.getRules()).thenReturn(listOf(headphones, wifi))

        // When exporting
        val bundle = useCase(mock(Uri::class.java))

        // Then the facets carry their UUIDs, and the rules keep their order and point at them
        assertEquals(listOf("work-uuid", "home-uuid"), bundle.facets.map { it.uuid })
        assertEquals(
            listOf(
                BackupAutomationRule(targetFacetUuid = "work-uuid", endBehavior = "SWITCH_TO", endFacetUuid = "home-uuid", triggerType = "HEADPHONES"),
                BackupAutomationRule(enabled = false, targetFacetUuid = "home-uuid", endBehavior = "RETURN_TO_BASELINE", triggerType = "WIFI", wifiSsid = "Home"),
            ),
            bundle.automationRules,
        )
    }

    @Test
    fun `exports the drawer groups in order and each choice by its group's index`() = runTest {
        // Given two groups and choices, one of them pointing at a group that no longer exists
        val social = com.facetlauncher.app.data.model.DrawerGroup(10L, "", com.facetlauncher.app.data.model.StarterGroup.SOCIAL, "people", setOf(com.facetlauncher.app.data.model.AppCategory.SOCIAL))
        val kids = com.facetlauncher.app.data.model.DrawerGroup(20L, "Kids", null, "heart", emptySet())
        val groups = mock(com.facetlauncher.app.data.DrawerGroupRepository::class.java)
        `when`(groups.getGroups()).thenReturn(listOf(social, kids))
        `when`(groups.getAssignments()).thenReturn(
            mapOf(
                "com.b" to GroupAssignment(20L, com.facetlauncher.app.data.model.GroupSource.USER),
                "com.a" to GroupAssignment(10L, com.facetlauncher.app.data.model.GroupSource.SMART),
                "com.gone" to GroupAssignment(99L, com.facetlauncher.app.data.model.GroupSource.USER),
            ),
        )
        `when`(settingsRepository.settings).thenReturn(flowOf(LauncherSettings()))
        `when`(facetRepository.observeFacets()).thenReturn(flowOf(emptyList()))
        `when`(widgetPlacementRepository.observeAll()).thenReturn(flowOf(emptyList()))
        val exporter = ExportBackupUseCase(
            settingsRepository, facetRepository, placementRepository, widgetPlacementRepository,
            folderRepository, backupRepository, automationRuleRepository, drawerGroupRepository = groups,
        )

        // When exporting
        val bundle = exporter(mock(Uri::class.java))

        // Then the groups keep their order, and choices are sorted by package with the index of their group
        assertEquals(listOf("", "Kids"), bundle.drawerGroups.map { it.name })
        assertEquals("SOCIAL", bundle.drawerGroups[0].starter)
        assertEquals(listOf("SOCIAL"), bundle.drawerGroups[0].categories)
        assertEquals(
            listOf(
                com.facetlauncher.app.data.model.BackupGroupAssignment("com.a", 0, "SMART"),
                com.facetlauncher.app.data.model.BackupGroupAssignment("com.b", 1, "USER"),
            ),
            bundle.groupAssignments,
        )
    }
}
