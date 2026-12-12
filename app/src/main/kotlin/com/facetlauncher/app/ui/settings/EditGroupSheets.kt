@file:OptIn(ExperimentalLayoutApi::class)

package com.facetlauncher.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.MAX_GROUP_NAME_LENGTH
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.ui.components.GROUP_ICONS
import com.facetlauncher.app.ui.components.PrimaryButton
import com.facetlauncher.app.ui.components.SettingsIconBadge
import com.facetlauncher.app.ui.components.SettingsIconBadgeSize
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.components.ThemedModalBottomSheet
import com.facetlauncher.app.ui.components.TonalButton
import com.facetlauncher.app.ui.components.label
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.ErrorColor
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.SettingsSectionHue
import kotlinx.collections.immutable.ImmutableList
import com.facetlauncher.app.ui.theme.InkInverted

private const val DEFAULT_NEW_GROUP_ICON = "folder"

/** The "Add group" sheet: the smart categories found on the phone with their app counts, then "Create your own". */
@Composable
internal fun AddGroupSheet(
    suggestions: ImmutableList<CategorySuggestion>,
    onPickCategory: (CategorySuggestion, String) -> Unit,
    onCreateOwn: () -> Unit,
    onDismiss: () -> Unit,
) {
    ThemedModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp).testTag("edit_groups_add_sheet"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.edit_groups_add_title), style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(
                text = stringResource(if (suggestions.isEmpty()) R.string.edit_groups_add_none else R.string.edit_groups_add_smart_header),
                style = MaterialTheme.typography.labelMedium,
                color = Muted,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            suggestions.forEach { suggestion ->
                val name = suggestion.category.label()
                SheetRow(
                    icon = GROUP_ICONS[suggestion.category.defaultIconKey] ?: Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    title = name,
                    subtitle = pluralStringResource(R.plurals.folder_app_count, suggestion.appCount, suggestion.appCount),
                    onClick = { onPickCategory(suggestion, name) },
                    modifier = Modifier.testTag("edit_groups_add_suggestion_${suggestion.category.name}"),
                )
            }
            SheetRow(
                icon = GROUP_ICONS.getValue(DEFAULT_NEW_GROUP_ICON),
                title = stringResource(R.string.edit_groups_add_create),
                subtitle = stringResource(R.string.edit_groups_add_create_hint),
                onClick = onCreateOwn,
                modifier = Modifier.testTag("edit_groups_add_create"),
            )
        }
    }
}

@Composable
private fun SheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SettingsIconBadge(icon, SettingsSectionHue.SYSTEM)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Ink)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
}

/** What [GroupEditorSheet] edits: an existing [group], or a new custom group when null. */
@Composable
internal fun GroupEditorSheet(
    group: DrawerGroup?,
    appCount: Int,
    canDelete: Boolean,
    onSave: (name: String, iconKey: String) -> Unit,
    onOpenApps: () -> Unit,
    onPopulate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val starterLabel = group?.takeIf { it.name.isBlank() }?.label().orEmpty()
    val initialName = group?.label().orEmpty()
    var name by remember(group?.id) { mutableStateOf(initialName) }
    var iconKey by remember(group?.id) { mutableStateOf(group?.iconKey ?: DEFAULT_NEW_GROUP_ICON) }

    ThemedModalBottomSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .testTag("group_editor_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(if (group == null) R.string.edit_groups_new_title else R.string.edit_groups_edit_title),
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
            )
            GroupNameField(name = name, onNameChange = { name = it.take(MAX_GROUP_NAME_LENGTH) })
            Text(stringResource(R.string.edit_groups_icon_label), style = MaterialTheme.typography.labelMedium, color = Muted)
            GroupIconPicker(selectedKey = iconKey, onSelect = { iconKey = it })
            if (group != null) GroupEditorActions(group, appCount, onOpenApps, onPopulate)
            PrimaryButton(
                text = stringResource(R.string.edit_groups_save),
                onClick = { onSave(if (name == starterLabel) "" else name.trim(), iconKey) },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("group_editor_save"),
            )
            if (group != null && canDelete) {
                TextActionButton(
                    text = stringResource(R.string.edit_groups_delete),
                    onClick = onDelete,
                    color = ErrorColor,
                    modifier = Modifier.align(Alignment.CenterHorizontally).testTag("group_editor_delete"),
                )
            }
        }
    }
}

@Composable
private fun GroupNameField(name: String, onNameChange: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        singleLine = true,
        label = { Text(stringResource(R.string.edit_groups_name_label)) },
        // Spelled out so the field reads as this app's, not a stock Material one (see RenameDialog).
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Ink,
            unfocusedTextColor = Ink,
            focusedBorderColor = Accent,
            unfocusedBorderColor = Hairline,
            cursorColor = Accent,
            focusedLabelColor = Accent,
            unfocusedLabelColor = Muted,
        ),
        modifier = Modifier.fillMaxWidth().testTag("group_editor_name"),
    )
}

@Composable
private fun GroupIconPicker(selectedKey: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GROUP_ICONS.forEach { (key, vector) ->
            val selected = key == selectedKey
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(SettingsIconBadgeSize)
                    .clip(CircleShape)
                    .then(if (selected) Modifier.background(Accent) else Modifier)
                    .clickable { onSelect(key) }
                    .semantics { contentDescription = key }
                    .testTag("group_editor_icon_$key"),
            ) {
                // Unselected icons are the Settings badges (tinted circle, coloured glyph); the selected one is filled with the accent.
                if (selected) {
                    Icon(imageVector = vector, contentDescription = null, tint = InkInverted, modifier = Modifier.size(24.dp))
                } else {
                    SettingsIconBadge(vector, SettingsSectionHue.SYSTEM)
                }
            }
        }
    }
}

/** "Apps in this group" and, for a smart group, the Populate button. */
@Composable
private fun GroupEditorActions(group: DrawerGroup, appCount: Int, onOpenApps: () -> Unit, onPopulate: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onOpenApps).padding(vertical = 8.dp).testTag("group_editor_apps"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(stringResource(R.string.edit_groups_apps_row), style = MaterialTheme.typography.bodyLarge, color = Ink)
            Text(pluralStringResource(R.plurals.folder_app_count, appCount, appCount), style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Muted)
    }
    if (group.isSmart) {
        TonalButton(
            text = stringResource(R.string.edit_groups_regroup),
            onClick = onPopulate,
            modifier = Modifier.fillMaxWidth().testTag("group_editor_populate"),
        )
    }
  }
}
