package com.facetlauncher.app.data.model

/** One change to an App Drawer setting. */
sealed interface DrawerSettingChange {
    data class Presentation(val value: DrawerPresentation) : DrawerSettingChange
    data class GridDensity(val value: DrawerGridDensity) : DrawerSettingChange
    data class ListItemSize(val value: DrawerListItemSize) : DrawerSettingChange
    data class ShowIcons(val enabled: Boolean) : DrawerSettingChange
    data class ShowLabels(val enabled: Boolean) : DrawerSettingChange
    data class SearchContacts(val enabled: Boolean) : DrawerSettingChange
    data class SearchSettings(val enabled: Boolean) : DrawerSettingChange
    data class SearchHiddenApps(val enabled: Boolean) : DrawerSettingChange
    data class SearchPosition(val value: SearchBarPosition) : DrawerSettingChange
    data class FolderDisplay(val value: DrawerFolderDisplayMode) : DrawerSettingChange
    data class RecentlyInstalled(val value: RecentlyInstalledPosition) : DrawerSettingChange
}
