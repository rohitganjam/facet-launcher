package com.facetlauncher.app.domain

import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.model.AppListLimits
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacementTarget
import com.facetlauncher.app.data.model.vaultKey
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Shows an app in a facet again. A hidden app holds no slot, so the dock or Favorites may have filled up meanwhile: then
 * what was added since stays and the app is taken off that list. With room it returns to where it was.
 */
class UnhideAppUseCase @Inject constructor(
    private val hiddenAppRepository: HiddenAppRepository,
    private val placementRepository: PlacementRepository,
    private val observePlacedItems: ObservePlacedItemsUseCase,
) {
    suspend operator fun invoke(facetId: Long, key: String) {
        removeWhereFull(PlacementTarget(PlacementList.DOCK, facetId), key, AppListLimits.MAX_DOCK_APPS)
        removeWhereFull(PlacementTarget(PlacementList.FAVORITES, facetId), key, AppListLimits.MAX_FAVORITES)
        hiddenAppRepository.unhide(facetId, key)
    }

    private suspend fun removeWhereFull(target: PlacementTarget, key: String, limit: Int) {
        val placed = observePlacedItems.items(target).first()
            .mapNotNull { item -> (item as? PlacedItem.SingleApp)?.app?.takeIf { it.vaultKey == key } }
        if (placed.isEmpty()) return
        // Still hidden here, so these are the slots taken without it.
        val room = (limit - observePlacedItems.shownItems(target).first().size).coerceAtLeast(0)
        placed.drop(room).forEach { placementRepository.removeApp(target, it) }
    }
}
