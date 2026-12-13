package com.facetlauncher.app.ui.settings

import android.content.res.Configuration
import androidx.compose.foundation.background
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
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.data.model.HomeWallpaper
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.ui.components.SettingsScreenHeader
import com.facetlauncher.app.ui.components.StickyHeaderLayout
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.SurfaceContainer
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Settings → Appearance → App Drawer (global only). */
@Composable
fun AppDrawerSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenEditGroups: () -> Unit = {},
    onOpenSearchSettings: () -> Unit = {},
    viewModel: AppDrawerSettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val homeWallpaper by viewModel.homeWallpaper.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()

    AppDrawerSettingsContent(
        settings = settings,
        homeWallpaper = homeWallpaper,
        installedApps = installedApps,
        onBack = onBack,
        onOpenEditGroups = onOpenEditGroups,
        onOpenSearchSettings = onOpenSearchSettings,
        onChange = viewModel::change,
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
    onOpenSearchSettings: () -> Unit,
    onChange: (DrawerSettingChange) -> Unit,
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
                    AppDrawerSettingsCard(settings = settings, onChange = onChange, onOpenEditGroups = onOpenEditGroups, onOpenSearchSettings = onOpenSearchSettings)
                }
            }
        },
    )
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
            onOpenSearchSettings = {},
            onChange = {},
        )
    }
}
