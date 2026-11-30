package com.facetlauncher.app.ui.hidden

import androidx.compose.runtime.Immutable
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppSortOption

@Immutable
data class HiddenAppsCallbacks(
    val onClose: () -> Unit = {},
    val onAppClick: (AppInfo) -> Unit = {},
    val onAppInfo: (AppInfo) -> Unit = {},
    val onUnhide: (AppInfo) -> Unit = {},
    val onAddApps: () -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onSortOptionChange: (AppSortOption) -> Unit = {},
    val onSortDirectionToggle: () -> Unit = {},
    val onToggle: (AppInfo) -> Unit = {},
    val onDonePicking: () -> Unit = {},
)
