package com.facetlauncher.app.ui.drawer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.components.ThemedModalBottomSheet
import com.facetlauncher.app.ui.settings.AppDrawerSettingsCard
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Scrim
import com.facetlauncher.app.ui.theme.Surface
import com.facetlauncher.app.ui.theme.SurfaceContainer
import androidx.compose.material3.Surface as MaterialSurface

/** How much of the usual scrim the sheet keeps, so a change shows on the drawer behind it. */
private const val SCRIM_STRENGTH = 0.3f

/**
 * The drawer's ⋮: its own actions and settings, with the launcher's settings floating above. Every action closes the sheet
 * first, so coming back from where it led lands on the drawer.
 */
@Composable
internal fun DrawerOptionsSheet(config: DrawerSearchBarConfig, onDismiss: () -> Unit) {
    fun then(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    ThemedModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceContainer,
        scrimColor = Scrim.copy(alpha = Scrim.alpha * SCRIM_STRENGTH),
        above = { AllSettingsPill(then(config.onNavigateToSettings)) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
                .testTag("drawer_options_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.drawer_options_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                config.onEditGroups?.let { ActionTile(Icons.Outlined.Edit, R.string.drawer_search_edit_groups, "drawer_search_overflow_edit_groups", then(it)) }
                config.onOpenHiddenApps?.let { ActionTile(Icons.Outlined.VisibilityOff, R.string.app_hiding_title, "drawer_search_overflow_hidden_apps", then(it)) }
                config.onOpenAppVault?.let { ActionTile(Icons.Outlined.Lock, R.string.drawer_search_app_vault, "drawer_search_overflow_app_vault", then(it)) }
            }
            // Edit groups has its tile above, so the card leaves its own row out.
            config.settings?.let {
                AppDrawerSettingsCard(
                    settings = it,
                    onChange = config.onSettingChange,
                    onOpenEditGroups = null,
                    onOpenSearchSettings = config.onOpenSearchSettings?.let(::then),
                )
            }
        }
    }
}

@Composable
private fun RowScope.ActionTile(icon: ImageVector, label: Int, testTag: String, onClick: () -> Unit) {
    MaterialSurface(onClick = onClick, modifier = Modifier.weight(1f).testTag(testTag), shape = MaterialTheme.shapes.medium, color = Surface) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(imageVector = icon, contentDescription = null, tint = Accent)
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun AllSettingsPill(onClick: () -> Unit) {
    MaterialSurface(onClick = onClick, modifier = Modifier.testTag("drawer_search_overflow_settings"), shape = CircleShape, color = Surface) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = Icons.Default.KeyboardArrowUp, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
            Text(
                text = stringResource(R.string.drawer_all_settings),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
