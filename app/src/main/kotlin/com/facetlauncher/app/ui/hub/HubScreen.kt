package com.facetlauncher.app.ui.hub

import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.ui.nativewidget.rememberNoteRemovalGuard
import com.facetlauncher.app.ui.components.FrostSurface
import com.facetlauncher.app.ui.components.LocalBackdropTint
import androidx.compose.runtime.CompositionLocalProvider
import com.facetlauncher.app.ui.nativewidget.NativeWidgetEnvironment
import android.appwidget.AppWidgetHostView
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.ui.components.StickyHeaderLayout
import com.facetlauncher.app.ui.home.HomeLayoutMode
import com.facetlauncher.app.ui.home.rememberHomeLayoutMode
import com.facetlauncher.app.ui.theme.SurfaceContainer
import com.facetlauncher.app.ui.theme.launcherSystemBarInsets

/**
 * The Launcher Hub (F5) — reached by swiping right from Home. A translucent overlay on Home:
 * [SurfaceContainer] (every settings screen's own page background, and the Switch Facets
 * carousel's) at its own fixed [opacity].
 */
@Composable
fun HubScreen(
    onAddClick: () -> Unit,
    onManageClick: () -> Unit,
    modifier: Modifier = Modifier,
    opacity: Float = 0.75f,
    viewModel: HubViewModel = hiltViewModel(),
    nativeWidgets: NativeWidgetEnvironment = NativeWidgetEnvironment(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // The panel dims the wallpaper behind it, so a widget's glass adds the same tint to what it blurs.
    CompositionLocalProvider(LocalBackdropTint provides SurfaceContainer.copy(alpha = opacity)) {
        HubContent(
            uiState = uiState,
            isLandscape = rememberHomeLayoutMode() == HomeLayoutMode.LANDSCAPE,
            onLandscapeRowsChange = viewModel::onLandscapeRowsChange,
            onLandscapeWidgetDrop = viewModel::onLandscapeWidgetDrop,
            onLandscapeWidgetResize = viewModel::onLandscapeWidgetResize,
            createHostView = viewModel::createHostView,
            onWidgetSizeChange = viewModel::updateWidgetSize,
            onAddClick = onAddClick,
            onManageClick = onManageClick,
            onRemoveOrphan = viewModel::onRemoveOrphan,
            onKeepOrphanSpace = { viewModel.onKeepOrphanSpace() },
            onWidgetDrop = viewModel::onWidgetDrop,
            onWidgetDroppedOnTrash = viewModel::onWidgetDroppedOnTrash,
            onWidgetResize = viewModel::onWidgetResize,
            opacity = opacity,
            modifier = modifier,
            nativeWidgets = nativeWidgets,
        )
    }
}

@Composable
private fun HubContent(
    uiState: HubUiState,
    isLandscape: Boolean,
    onLandscapeRowsChange: (Int) -> Unit,
    onLandscapeWidgetDrop: (appWidgetId: Int, dropRow: Int, dropCol: Int) -> Unit,
    onLandscapeWidgetResize: (appWidgetId: Int, colSpan: Int, rowSpan: Int) -> Unit,
    createHostView: (Context, Int) -> AppWidgetHostView?,
    onWidgetSizeChange: (appWidgetId: Int, widthDp: Int, heightDp: Int) -> Unit,
    onAddClick: () -> Unit,
    onManageClick: () -> Unit,
    onRemoveOrphan: (Int) -> Unit,
    onKeepOrphanSpace: (Int) -> Unit,
    onWidgetDrop: (appWidgetId: Int, row: Int, col: Int, colSpan: Int, rowSpan: Int) -> Unit,
    onWidgetDroppedOnTrash: (Int) -> Unit,
    onWidgetResize: (appWidgetId: Int, row: Int, col: Int, colSpan: Int, rowSpan: Int) -> Unit,
    opacity: Float,
    modifier: Modifier = Modifier,
    nativeWidgets: NativeWidgetEnvironment = NativeWidgetEnvironment(),
) {
    FrostSurface(SurfaceContainer.copy(alpha = opacity), modifier = modifier) {
        StickyHeaderLayout(
            // Edge-to-edge is enforced unconditionally at this app's targetSdk (36) — without this,
            // the header draws under the status bar and the grid's bottom row under the gesture/nav
            // bar, matching HomeScreen's/AppDrawerScreen's own systemBars inset handling.
            modifier = Modifier.fillMaxSize().windowInsetsPadding(launcherSystemBarInsets()),
            header = {
                HubHeader(
                    widgetCount = uiState.widgetCount,
                    isAtCapacity = uiState.isAtCapacity,
                    onAddClick = onAddClick,
                )
            },
            content = { headerHeight ->
                HubBody(
                    uiState = uiState,
                    isLandscape = isLandscape,
                    headerHeight = headerHeight,
                    onLandscapeRowsChange = onLandscapeRowsChange,
                    onLandscapeWidgetDrop = onLandscapeWidgetDrop,
                    onLandscapeWidgetResize = onLandscapeWidgetResize,
                    createHostView = createHostView,
                    onWidgetSizeChange = onWidgetSizeChange,
                    onAddClick = onAddClick,
                    onManageClick = onManageClick,
                    onRemoveOrphan = onRemoveOrphan,
                    onKeepOrphanSpace = onKeepOrphanSpace,
                    onWidgetDrop = onWidgetDrop,
                    onWidgetDroppedOnTrash = onWidgetDroppedOnTrash,
                    onWidgetResize = onWidgetResize,
                    nativeWidgets = nativeWidgets,
                )
            },
        )
    }
}

/** What fills the hub below its header: the empty state, or the capacity strip over the portrait or landscape grid. */
@Composable
private fun HubBody(
    uiState: HubUiState,
    isLandscape: Boolean,
    headerHeight: Dp,
    onLandscapeRowsChange: (Int) -> Unit,
    onLandscapeWidgetDrop: (appWidgetId: Int, dropRow: Int, dropCol: Int) -> Unit,
    onLandscapeWidgetResize: (appWidgetId: Int, colSpan: Int, rowSpan: Int) -> Unit,
    createHostView: (Context, Int) -> AppWidgetHostView?,
    onWidgetSizeChange: (appWidgetId: Int, widthDp: Int, heightDp: Int) -> Unit,
    onAddClick: () -> Unit,
    onManageClick: () -> Unit,
    onRemoveOrphan: (Int) -> Unit,
    onKeepOrphanSpace: (Int) -> Unit,
    onWidgetDrop: (appWidgetId: Int, row: Int, col: Int, colSpan: Int, rowSpan: Int) -> Unit,
    onWidgetDroppedOnTrash: (Int) -> Unit,
    onWidgetResize: (appWidgetId: Int, row: Int, col: Int, colSpan: Int, rowSpan: Int) -> Unit,
    nativeWidgets: NativeWidgetEnvironment,
) {
    // The long-press menu's Remove and the drop on the trash both come through here.
    val noteGuard = rememberNoteRemovalGuard()
    val remove = { appWidgetId: Int ->
        noteGuard.remove(nativeWidgets.state.overrides[NativeWidgetRef.Hub(appWidgetId)]?.note != null) { onWidgetDroppedOnTrash(appWidgetId) }
    }
    Box(modifier = Modifier.fillMaxSize().padding(top = headerHeight)) {
        if (uiState.isEmpty) {
            HubEmptyState(onAddClick = onAddClick)
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                if (uiState.isAtCapacity) {
                    HubAtCapacityStrip(
                        onManageClick = onManageClick,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
                if (isLandscape) {
                    HubLandscapeGrid(
                        widgets = uiState.landscapeWidgets,
                        createHostView = createHostView,
                        onWidgetSizeChange = onWidgetSizeChange,
                        onRowsChange = onLandscapeRowsChange,
                        onRemoveOrphan = onRemoveOrphan,
                        onKeepOrphanSpace = onKeepOrphanSpace,
                        onWidgetDrop = onLandscapeWidgetDrop,
                        onWidgetDroppedOnTrash = remove,
                        onWidgetResize = onLandscapeWidgetResize,
                        modifier = Modifier.weight(1f),
                        nativeWidgets = nativeWidgets,
                    )
                } else {
                    HubGrid(
                        widgets = uiState.widgets,
                        columns = uiState.columns,
                        createHostView = createHostView,
                        onWidgetSizeChange = onWidgetSizeChange,
                        onRemoveOrphan = onRemoveOrphan,
                        onKeepOrphanSpace = onKeepOrphanSpace,
                        onWidgetDrop = onWidgetDrop,
                        onWidgetDroppedOnTrash = remove,
                        onWidgetResize = onWidgetResize,
                        modifier = Modifier.weight(1f),
                        nativeWidgets = nativeWidgets,
                    )
                }
            }
        }
    }
}
