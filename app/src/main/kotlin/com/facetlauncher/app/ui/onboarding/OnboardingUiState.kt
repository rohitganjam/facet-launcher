package com.facetlauncher.app.ui.onboarding

import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.HomeWallpaper
import com.facetlauncher.app.data.model.FacetLayoutPreset
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppListLimits
import com.facetlauncher.app.data.model.DrawerFolderDisplayMode
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.data.model.SearchBarPosition
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Home-setup step (`ONBOARDING_FLOW.md` step 2) state — the Dock and Favorites of the first facet
 * ([facetId], made at launch with the device's default Dock) and the Favorites/Recents/Most-used
 * content mode. Adding/removing apps happens on the full-screen pickers
 * ([com.facetlauncher.app.ui.dock.DockAppPickerScreen], [com.facetlauncher.app.ui.facets.FavoritesPickerScreen])
 * reused as-is from Settings; this state only carries what's needed to render the live dock/
 * favorites rows and drive their in-place drag-reorder.
 */
data class OnboardingUiState(
    /** The facet whose lists are being set up: the active one, null until it exists. */
    val facetId: Long? = null,
    /** Dock apps in their current order (the seeded defaults, until edited). */
    val dockApps: ImmutableList<AppInfo> = persistentListOf(),
    /** Favorited apps, in their favorites order. */
    val favoriteApps: ImmutableList<AppInfo> = persistentListOf(),
    /** Which source populates Home's app list — see `HomeAppsListSettingsScreen` for the same choice in Settings. */
    val listContentMode: ListContentMode = ListContentMode.FAVORITES,
    /** Only meaningful when [listContentMode] isn't [ListContentMode.FAVORITES] — see `HomeAppsListSettingsScreen`'s own identical row. */
    val appsToShowCount: Int = AppListLimits.DEFAULT_APPS_TO_SHOW,
    /** List vs Grid — see `AppDrawerSettingsScreen`'s own identical "Show apps as" row. */
    val drawerPresentation: DrawerPresentation = DrawerPresentation.LIST,
    val searchBarPosition: SearchBarPosition = SearchBarPosition.TOP,
    val searchContactsEnabled: Boolean = false,
    val searchSettingsEnabled: Boolean = false,
    val drawerFolderDisplayMode: DrawerFolderDisplayMode = DrawerFolderDisplayMode.DO_NOT_SHOW,
    /** The user's installed apps, for the drawer step's live preview. */
    val installedApps: ImmutableList<AppInfo> = persistentListOf(),
    val settings: LauncherSettings = LauncherSettings(),
    /** The layout chosen for the first facet. */
    val layout: FacetLayoutPreset = FacetLayoutPreset.CLASSIC,
    val homeWallpaper: HomeWallpaper = HomeWallpaper.Unavailable,
    /** Sample apps that fill the layout previews. */
    val layoutPreviewApps: ImmutableList<AppInfo> = persistentListOf(),
)
