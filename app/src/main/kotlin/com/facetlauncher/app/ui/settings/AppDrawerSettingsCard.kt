package com.facetlauncher.app.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.DrawerFolderDisplayMode
import com.facetlauncher.app.data.model.DrawerGridDensity
import com.facetlauncher.app.data.model.DrawerListItemSize
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.RecentlyInstalledPosition
import com.facetlauncher.app.data.model.SearchBarPosition
import com.facetlauncher.app.ui.components.CardDivider
import com.facetlauncher.app.ui.components.LabeledDropdownRow
import com.facetlauncher.app.ui.components.LocalSettingsRowInset
import com.facetlauncher.app.ui.components.SettingsCard
import com.facetlauncher.app.ui.components.SettingsToggleRow

/**
 * The App Drawer settings, on the Settings screen and in the drawer's own sheet. [onOpenEditGroups] null leaves the Groups row
 * out, [onOpenSearchSettings] null the Search row.
 */
@Composable
internal fun AppDrawerSettingsCard(
    settings: LauncherSettings,
    onChange: (DrawerSettingChange) -> Unit,
    onOpenEditGroups: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onOpenSearchSettings: (() -> Unit)? = null,
) {
    val presentation = settings.drawerPresentation

    // Full bleed for the Groups and Search rows, so their press highlight spans the card; the other rows pad themselves.
    SettingsCard(modifier = modifier, fullBleedRows = true) {
        LabeledDropdownRow(
            title = stringResource(R.string.app_drawer_show_apps_as),
            options = DrawerPresentation.entries,
            selected = presentation,
            label = { stringResource(it.displayNameRes) },
            onSelect = { onChange(DrawerSettingChange.Presentation(it)) },
            testTag = "drawer_presentation_row",
        )
        if (presentation == DrawerPresentation.TABS && onOpenEditGroups != null) {
            CardDivider()
            ClickableRow(
                title = stringResource(R.string.app_drawer_groups_row),
                subtitle = stringResource(R.string.app_drawer_groups_row_subtitle),
                onClick = onOpenEditGroups,
                testTag = "drawer_groups_row",
            )
        }
        PresentationRows(settings, onChange)
        SearchRows(settings, onChange, onOpenSearchSettings)
        OrderRows(settings, onChange)
    }
}

/** The rows that only the current layout has. */
@Composable
private fun ColumnScope.PresentationRows(settings: LauncherSettings, onChange: (DrawerSettingChange) -> Unit) {
    val presentation = settings.drawerPresentation
    if (presentation.isGrid) {
        CardDivider()
        LabeledDropdownRow(
            title = stringResource(R.string.app_drawer_grid_density),
            options = DrawerGridDensity.entries,
            selected = settings.drawerGridDensity,
            label = { stringResource(it.displayNameRes) },
            onSelect = { onChange(DrawerSettingChange.GridDensity(it)) },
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
            onSelect = { onChange(DrawerSettingChange.ListItemSize(it)) },
            testTag = "drawer_list_item_size_row",
        )
        CardDivider()
        SettingsToggleRow(
            modifier = Modifier.padding(horizontal = LocalSettingsRowInset.current),
            title = stringResource(R.string.app_drawer_show_icons_title),
            subtitle = stringResource(R.string.app_drawer_show_icons_subtitle),
            checked = settings.showDrawerIcons,
            onCheckedChange = { onChange(DrawerSettingChange.ShowIcons(it)) },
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
            onCheckedChange = { onChange(DrawerSettingChange.ShowLabels(it)) },
            testTag = "show_drawer_labels_toggle",
        )
    }
}

@Composable
private fun ColumnScope.SearchRows(settings: LauncherSettings, onChange: (DrawerSettingChange) -> Unit, onOpenSearchSettings: (() -> Unit)?) {
    CardDivider()
    LabeledDropdownRow(
        title = stringResource(R.string.app_drawer_search_bar_position),
        options = SearchBarPosition.entries,
        selected = settings.searchBarPosition,
        label = { stringResource(it.displayNameRes) },
        onSelect = { onChange(DrawerSettingChange.SearchPosition(it)) },
        testTag = "search_bar_position_row",
    )
    if (onOpenSearchSettings != null) {
        CardDivider()
        ClickableRow(
            title = stringResource(R.string.search_settings_row),
            subtitle = stringResource(settings.searchCoverage),
            onClick = onOpenSearchSettings,
            testTag = "drawer_search_row",
        )
    }
}

/** What search covers besides apps, as the Search row's subtitle. */
private val LauncherSettings.searchCoverage: Int
    get() = when {
        searchContactsEnabled && searchSettingsEnabled -> R.string.search_summary_contacts_and_settings
        searchContactsEnabled -> R.string.search_summary_contacts
        searchSettingsEnabled -> R.string.search_summary_settings
        else -> R.string.search_summary_apps_only
    }

@Composable
private fun ColumnScope.OrderRows(settings: LauncherSettings, onChange: (DrawerSettingChange) -> Unit) {
    CardDivider()
    LabeledDropdownRow(
        title = stringResource(R.string.app_drawer_folders_in_drawer),
        options = DrawerFolderDisplayMode.entries,
        selected = settings.drawerFolderDisplayMode,
        label = { stringResource(it.displayNameRes) },
        onSelect = { onChange(DrawerSettingChange.FolderDisplay(it)) },
        testTag = "drawer_folder_display_mode_row",
    )
    CardDivider()
    LabeledDropdownRow(
        title = stringResource(R.string.app_drawer_recently_installed_position),
        options = RecentlyInstalledPosition.entries,
        selected = settings.recentlyInstalledPosition,
        label = { stringResource(it.displayNameRes) },
        onSelect = { onChange(DrawerSettingChange.RecentlyInstalled(it)) },
        testTag = "recently_installed_position_row",
    )
}
