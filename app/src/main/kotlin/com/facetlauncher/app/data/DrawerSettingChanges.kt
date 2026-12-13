package com.facetlauncher.app.data

import com.facetlauncher.app.data.model.DrawerSettingChange

/** Writes one change made on App Drawer's settings, from the Settings screen or the drawer's own sheet. */
suspend fun SettingsRepository.apply(change: DrawerSettingChange) = when (change) {
    is DrawerSettingChange.Presentation -> setDrawerPresentation(change.value)
    is DrawerSettingChange.GridDensity -> setDrawerGridDensity(change.value)
    is DrawerSettingChange.ListItemSize -> setDrawerListItemSize(change.value)
    is DrawerSettingChange.ShowIcons -> setShowDrawerIcons(change.enabled)
    is DrawerSettingChange.ShowLabels -> setShowDrawerLabels(change.enabled)
    is DrawerSettingChange.SearchContacts -> setSearchContactsEnabled(change.enabled)
    is DrawerSettingChange.SearchSettings -> setSearchSettingsEnabled(change.enabled)
    is DrawerSettingChange.SearchHiddenApps -> setSearchHiddenAppsEnabled(change.enabled)
    is DrawerSettingChange.SearchPosition -> setSearchBarPosition(change.value)
    is DrawerSettingChange.FolderDisplay -> setDrawerFolderDisplayMode(change.value)
    is DrawerSettingChange.RecentlyInstalled -> setRecentlyInstalledPosition(change.value)
}
