package com.facetlauncher.app.ui.hidden

import android.content.res.Configuration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppSortOption
import com.facetlauncher.app.data.model.DrawerListItemSize
import com.facetlauncher.app.ui.components.AppIcon
import com.facetlauncher.app.ui.components.AppIconSize
import com.facetlauncher.app.ui.components.AppPickerScreen
import com.facetlauncher.app.ui.components.BackButton
import com.facetlauncher.app.ui.components.PrimaryButton
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.components.ThemedDropdownMenu
import com.facetlauncher.app.ui.components.ThemedDropdownMenuItem
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.SurfaceContainer

/** A facet's hidden apps, stateless: the list, or the Add apps picker while [HiddenAppsUiState.picking]. */
@Composable
fun HiddenAppsScreen(state: HiddenAppsUiState, callbacks: HiddenAppsCallbacks, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().background(SurfaceContainer).testTag("hidden_apps_screen")) {
        if (state.picking) HiddenAppsPicker(state, callbacks) else HiddenAppsList(state, callbacks)
    }
}

@Composable
private fun HiddenAppsList(state: HiddenAppsUiState, callbacks: HiddenAppsCallbacks) {
    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onClick = callbacks.onClose)
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Text(text = stringResource(R.string.app_hiding_title), style = MaterialTheme.typography.titleLarge, color = Ink)
                if (state.facetName.isNotEmpty()) {
                    Text(text = state.facetName, style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
            TextActionButton(
                text = stringResource(R.string.app_hiding_add),
                onClick = callbacks.onAddApps,
                leadingIcon = Icons.Default.Add,
                modifier = Modifier.testTag("hidden_apps_add"),
            )
        }
        if (state.apps.isEmpty()) {
            if (!state.isLoading) HiddenAppsEmpty(callbacks.onAddApps)
        } else {
            Text(
                text = stringResource(R.string.app_hiding_list_note, state.facetName),
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp).testTag("hidden_apps_note"),
            )
            LazyColumn(modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
                items(state.apps, key = { it.listKey }) { app -> HiddenAppRow(app, callbacks) }
            }
        }
    }
}

@Composable
private fun HiddenAppsEmpty(onAddApps: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp).testTag("hidden_apps_empty"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = stringResource(R.string.app_hiding_empty), style = MaterialTheme.typography.titleMedium, color = Ink)
        Text(
            text = stringResource(R.string.app_hiding_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        PrimaryButton(text = stringResource(R.string.app_hiding_add), onClick = onAddApps)
    }
}

/** Tap opens the app; long-press, or the row's menu button, offers Unhide and App info. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HiddenAppRow(app: AppInfo, callbacks: HiddenAppsCallbacks) {
    var menuExpanded by remember { mutableStateOf(false) }
    val itemSize = DrawerListItemSize.REGULAR
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { callbacks.onAppClick(app) }, onLongClick = { menuExpanded = true })
            .padding(start = 24.dp, end = 12.dp, top = itemSize.verticalPaddingDp.dp, bottom = itemSize.verticalPaddingDp.dp)
            .testTag("hidden_apps_row_${app.packageName}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppIcon(app = app, size = AppIconSize.forRow(itemSize), contentDescription = null)
        Text(text = app.label, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
        Box {
            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.testTag("hidden_apps_row_menu_${app.packageName}")) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.app_hiding_row_menu, app.label), tint = Muted)
            }
            ThemedDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                ThemedDropdownMenuItem(
                    label = stringResource(R.string.app_hiding_unhide),
                    onClick = { menuExpanded = false; callbacks.onUnhide(app) },
                    modifier = Modifier.testTag("hidden_apps_unhide"),
                )
                ThemedDropdownMenuItem(
                    label = stringResource(R.string.app_hiding_app_info),
                    onClick = { menuExpanded = false; callbacks.onAppInfo(app) },
                    modifier = Modifier.testTag("hidden_apps_app_info"),
                )
            }
        }
    }
}

/** Ticking an app hides it at once, unticking unhides it. */
@Composable
private fun HiddenAppsPicker(state: HiddenAppsUiState, callbacks: HiddenAppsCallbacks) {
    AppPickerScreen(
        title = stringResource(R.string.app_hiding_picker_title),
        query = state.query,
        selectedResults = state.pickerHidden,
        otherResults = state.pickerOthers,
        selectedComponents = state.pickerSelected,
        canAddMore = true,
        canRemove = true,
        sortOption = state.sortOption,
        sortDirection = state.sortDirection,
        selectedSectionLabel = stringResource(R.string.app_hiding_picker_chosen),
        screenTestTag = "hidden_apps_picker",
        tagPrefix = "hidden_apps_picker",
        onQueryChange = callbacks.onQueryChange,
        onSortOptionChange = callbacks.onSortOptionChange,
        onSortDirectionToggle = callbacks.onSortDirectionToggle,
        onToggleApp = callbacks.onToggle,
        onDone = callbacks.onDonePicking,
    )
}

@Preview(showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HiddenAppsEmptyPreview() {
    FacetLauncherTheme {
        HiddenAppsScreen(state = HiddenAppsUiState(isLoading = false, facetName = "Work"), callbacks = HiddenAppsCallbacks())
    }
}
