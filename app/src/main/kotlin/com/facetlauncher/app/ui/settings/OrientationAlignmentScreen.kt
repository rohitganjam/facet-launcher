package com.facetlauncher.app.ui.settings

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.components.BackButton
import com.facetlauncher.app.ui.components.SettingsCard
import com.facetlauncher.app.ui.components.StickyHeaderLayout
import com.facetlauncher.app.ui.facets.FacetSettingsRow
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.SurfaceContainer

/** A facet's orientation and its apps list's alignment in each. The list's layout stays on the Apps List screen. */
@Composable
fun OrientationAlignmentScreen(
    onBack: () -> Unit,
    onOpenAppsList: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeAppsListSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    OrientationAlignmentContent(
        uiState = uiState,
        onBack = onBack,
        onOpenAppsList = onOpenAppsList,
        actions = AppListLookActions.None.copy(
            onRowPositionChange = viewModel::setAppRowPosition,
            onColumnAlignmentChange = viewModel::setAppListColumnAlignment,
            onVerticalAlignmentChange = viewModel::setAppListVerticalAlignment,
            onLandscapeRowPositionChange = viewModel::setLandscapeAppRowPosition,
            onLandscapeColumnAlignmentChange = viewModel::setLandscapeAppListColumnAlignment,
            onLandscapeVerticalAlignmentChange = viewModel::setLandscapeAppListVerticalAlignment,
            onAllowLandscapeChange = viewModel::setAllowLandscape,
        ),
        modifier = modifier,
    )
}

@Composable
private fun OrientationAlignmentContent(
    uiState: HomeAppsListUiState,
    onBack: () -> Unit,
    onOpenAppsList: () -> Unit,
    actions: AppListLookActions,
    modifier: Modifier = Modifier,
) {
    StickyHeaderLayout(
        modifier = modifier,
        header = { OrientationAlignmentHeader(onBack = onBack) },
        content = { headerHeight ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SurfaceContainer)
                    .testTag("orientation_alignment_screen")
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 24.dp),
                contentPadding = PaddingValues(top = headerHeight, bottom = 24.dp),
            ) {
                item { AppsListPreview(uiState, Modifier.padding(bottom = 20.dp).testTag("orientation_alignment_preview_card")) }
                // Says why these rows are the ones showing, and where to change that.
                item {
                    SettingsCard(modifier = Modifier.padding(bottom = 16.dp), fullBleedRows = true) {
                        FacetSettingsRow(
                            title = stringResource(R.string.facet_settings_apps_list_settings_title),
                            subtitle = stringResource(R.string.orientation_layout_link_subtitle, stringResource(uiState.appListLayout.displayNameRes)),
                            onClick = onOpenAppsList,
                            testTag = "orientation_apps_list_link",
                        )
                    }
                }
                appListAlignmentItems(uiState, actions)
            }
        },
    )
}

@Composable
private fun OrientationAlignmentHeader(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceContainer)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BackButton(onClick = onBack)
        Text(
            text = stringResource(R.string.facet_settings_orientation_title),
            style = MaterialTheme.typography.headlineSmall,
            color = Ink,
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OrientationAlignmentScreenPreview() {
    FacetLauncherTheme {
        OrientationAlignmentContent(HomeAppsListUiState(), onBack = {}, onOpenAppsList = {}, actions = AppListLookActions.None)
    }
}
