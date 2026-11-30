package com.facetlauncher.app.domain

import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** The `vaultKey`s the active facet hides, live. */
class ObserveHiddenAppsUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val hiddenAppRepository: HiddenAppRepository,
) {
    operator fun invoke(): Flow<Set<String>> =
        combine(settingsRepository.settings, hiddenAppRepository.observeAll()) { settings, byFacet -> byFacet[settings.activeFacetId].orEmpty() }
            .distinctUntilChanged()
}
