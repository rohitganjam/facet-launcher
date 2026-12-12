package com.facetlauncher.app.ui.settings

import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.ImmutableList
import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerFolderDisplayMode
import com.facetlauncher.app.data.model.DrawerGridDensity
import com.facetlauncher.app.data.model.DrawerListItemSize
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.HomeWallpaper
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.RecentlyInstalledPosition
import com.facetlauncher.app.data.model.SearchBarPosition
import com.facetlauncher.app.ui.components.SettingsScreenHeader
import com.facetlauncher.app.ui.components.CardDivider
import com.facetlauncher.app.ui.components.LabeledDropdownRow
import com.facetlauncher.app.ui.components.LocalSettingsRowInset
import com.facetlauncher.app.ui.components.SettingsCard
import com.facetlauncher.app.ui.components.SettingsToggleRow
import com.facetlauncher.app.ui.components.StickyHeaderLayout
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.SurfaceContainer

/** Settings → Appearance → App Drawer (global only). */
@Composable
fun AppDrawerSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenEditGroups: () -> Unit = {},
    viewModel: AppDrawerSettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val homeWallpaper by viewModel.homeWallpaper.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()

    val requestContactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setSearchContactsEnabled(granted)
    }

    AppDrawerSettingsContent(
        settings = settings,
        homeWallpaper = homeWallpaper,
        installedApps = installedApps,
        onBack = onBack,
        onOpenEditGroups = onOpenEditGroups,
        onDrawerPresentationChange = viewModel::setDrawerPresentation,
        onDrawerGridDensityChange = viewModel::setDrawerGridDensity,
        onDrawerListItemSizeChange = viewModel::setDrawerListItemSize,
        onShowDrawerIconsChange = viewModel::setShowDrawerIcons,
        onShowDrawerLabelsChange = viewModel::setShowDrawerLabels,
        onSearchContactsToggle = { enabled ->
            // Turning it on triggers the real request; the launcher's own callback (above) is
            // what actually persists the new value once the user responds. Turning it off needs
            // no permission dance — just write the value directly.
            if (enabled) requestContactsPermission.launch(Manifest.permission.READ_CONTACTS) else viewModel.setSearchContactsEnabled(false)
        },
        onSearchSettingsToggle = viewModel::setSearchSettingsEnabled,
        onSearchBarPositionChange = viewModel::setSearchBarPosition,
        onDrawerFolderDisplayModeChange = viewModel::setDrawerFolderDisplayMode,
        onRecentlyInstalledPositionChange = viewModel::setRecentlyInstalledPosition,
        modifier = modifier,
    )
}

@Composable
private fun AppDrawerSettingsContent(
    settings: LauncherSettings,
    homeWallpaper: HomeWallpaper,
    installedApps: ImmutableList<AppInfo>,
    onBack: () -> Unit,
    onOpenEditGroups: () -> Unit,
    onDrawerPresentationChange: (DrawerPresentation) -> Unit,
    onDrawerGridDensityChange: (DrawerGridDensity) -> Unit,
    onDrawerListItemSizeChange: (DrawerListItemSize) -> Unit,
    onShowDrawerIconsChange: (Boolean) -> Unit,
    onShowDrawerLabelsChange: (Boolean) -> Unit,
    onSearchContactsToggle: (Boolean) -> Unit,
    onSearchSettingsToggle: (Boolean) -> Unit,
    onSearchBarPositionChange: (SearchBarPosition) -> Unit,
    onDrawerFolderDisplayModeChange: (DrawerFolderDisplayMode) -> Unit,
    onRecentlyInstalledPositionChange: (RecentlyInstalledPosition) -> Unit,
    modifier: Modifier = Modifier,
) {
    StickyHeaderLayout(
        modifier = modifier,
        header = { SettingsScreenHeader(title = stringResource(R.string.app_drawer_settings_header_title), onBack = onBack) },
        content = { headerHeight ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SurfaceContainer)
                    .testTag("app_drawer_settings_screen")
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 24.dp),
                contentPadding = PaddingValues(top = headerHeight, bottom = 24.dp),
            ) {
                item {
                    AppDrawerSettingsPreview(settings = settings, wallpaper = homeWallpaper, installedApps = installedApps, modifier = Modifier.padding(bottom = 16.dp))
                }
                item {
                    AppDrawerSettingsCard(
                        settings = settings,
                        onDrawerPresentationChange = onDrawerPresentationChange,
                        onDrawerGridDensityChange = onDrawerGridDensityChange,
                        onDrawerListItemSizeChange = onDrawerListItemSizeChange,
                        onShowDrawerIconsChange = onShowDrawerIconsChange,
                        onShowDrawerLabelsChange = onShowDrawerLabelsChange,
                        onSearchContactsToggle = onSearchContactsToggle,
                        onSearchSettingsToggle = onSearchSettingsToggle,
                        onSearchBarPositionChange = onSearchBarPositionChange,
                        onDrawerFolderDisplayModeChange = onDrawerFolderDisplayModeChange,
                        onRecentlyInstalledPositionChange = onRecentlyInstalledPositionChange,
                        onOpenEditGroups = onOpenEditGroups,
                    )
                }
            }
        },
    )
}

@Composable
private fun AppDrawerSettingsCard(
    settings: LauncherSettings,
    onDrawerPresentationChange: (DrawerPresentation) -> Unit,
    onDrawerGridDensityChange: (DrawerGridDensity) -> Unit,
    onDrawerListItemSizeChange: (DrawerListItemSize) -> Unit,
    onShowDrawerIconsChange: (Boolean) -> Unit,
    onShowDrawerLabelsChange: (Boolean) -> Unit,
    onSearchContactsToggle: (Boolean) -> Unit,
    onSearchSettingsToggle: (Boolean) -> Unit,
    onSearchBarPositionChange: (SearchBarPosition) -> Unit,
    onDrawerFolderDisplayModeChange: (DrawerFolderDisplayMode) -> Unit,
    onRecentlyInstalledPositionChange: (RecentlyInstalledPosition) -> Unit,
    onOpenEditGroups: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presentation = settings.drawerPresentation

    // Full bleed for the Groups row, so its press highlight spans the card; the other rows pad themselves.
    SettingsCard(modifier = modifier, fullBleedRows = true) {
        LabeledDropdownRow(
            title = stringResource(R.string.app_drawer_show_apps_as),
            options = DrawerPresentation.entries,
            selected = presentation,
            label = { stringResource(it.displayNameRes) },
            onSelect = onDrawerPresentationChange,
            testTag = "drawer_presentation_row",
        )
        if (presentation == DrawerPresentation.TABS) {
            CardDivider()
            ClickableRow(
                title = stringResource(R.string.app_drawer_groups_row),
                subtitle = stringResource(R.string.app_drawer_groups_row_subtitle),
                onClick = onOpenEditGroups,
                testTag = "drawer_groups_row",
            )
        }
        DrawerPresentationDetailRows(
            settings = settings,
            onDrawerGridDensityChange = onDrawerGridDensityChange,
            onDrawerListItemSizeChange = onDrawerListItemSizeChange,
            onShowDrawerIconsChange = onShowDrawerIconsChange,
            onShowDrawerLabelsChange = onShowDrawerLabelsChange,
        )
        DrawerSearchAndOrderRows(
            settings = settings,
            onSearchContactsToggle = onSearchContactsToggle,
            onSearchSettingsToggle = onSearchSettingsToggle,
            onSearchBarPositionChange = onSearchBarPositionChange,
            onDrawerFolderDisplayModeChange = onDrawerFolderDisplayModeChange,
            onRecentlyInstalledPositionChange = onRecentlyInstalledPositionChange,
        )
    }
}

@Composable
private fun ColumnScope.DrawerSearchAndOrderRows(
    settings: LauncherSettings,
    onSearchContactsToggle: (Boolean) -> Unit,
    onSearchSettingsToggle: (Boolean) -> Unit,
    onSearchBarPositionChange: (SearchBarPosition) -> Unit,
    onDrawerFolderDisplayModeChange: (DrawerFolderDisplayMode) -> Unit,
    onRecentlyInstalledPositionChange: (RecentlyInstalledPosition) -> Unit,
) {
    CardDivider()
    LabeledDropdownRow(
        title = stringResource(R.string.app_drawer_search_bar_position),
        options = SearchBarPosition.entries,
        selected = settings.searchBarPosition,
        label = { stringResource(it.displayNameRes) },
        onSelect = onSearchBarPositionChange,
        testTag = "search_bar_position_row",
    )
    CardDivider()
    SettingsToggleRow(
        modifier = Modifier.padding(horizontal = LocalSettingsRowInset.current),
        title = stringResource(R.string.app_drawer_search_contacts_title),
        subtitle = stringResource(R.string.app_drawer_search_contacts_subtitle),
        checked = settings.searchContactsEnabled,
        onCheckedChange = onSearchContactsToggle,
        testTag = "search_contacts_toggle",
    )
    CardDivider()
    SettingsToggleRow(
        modifier = Modifier.padding(horizontal = LocalSettingsRowInset.current),
        title = stringResource(R.string.app_drawer_search_settings_title),
        subtitle = stringResource(R.string.app_drawer_search_settings_subtitle),
        checked = settings.searchSettingsEnabled,
        onCheckedChange = onSearchSettingsToggle,
        testTag = "search_settings_toggle",
    )
    CardDivider()
    LabeledDropdownRow(
        title = stringResource(R.string.app_drawer_folders_in_drawer),
        options = DrawerFolderDisplayMode.entries,
        selected = settings.drawerFolderDisplayMode,
        label = { stringResource(it.displayNameRes) },
        onSelect = onDrawerFolderDisplayModeChange,
        testTag = "drawer_folder_display_mode_row",
    )
    CardDivider()
    LabeledDropdownRow(
        title = stringResource(R.string.app_drawer_recently_installed_position),
        options = RecentlyInstalledPosition.entries,
        selected = settings.recentlyInstalledPosition,
        label = { stringResource(it.displayNameRes) },
        onSelect = onRecentlyInstalledPositionChange,
        testTag = "recently_installed_position_row",
    )
}

@Composable
private fun ColumnScope.DrawerPresentationDetailRows(
    settings: LauncherSettings,
    onDrawerGridDensityChange: (DrawerGridDensity) -> Unit,
    onDrawerListItemSizeChange: (DrawerListItemSize) -> Unit,
    onShowDrawerIconsChange: (Boolean) -> Unit,
    onShowDrawerLabelsChange: (Boolean) -> Unit,
) {
    val presentation = settings.drawerPresentation
    if (presentation.isGrid) {
        CardDivider()
        LabeledDropdownRow(
            title = stringResource(R.string.app_drawer_grid_density),
            options = DrawerGridDensity.entries,
            selected = settings.drawerGridDensity,
            label = { stringResource(it.displayNameRes) },
            onSelect = onDrawerGridDensityChange,
            testTag = "drawer_grid_size_row",
        )
    }
    if (presentation == DrawerPresentation.LIST) {
        CardDivider()
        LabeledDropdownRow(
            title = stringResource(R.string.app_drawer_list_item_size),
            options = DrawerListItemSize.entries,
            selected = settings.drawerListItemSize,
            label = { stringResource(it.displayNameRes) },
            onSelect = onDrawerListItemSizeChange,
            testTag = "drawer_list_item_size_row",
        )
        CardDivider()
        SettingsToggleRow(
            modifier = Modifier.padding(horizontal = LocalSettingsRowInset.current),
            title = stringResource(R.string.app_drawer_show_icons_title),
            subtitle = stringResource(R.string.app_drawer_show_icons_subtitle),
            checked = settings.showDrawerIcons,
            onCheckedChange = onShowDrawerIconsChange,
            testTag = "show_drawer_icons_toggle",
        )
    }
    if (presentation.isGrid) {
        CardDivider()
        SettingsToggleRow(
            modifier = Modifier.padding(horizontal = LocalSettingsRowInset.current),
            title = stringResource(R.string.app_drawer_show_labels_title),
            subtitle = stringResource(R.string.app_drawer_show_labels_subtitle),
            checked = settings.showDrawerLabels,
            onCheckedChange = onShowDrawerLabelsChange,
            testTag = "show_drawer_labels_toggle",
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppDrawerSettingsScreenPreview() {
    FacetLauncherTheme {
        AppDrawerSettingsContent(
            settings = LauncherSettings(),
            homeWallpaper = HomeWallpaper.Unavailable,
            installedApps = persistentListOf(),
            onBack = {},
            onOpenEditGroups = {},
            onDrawerPresentationChange = {},
            onDrawerGridDensityChange = {},
            onDrawerListItemSizeChange = {},
            onShowDrawerIconsChange = {},
            onShowDrawerLabelsChange = {},
            onSearchContactsToggle = {},
            onSearchSettingsToggle = {},
            onSearchBarPositionChange = {},
            onDrawerFolderDisplayModeChange = {},
            onRecentlyInstalledPositionChange = {},
        )
    }
}
