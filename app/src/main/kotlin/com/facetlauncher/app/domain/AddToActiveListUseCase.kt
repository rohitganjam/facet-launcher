package com.facetlauncher.app.domain

import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.PlacementList
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** What a hidden part of Home already holds. */
data class HiddenContent(val apps: Int, val folders: Int)

/** An add waiting for the user to say whether the hidden [list] should show. */
data class HiddenAdd(val list: PlacementList, val item: PlacedItem, val content: HiddenContent)

/**
 * F12's long-press "Add to Dock" / "Add to Favorites" (and the facet-scoped variants): appends an
 * app or a folder to the end of [PlacementList]'s list for the active facet ([ResolveActivePlacementTargetUseCase]).
 */
class AddToActiveListUseCase @Inject constructor(
    private val resolveTarget: ResolveActivePlacementTargetUseCase,
    private val placementRepository: PlacementRepository,
    private val observePlacedItems: ObservePlacedItemsUseCase,
    private val facetRepository: FacetRepository,
) {
    /** What the active facet's [list] already holds when Home does not show it, to ask about before adding; `null` when it shows. */
    suspend fun hiddenContent(list: PlacementList): HiddenContent? {
        val target = resolveTarget(list) ?: return null
        val facet = facetRepository.getById(target.facetId) ?: return null
        if (if (list == PlacementList.DOCK) facet.showDock else facet.showAppList) return null
        val items = observePlacedItems.shownItems(target).first()
        val apps = items.count { it is PlacedItem.SingleApp }
        return HiddenContent(apps = apps, folders = items.size - apps)
    }

    /** Puts the active facet's [list] back on Home. */
    suspend fun show(list: PlacementList) {
        val id = resolveTarget(list)?.facetId ?: return
        if (list == PlacementList.DOCK) facetRepository.setShowDock(id, true) else facetRepository.setShowAppList(id, true)
    }

    suspend operator fun invoke(list: PlacementList, item: PlacedItem) {
        val target = resolveTarget(list) ?: return
        // Item-counted, not app-counted — a folder occupies a slot too, and an app-only count
        // would let a new app's computed position collide with an existing folder's.
        val position = observePlacedItems.items(target).first().size
        when (item) {
            is PlacedItem.SingleApp -> placementRepository.addApp(target, item.app, position)
            is PlacedItem.FolderItem -> placementRepository.placeFolder(target, item.folder.id, position)
        }
    }
}
