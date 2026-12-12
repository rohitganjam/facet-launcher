package com.facetlauncher.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.components.AppPickerScreen
import com.facetlauncher.app.ui.components.label

/** A drawer group's "Apps in this group" picker, reached from Edit groups: a thin wrapper around the shared [AppPickerScreen], like [FolderAppPickerScreen]. */
@Composable
fun GroupAppPickerScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GroupAppPickerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AppPickerScreen(
        title = uiState.group?.label().orEmpty(),
        query = uiState.query,
        selectedResults = uiState.selectedResults,
        otherResults = uiState.otherResults,
        selectedComponents = uiState.groupAppComponents,
        canAddMore = true,
        canRemove = uiState.canRemove,
        sortOption = uiState.sortOption,
        sortDirection = uiState.sortDirection,
        selectedSectionLabel = stringResource(R.string.group_app_picker_in_group),
        screenTestTag = "group_app_picker_screen",
        tagPrefix = "group_app_picker",
        onQueryChange = viewModel::onQueryChange,
        onSortOptionChange = viewModel::onSortOptionChange,
        onSortDirectionToggle = viewModel::onSortDirectionToggle,
        onToggleApp = viewModel::toggleApp,
        onDone = onDone,
        modifier = modifier,
        showFoldersTab = false,
    )
}
