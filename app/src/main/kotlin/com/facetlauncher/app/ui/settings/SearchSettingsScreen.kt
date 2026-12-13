package com.facetlauncher.app.ui.settings

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.ui.components.CardDivider
import com.facetlauncher.app.ui.components.SettingsCard
import com.facetlauncher.app.ui.components.SettingsScreenHeader
import com.facetlauncher.app.ui.components.SettingsToggleRow
import com.facetlauncher.app.ui.components.StickyHeaderLayout
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.SurfaceContainer

/** Settings → App Drawer → Search, also reached from the drawer's ⋮ sheet and from the search field. */
@Composable
fun SearchSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchSettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SearchSettingsContent(
        settings = settings,
        onBack = onBack,
        onChange = viewModel::change,
        onHomeOpensSearchChange = viewModel::setHomeOpensSearch,
        modifier = modifier,
    )
}

@Composable
internal fun SearchSettingsContent(
    settings: LauncherSettings,
    onBack: () -> Unit,
    onChange: (DrawerSettingChange) -> Unit,
    onHomeOpensSearchChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    StickyHeaderLayout(
        modifier = modifier,
        header = { SettingsScreenHeader(title = stringResource(R.string.search_screen_title), onBack = onBack) },
        content = { headerHeight ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SurfaceContainer)
                    .testTag("search_settings_screen")
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 24.dp),
                contentPadding = PaddingValues(top = headerHeight, bottom = 24.dp),
            ) {
                item { SearchSettingsCard(settings, onChange, onHomeOpensSearchChange) }
            }
        },
    )
}

/** Turning contact search on asks for `READ_CONTACTS` first; the answer is what gets saved. */
@Composable
private fun SearchSettingsCard(settings: LauncherSettings, onChange: (DrawerSettingChange) -> Unit, onHomeOpensSearchChange: (Boolean) -> Unit) {
    val requestContactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onChange(DrawerSettingChange.SearchContacts(granted))
    }
    SettingsCard {
        SettingsToggleRow(
            title = stringResource(R.string.app_drawer_search_contacts_title),
            subtitle = stringResource(R.string.app_drawer_search_contacts_subtitle),
            checked = settings.searchContactsEnabled,
            onCheckedChange = { enabled ->
                if (enabled) requestContactsPermission.launch(Manifest.permission.READ_CONTACTS) else onChange(DrawerSettingChange.SearchContacts(false))
            },
            testTag = "search_contacts_toggle",
        )
        CardDivider()
        SettingsToggleRow(
            title = stringResource(R.string.app_drawer_search_settings_title),
            subtitle = stringResource(R.string.app_drawer_search_settings_subtitle),
            checked = settings.searchSettingsEnabled,
            onCheckedChange = { onChange(DrawerSettingChange.SearchSettings(it)) },
            testTag = "search_settings_toggle",
        )
        CardDivider()
        SettingsToggleRow(
            title = stringResource(R.string.search_hidden_apps_title),
            subtitle = stringResource(R.string.search_hidden_apps_subtitle),
            checked = settings.searchHiddenAppsEnabled,
            onCheckedChange = { onChange(DrawerSettingChange.SearchHiddenApps(it)) },
            testTag = "search_hidden_apps_toggle",
        )
        CardDivider()
        SettingsToggleRow(
            title = stringResource(R.string.gesture_home_opens_search_title),
            subtitle = stringResource(R.string.gesture_home_opens_search_subtitle),
            checked = settings.homeOpensSearch,
            onCheckedChange = onHomeOpensSearchChange,
            testTag = "search_home_opens_search_toggle",
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 500)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 500, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchSettingsScreenPreview() {
    FacetLauncherTheme {
        SearchSettingsContent(settings = LauncherSettings(), onBack = {}, onChange = {}, onHomeOpensSearchChange = {})
    }
}
