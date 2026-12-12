package com.facetlauncher.app.domain

import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.GroupSource
import javax.inject.Inject
import kotlinx.coroutines.flow.collect

/**
 * Gives every app a stored group the first time it is seen (first use and every install after): the smart group for its
 * category, else the fallback. Never moves an app that already has a choice.
 */
class PlaceAppsInGroupsUseCase @Inject constructor(
    private val getInstalledApps: GetInstalledAppsUseCase,
    private val groups: DrawerGroupRepository,
) {
    /** Runs for the app's whole lifetime, so an install while Facet is in front is placed at once. */
    suspend fun keepPlaced() = getInstalledApps.observe().collect { place(it) }

    suspend fun place(apps: List<AppInfo>) {
        groups.ensureSeeded()
        val placed = placeNewApps(apps, groups.getGroups(), groups.getAssignments())
        groups.assignAll(placed, GroupSource.SMART)
    }
}
