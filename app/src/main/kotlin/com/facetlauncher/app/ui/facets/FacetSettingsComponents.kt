package com.facetlauncher.app.ui.facets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.AppRowPresentation
import com.facetlauncher.app.data.model.DockDisplayMode
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.ui.components.SettingsScreenHeader
import com.facetlauncher.app.ui.components.LocalSettingsRowInset
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted

/** Shared building blocks for [FacetSettingsScreen]'s own nav-list layout. */

@Composable
internal fun ListContentMode.displayLabel(): String = stringResource(displayNameRes)

@Composable
internal fun DockDisplayMode.displayLabel(): String = stringResource(displayNameRes)

@Composable
internal fun AppRowPresentation.displayLabel(): String = stringResource(displayNameRes)

/** "Dock icons"/"Dock text" for the Appearance row's subtext, which names the surface. */
@Composable
internal fun DockDisplayMode.appearanceSummaryLabel(): String = when (this) {
    DockDisplayMode.ICONS -> stringResource(R.string.facet_settings_appearance_dock_icons)
    DockDisplayMode.TEXT -> stringResource(R.string.facet_settings_appearance_dock_text)
    DockDisplayMode.ICONS_AND_TEXT -> stringResource(R.string.facet_settings_appearance_dock_icons_and_text)
}

/** "Home icon only"/"Home icon & text"/"Home text only" — the Home app list's presentation, named for the surface. */
@Composable
internal fun AppRowPresentation.appearanceSummaryLabel(): String = when (this) {
    AppRowPresentation.ICON_ONLY -> stringResource(R.string.facet_settings_appearance_home_icon_only)
    AppRowPresentation.ICON_AND_TEXT -> stringResource(R.string.facet_settings_appearance_home_icon_and_text)
    AppRowPresentation.TEXT_ONLY -> stringResource(R.string.facet_settings_appearance_home_text_only)
}

/**
 * [isActive] switches the trailing button between two distinct states — a disabled
 * checkmark + "Active" once this facet is already live (mirrors `ManageFacetsScreen`'s own
 * `enabled = !isActive` on its overflow menu's equivalent entry), or a clickable, icon-less
 * "Activate facet" otherwise.
 */
@Composable
internal fun FacetSettingsHeader(
    title: String,
    isActive: Boolean,
    onBack: () -> Unit,
    onApplyFacet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsScreenHeader(
        title = title,
        onBack = onBack,
        modifier = modifier,
        actions = {
            TextActionButton(
                text = stringResource(if (isActive) R.string.facet_settings_active else R.string.facet_settings_activate_facet),
                onClick = onApplyFacet,
                enabled = !isActive,
                disabledColor = Accent,
                leadingIcon = if (isActive) Icons.Default.Check else null,
                modifier = Modifier.testTag("facet_settings_apply_button"),
            )
        },
    )
}

@Composable
internal fun FacetSettingsRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .testTag(testTag)
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = LocalSettingsRowInset.current, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.4f),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingIcon?.invoke()
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = Ink)
            if (subtitle != null) {
                Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
    }
}
