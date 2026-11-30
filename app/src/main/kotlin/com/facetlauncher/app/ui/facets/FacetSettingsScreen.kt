package com.facetlauncher.app.ui.facets

import kotlinx.collections.immutable.toImmutableList
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.FacetLayoutPreset
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.Dashboard
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dock
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.facetlauncher.app.data.model.FacetNotifications
import com.facetlauncher.app.data.model.NotificationBadgeStyle
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.ScreenRotation
import com.facetlauncher.app.data.model.Facet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.ui.components.CardDivider
import com.facetlauncher.app.ui.components.RenameDialog
import com.facetlauncher.app.ui.components.SettingsCard
import com.facetlauncher.app.ui.components.SettingsIconBadge
import com.facetlauncher.app.ui.components.SettingsIconBadgeInset
import com.facetlauncher.app.ui.components.SettingsSectionHeader
import com.facetlauncher.app.ui.components.StickyHeaderLayout
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.SettingsSectionHue
import com.facetlauncher.app.ui.theme.SurfaceContainer

/**
 * Per-facet settings (`3d`), reached from the long-press sheet's "Edit facet" or the carousel's
 * gear. Purely a directory of navigation rows now (see chat history) — mirrors the main
 * `SettingsScreen`'s own layout: no `InheritOverrideCard`s here any more, each destination screen
 * (Apps list / Dock / Appearance / Calendars) now owns its own Inherit/Override switch, sitting
 * on the same screen as the controls it gates rather than one screen removed from them.
 */
@Composable
fun FacetSettingsScreen(
    onBack: () -> Unit,
    onNavigateToAppsList: (facetId: Long) -> Unit,
    onNavigateToDockSettings: (facetId: Long) -> Unit,
    onNavigateToWidgets: (facetId: Long) -> Unit,
    onNavigateToNotifications: (facetId: Long) -> Unit,
    onFacetApply: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToHiddenApps: (facetId: Long) -> Unit = {},
    onNavigateToOrientation: (facetId: Long) -> Unit = {},
    viewModel: FacetSettingsViewModel = hiltViewModel(),
    layoutViewModel: FacetLayoutPreviewViewModel? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var choosingLayout by rememberSaveable { mutableStateOf(false) }
    // Access can change while we're away, in system Settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshNotificationAccess() }

    FacetSettingsContent(
        uiState = uiState,
        onBack = onBack,
        onAppsListClick = { onNavigateToAppsList(viewModel.facetId) },
        onDockClick = { onNavigateToDockSettings(viewModel.facetId) },
        onWidgetsClick = { onNavigateToWidgets(viewModel.facetId) },
        onNotificationsClick = { onNavigateToNotifications(viewModel.facetId) },
        onHiddenAppsClick = { onNavigateToHiddenApps(viewModel.facetId) },
        onOrientationClick = { onNavigateToOrientation(viewModel.facetId) },
        onRename = viewModel::renameFacet,
        onLayoutClick = { choosingLayout = true },
        onApplyFacet = { viewModel.applyFacet(); onFacetApply() },
        modifier = modifier,
    )

    if (choosingLayout) {
        FacetLayoutSheet(
            subtitle = stringResource(R.string.change_layout_sheet_subtitle),
            onPick = { layout -> choosingLayout = false; viewModel.applyLayout(layout) },
            onDismiss = { choosingLayout = false },
            current = uiState.layout,
            customize = { it.forFacet(uiState) },
            viewModel = layoutViewModel,
        )
    }
}

/** The previews with this facet's own look, Favorites and dock; sample apps stand in for whatever it has none of. */
private fun FacetLayoutSamples.forFacet(state: FacetSettingsUiState): FacetLayoutSamples {
    fun apps(items: List<PlacedItem>) = items.filterIsInstance<PlacedItem.SingleApp>().map { it.app }.toImmutableList()
    val favorites = apps(state.favorites)
    return copy(facet = state.facet, apps = favorites.takeIf { it.isNotEmpty() } ?: this.apps, dockApps = apps(state.dockApps))
}

@Composable
private fun FacetSettingsContent(
    uiState: FacetSettingsUiState,
    onBack: () -> Unit,
    onAppsListClick: () -> Unit,
    onDockClick: () -> Unit,
    onWidgetsClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onHiddenAppsClick: () -> Unit,
    onOrientationClick: () -> Unit,
    onRename: (String) -> Unit,
    onLayoutClick: () -> Unit,
    onApplyFacet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    val facet = uiState.facet

    StickyHeaderLayout(
        modifier = modifier,
        header = {
            FacetSettingsHeader(
                title = facet?.name ?: stringResource(R.string.facet_settings_default_name),
                isActive = uiState.isActive,
                onBack = onBack,
                onApplyFacet = onApplyFacet,
            )
        },
        content = { headerHeight ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SurfaceContainer)
                    .testTag("facet_settings_screen")
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 24.dp),
                contentPadding = PaddingValues(top = headerHeight, bottom = 24.dp),
            ) {
                item {
                    SettingsCard(fullBleedRows = true) {
                        FacetSettingsRow(
                            title = stringResource(R.string.facet_settings_rename_facet),
                            subtitle = facet?.name,
                            onClick = { showRenameDialog = true },
                            testTag = "facet_settings_rename_row",
                            leadingIcon = { SettingsIconBadge(Icons.Outlined.Edit, SettingsSectionHue.FACETS) },
                        )
                    }
                }

                item { SettingsSectionHeader(stringResource(R.string.facet_settings_section_home)) }
                item { HomeCard(uiState.layout, uiState.facet, onLayoutClick, onOrientationClick, onWidgetsClick) }

                item { SettingsSectionHeader(stringResource(R.string.settings_section_home_apps)) }
                item { HomeAppsCard(uiState, onAppsListClick, onDockClick, onHiddenAppsClick) }

                item { SettingsSectionHeader(stringResource(R.string.settings_notifications_title)) }
                item { NotificationsCard(uiState, onNotificationsClick) }
            }
        },
    )

    if (showRenameDialog && facet != null) {
        RenameDialog(
            title = stringResource(R.string.facet_settings_rename_facet),
            explanation = stringResource(R.string.facet_settings_rename_explanation),
            initialValue = facet.name,
            onSave = { newName -> onRename(newName); showRenameDialog = false },
            onDismiss = { showRenameDialog = false },
        )
    }
}

/** How this facet's Home is arranged, and what is at the top of it: its widgets. */
@Composable
private fun HomeCard(
    layout: FacetLayoutPreset?,
    facet: Facet?,
    onLayoutClick: () -> Unit,
    onOrientationClick: () -> Unit,
    onWidgetsClick: () -> Unit,
) {
    SettingsCard(fullBleedRows = true) {
        FacetSettingsRow(
            title = stringResource(R.string.facet_settings_layout_title),
            subtitle = stringResource(layout?.displayNameRes ?: R.string.facet_settings_layout_custom),
            onClick = onLayoutClick,
            testTag = "facet_layout_row",
            leadingIcon = { SettingsIconBadge(Icons.Outlined.Dashboard, SettingsSectionHue.APPEARANCE) },
        )
        CardDivider(startInset = SettingsIconBadgeInset)
        FacetSettingsRow(
            title = stringResource(R.string.facet_settings_orientation_title),
            subtitle = stringResource(
                if (facet?.allowLandscape != false) R.string.facet_settings_orientation_both else R.string.facet_settings_orientation_portrait,
            ),
            onClick = onOrientationClick,
            testTag = "facet_orientation_row",
            leadingIcon = { SettingsIconBadge(Icons.Outlined.ScreenRotation, SettingsSectionHue.APPEARANCE) },
        )
        CardDivider(startInset = SettingsIconBadgeInset)
        FacetSettingsRow(
            title = stringResource(R.string.facet_settings_widgets_title),
            subtitle = hiddenAware(facet?.showWidgetStack ?: true,stringResource(R.string.facet_settings_widgets_subtitle)),
            onClick = onWidgetsClick,
            testTag = "facet_widgets_row",
            leadingIcon = { SettingsIconBadge(Icons.Outlined.Widgets, SettingsSectionHue.APPEARANCE) },
        )
    }
}

@Composable
private fun HomeAppsCard(uiState: FacetSettingsUiState, onAppsListClick: () -> Unit, onDockClick: () -> Unit, onHiddenAppsClick: () -> Unit) {
    SettingsCard(fullBleedRows = true) {
        FacetSettingsRow(
            title = stringResource(R.string.facet_settings_apps_list_settings_title),
            subtitle = hiddenAware(uiState.facet?.showAppList ?: true, appsSubtitle(uiState)),
            onClick = onAppsListClick,
            testTag = "facet_apps_list_row",
            leadingIcon = { SettingsIconBadge(Icons.Outlined.FormatListBulleted, SettingsSectionHue.HOME_APPS) },
        )
        CardDivider(startInset = SettingsIconBadgeInset)
        FacetSettingsRow(
            title = stringResource(R.string.facet_settings_dock_settings_title),
            subtitle = hiddenAware(
                uiState.facet?.showDock ?: true,
                stringResource(
                    R.string.dot_join_2,
                    uiState.dockDisplayMode.displayLabel(),
                    pluralStringResource(R.plurals.format_count_apps, uiState.dockApps.size, uiState.dockApps.size),
                ),
            ),
            onClick = onDockClick,
            testTag = "facet_dock_settings_row",
            leadingIcon = { SettingsIconBadge(Icons.Outlined.Dock, SettingsSectionHue.HOME_APPS) },
        )
        CardDivider(startInset = SettingsIconBadgeInset)
        FacetSettingsRow(
            title = stringResource(R.string.app_hiding_title),
            subtitle = if (uiState.hiddenAppCount == 0) {
                stringResource(R.string.facet_settings_hidden_apps_none)
            } else {
                pluralStringResource(R.plurals.format_count_apps, uiState.hiddenAppCount, uiState.hiddenAppCount)
            },
            onClick = onHiddenAppsClick,
            testTag = "facet_hidden_apps_row",
            leadingIcon = { SettingsIconBadge(Icons.Outlined.VisibilityOff, SettingsSectionHue.HOME_APPS) },
        )
    }
}

@Composable
private fun NotificationsCard(uiState: FacetSettingsUiState, onClick: () -> Unit) {
    SettingsCard(fullBleedRows = true) {
        FacetSettingsRow(
            title = stringResource(R.string.settings_notifications_media_row_title),
            subtitle = notificationsSummary(uiState.notifications, uiState.notificationAccessGranted),
            onClick = onClick,
            testTag = "facet_notifications_row",
            leadingIcon = { SettingsIconBadge(Icons.Outlined.Notifications, SettingsSectionHue.APPEARANCE) },
        )
    }
}

/** "Dot badges · Media player on", and so on; without notification access neither works, so it says that instead. */
@Composable
private fun notificationsSummary(notifications: FacetNotifications, accessGranted: Boolean): String {
    if (!accessGranted) return stringResource(R.string.settings_notifications_needs_access)
    val badges = when {
        !notifications.badgesEnabled -> R.string.settings_notifications_summary_badges_off
        notifications.badgeStyle == NotificationBadgeStyle.COUNT -> R.string.settings_notifications_summary_badges_count
        else -> R.string.settings_notifications_summary_badges_dot
    }
    val media = if (notifications.showMediaPlayer) R.string.settings_notifications_summary_media_on else R.string.settings_notifications_summary_media_off
    return stringResource(R.string.dot_join_2, stringResource(badges), stringResource(media))
}

/** A row's subtitle, saying first when Home does not show that part. */
@Composable
private fun hiddenAware(shown: Boolean, subtitle: String): String =
    if (shown) subtitle else stringResource(R.string.dot_join_2, stringResource(R.string.facet_settings_hidden), subtitle)

@Composable
private fun appsSubtitle(uiState: FacetSettingsUiState): String {
    val mode = uiState.listContentMode
    return if (mode == ListContentMode.FAVORITES) {
        stringResource(R.string.dot_join_2, mode.displayLabel(), uiState.favoritesLabel)
    } else {
        stringResource(R.string.dot_join_2, mode.displayLabel(), pluralStringResource(R.plurals.format_count_apps, uiState.appsToShowCount, uiState.appsToShowCount))
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FacetSettingsScreenPreview() {
    FacetLauncherTheme {
        FacetSettingsContent(
            uiState = FacetSettingsUiState(),
            onBack = {},
            onAppsListClick = {},
            onDockClick = {},
            onWidgetsClick = {},
            onNotificationsClick = {},
            onHiddenAppsClick = {},
            onOrientationClick = {},
            onRename = {},
            onLayoutClick = {},
            onApplyFacet = {},
        )
    }
}
