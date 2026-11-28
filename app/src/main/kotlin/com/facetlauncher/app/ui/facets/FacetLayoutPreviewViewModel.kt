package com.facetlauncher.app.ui.facets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.DefaultAppRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.WallpaperRepository
import com.facetlauncher.app.data.model.HomeWallpaper
import com.facetlauncher.app.domain.SelectPreviewAppsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Sample content for the Add facet sheet's layout previews. */
@HiltViewModel
class FacetLayoutPreviewViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    appRepository: AppRepository,
    private val wallpaperRepository: WallpaperRepository,
    private val defaultAppRepository: DefaultAppRepository,
    selectPreviewApps: SelectPreviewAppsUseCase,
) : ViewModel() {

    private val homeWallpaper = MutableStateFlow<HomeWallpaper>(HomeWallpaper.Unavailable)
    private val preferredPackages = MutableStateFlow<List<String>>(emptyList())

    val samples: StateFlow<FacetLayoutSamples> = combine(
        settingsRepository.settings,
        appRepository.observeInstalledApps(),
        homeWallpaper,
        preferredPackages,
    ) { settings, installed, wallpaper, preferred ->
        FacetLayoutSamples(
            settings = settings,
            homeWallpaper = wallpaper,
            apps = selectPreviewApps(installed, preferred, LAYOUT_PREVIEW_APPS).toImmutableList(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FacetLayoutSamples())

    init {
        viewModelScope.launch { preferredPackages.value = defaultAppRepository.getDefaultAppPackages() }
        refreshWallpaper()
    }

    /** The wallpaper may have changed since this was created. */
    fun refreshWallpaper() {
        viewModelScope.launch { homeWallpaper.value = wallpaperRepository.currentHomeWallpaper() }
    }
}
