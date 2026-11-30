package com.facetlauncher.app.domain

import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.FolderRepository
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.model.itemsWithoutHidden
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.local.AppPlacementEntity
import com.facetlauncher.app.data.local.FolderPlacementEntity
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacementTarget
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * Joins stored Dock/Favorites rows against the live installed-app and folder lists: an entry whose
 * app is no longer installed (or whose folder is gone) is dropped, live, so an uninstall collapses
 * the list immediately.
 */
class ObservePlacedItemsUseCase @Inject constructor(
    private val placementRepository: PlacementRepository,
    private val folderRepository: FolderRepository,
    private val appRepository: AppRepository,
    // Defaulted so tests that don't cover hidden apps needn't build one; Hilt always supplies it.
    private val hiddenAppRepository: HiddenAppRepository? = null,
) {

    /** The Home grid cells saved for the target, both orientations. */
    fun gridCells(target: PlacementTarget): Flow<SavedGridCells> =
        combine(placementRepository.observeGridCells(target, landscape = false), placementRepository.observeGridCells(target, landscape = true)) { portrait, landscape ->
            SavedGridCells(portrait, landscape)
        }

    /** The target's apps only, in position order. */
    fun apps(target: PlacementTarget): Flow<List<AppInfo>> =
        combine(placementRepository.observeAppEntities(target), appRepository.observeInstalledApps()) { entities, installed ->
            hydrate(entities, indexByComponent(installed))
        }

    /**
     * [list] for every facet at once, keyed by facet id — for the facet carousel's preview cards.
     * Subscribes to the live installed-app list once and reuses it across all [facetIds].
     */
    fun appsForFacets(list: PlacementList, facetIds: List<Long>): Flow<Map<Long, List<AppInfo>>> {
        if (facetIds.isEmpty()) return flowOf(emptyMap())
        return combine(placementRepository.observeAppEntitiesForFacets(list, facetIds), appRepository.observeInstalledApps()) { perFacet, installed ->
            val installedByComponent = indexByComponent(installed)
            facetIds.indices.associate { index -> facetIds[index] to hydrate(perFacet[index], installedByComponent) }
        }
    }

    /** The target's full ordered content, apps and folders interleaved. A 0-app folder placed here is still emitted. */
    fun items(target: PlacementTarget): Flow<List<PlacedItem>> =
        combine(
            placementRepository.observeAppEntities(target),
            placementRepository.observeFolderPlacements(target),
            folderRepository.observeFolders(),
            appRepository.observeInstalledApps(),
        ) { appEntities, placements, folders, installed ->
            mergeItems(appEntities, placements, folders, indexByComponent(installed))
        }

    /**
     * [items] without what the target's facet hides: what its lists show, and what counts toward their limits, since a
     * hidden app holds no slot. [items] stays the stored list.
     */
    fun shownItems(target: PlacementTarget): Flow<List<PlacedItem>> {
        val hidden = hiddenAppRepository ?: return items(target)
        return combine(items(target), hidden.observe(target.facetId)) { items, keys -> items.itemsWithoutHidden(keys) }
    }

    /** Batched counterpart of [items] for [list], mirroring [appsForFacets]. */
    fun itemsForFacets(list: PlacementList, facetIds: List<Long>): Flow<Map<Long, List<PlacedItem>>> {
        if (facetIds.isEmpty()) return flowOf(emptyMap())
        return combine(
            placementRepository.observeAppEntitiesForFacets(list, facetIds),
            placementRepository.observeFolderPlacementsForFacets(list, facetIds),
            folderRepository.observeFolders(),
            appRepository.observeInstalledApps(),
        ) { perFacetApps, perFacetPlacements, folders, installed ->
            val installedByComponent = indexByComponent(installed)
            facetIds.indices.associate { index ->
                facetIds[index] to mergeItems(perFacetApps[index], perFacetPlacements[index], folders, installedByComponent)
            }
        }
    }

    private fun indexByComponent(installed: List<AppInfo>): Map<Triple<String, String, Int>, AppInfo> =
        installed.associateBy { Triple(it.packageName, it.activityName, it.userHandle.hashCode()) }

    private fun mergeItems(
        appEntities: List<AppPlacementEntity>,
        placements: List<FolderPlacementEntity>,
        folders: List<Folder>,
        installedByComponent: Map<Triple<String, String, Int>, AppInfo>,
    ): List<PlacedItem> {
        val foldersById = folders.associateBy { it.id }

        val appItems = appEntities.mapNotNull { entity ->
            installedByComponent[Triple(entity.packageName, entity.activityName, entity.userId)]?.let { app ->
                entity.position to PlacedItem.SingleApp(app)
            }
        }
        val folderItems = placements.mapNotNull { placement ->
            foldersById[placement.folderId]?.let { folder ->
                placement.position to PlacedItem.FolderItem(folder)
            }
        }
        return (appItems + folderItems).sortedBy { it.first }.map { it.second }
    }

    private fun hydrate(
        entities: List<AppPlacementEntity>,
        installedByComponent: Map<Triple<String, String, Int>, AppInfo>,
    ): List<AppInfo> {
        return entities.sortedBy { it.position }
            .mapNotNull { entity -> installedByComponent[Triple(entity.packageName, entity.activityName, entity.userId)] }
    }
}
