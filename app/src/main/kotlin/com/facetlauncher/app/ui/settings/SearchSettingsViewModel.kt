package com.facetlauncher.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.apply
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.data.model.LauncherSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Settings → App Drawer → Search: what search covers, and whether a Home press opens it. Global only. */
@HiltViewModel
class SearchSettingsViewModel @Inject constructor(private val settingsRepository: SettingsRepository) : ViewModel() {

    val settings: StateFlow<LauncherSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LauncherSettings())

    fun change(change: DrawerSettingChange) {
        viewModelScope.launch { settingsRepository.apply(change) }
    }

    fun setHomeOpensSearch(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHomeOpensSearch(enabled) }
    }
}
