package com.facetlauncher.app.domain

import com.facetlauncher.app.data.model.FacetLayoutPreset
import com.facetlauncher.app.data.EntitlementRepository
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.model.notifications
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.FacetLimits
import kotlinx.coroutines.flow.first
import javax.inject.Inject

sealed interface AddFacetResult {
    data class Added(val facet: Facet) : AddFacetResult

    /** The user is at their limit; nothing was added. */
    data object LimitReached : AddFacetResult
}

/** Adds a facet unless the user is at their limit ([FacetLimits]: 3 free, 10 with Pro). */
class AddFacetUseCase @Inject constructor(
    private val facetRepository: FacetRepository,
    private val entitlementRepository: EntitlementRepository,
    private val applyFacetDefaults: ApplyFacetDefaultsUseCase,
    private val settingsRepository: SettingsRepository,
) {
    /** The new facet starts from the launcher defaults, then takes [layout] if one was chosen. */
    suspend operator fun invoke(layout: FacetLayoutPreset? = null): AddFacetResult {
        val count = facetRepository.observeFacets().first().size
        return if (FacetLimits.canAdd(count, entitlementRepository.isPro.value)) {
            val facet = facetRepository.addFacet()
            applyFacetDefaults.applyAll(facet.id)
            layout?.let { facetRepository.applyLayout(facet.id, it, settingsRepository.settings.first().notifications) }
            AddFacetResult.Added(facet)
        } else {
            AddFacetResult.LimitReached
        }
    }
}
