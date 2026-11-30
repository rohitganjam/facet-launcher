package com.facetlauncher.app.ui.hidden

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.data.model.AppInfo

/** [HiddenAppsScreen] wired to its view model, as a navigation destination and inside the drawer's overlay. */
@Composable
fun HiddenAppsRoute(
    onClose: () -> Unit,
    onAppClick: (AppInfo) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HiddenAppsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = state.picking) { viewModel.onBack() }
    val callbacks = remember(viewModel, onClose, onAppClick) {
        HiddenAppsCallbacks(
            onClose = onClose,
            onAppClick = onAppClick,
            onAppInfo = viewModel::onAppInfo,
            onUnhide = viewModel::unhide,
            onAddApps = viewModel::onAddApps,
            onQueryChange = viewModel::onQueryChange,
            onSortOptionChange = viewModel::onSortOptionChange,
            onSortDirectionToggle = viewModel::onSortDirectionToggle,
            onToggle = viewModel::onToggle,
            onDonePicking = viewModel::onDonePicking,
        )
    }
    HiddenAppsScreen(state = state, callbacks = callbacks, modifier = modifier)
}
