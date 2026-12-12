package com.facetlauncher.app.ui.settings

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.StarterGroup
import com.facetlauncher.app.ui.components.ConfirmDialog
import com.facetlauncher.app.ui.components.LabeledDropdownRow
import com.facetlauncher.app.ui.components.ReorderRowDefaults
import com.facetlauncher.app.ui.components.SettingsIconBadgeSize
import com.facetlauncher.app.ui.components.StickyHeaderScrollColumn
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.components.ThemedDropdownMenu
import com.facetlauncher.app.ui.components.ThemedDropdownMenuItem
import com.facetlauncher.app.ui.components.TonalButton
import com.facetlauncher.app.ui.components.icon
import com.facetlauncher.app.ui.components.label
import com.facetlauncher.app.ui.components.rememberDragReorderState
import com.facetlauncher.app.ui.theme.Faint
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.LocalIsDarkTheme
import com.facetlauncher.app.ui.theme.Surface
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

private val GROUP_ROW_HEIGHT = 64.dp

/** What the open sheet is for; the add list, a group's editor, or a new custom group's editor. */
private sealed interface GroupSheet {
    data object Add : GroupSheet
    data object NewCustom : GroupSheet
    data class Edit(val groupId: Long) : GroupSheet
}

/**
 * Edit groups: every group of the drawer's Smart groups layout, reorderable, with add, edit and delete, and a button that runs
 * smart grouping once for all smart groups. Reached from the drawer's menu and from App Drawer settings.
 */
@Composable
fun EditGroupsScreen(
    onBack: () -> Unit,
    onOpenGroupApps: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditGroupsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    EditGroupsContent(
        uiState = uiState,
        onBack = onBack,
        onOpenGroupApps = onOpenGroupApps,
        actions = EditGroupsActions(
            addSmart = viewModel::addSmartGroup,
            addCustom = viewModel::addCustomGroup,
            update = viewModel::update,
            delete = viewModel::delete,
            reorder = viewModel::reorder,
            requestPopulate = viewModel::requestPopulate,
            confirmPopulate = viewModel::confirmPopulate,
            dismissPopulate = viewModel::dismissPopulate,
        ),
        modifier = modifier,
    )
}

internal class EditGroupsActions(
    val addSmart: (AppCategory, String, (Long) -> Unit) -> Unit,
    val addCustom: (String, String, (Long) -> Unit) -> Unit,
    val update: (Long, String, String) -> Unit,
    val delete: (Long, Long?) -> Unit,
    val reorder: (List<Long>) -> Unit,
    val requestPopulate: (Long?) -> Unit,
    val confirmPopulate: () -> Unit,
    val dismissPopulate: () -> Unit,
)

@Composable
internal fun EditGroupsContent(
    uiState: EditGroupsUiState,
    onBack: () -> Unit,
    onOpenGroupApps: (Long) -> Unit,
    actions: EditGroupsActions,
    modifier: Modifier = Modifier,
) {
    var sheet by remember { mutableStateOf<GroupSheet?>(null) }
    var pendingDelete by remember { mutableStateOf<GroupRow?>(null) }
    val requestDelete: (GroupRow) -> Unit = { row ->
        if (row.appCount == 0) actions.delete(row.group.id, null) else pendingDelete = row
    }

    StickyHeaderScrollColumn(
        title = stringResource(R.string.edit_groups_title),
        onBack = onBack,
        testTag = "edit_groups_screen",
        modifier = modifier,
        headerAction = {
            TextActionButton(
                text = stringResource(R.string.edit_groups_add),
                onClick = { sheet = GroupSheet.Add },
                enabled = uiState.canAdd,
                leadingIcon = Icons.Default.Add,
                modifier = Modifier.testTag("edit_groups_add_button"),
            )
        },
    ) {
        if (!uiState.canAdd) {
            Text(
                text = stringResource(R.string.edit_groups_limit, uiState.rows.size),
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                modifier = Modifier.padding(bottom = 8.dp).testTag("edit_groups_limit_note"),
            )
        }
        GroupsReorderList(
            rows = uiState.rows,
            onEdit = { sheet = GroupSheet.Edit(it.group.id) },
            onDelete = requestDelete,
            canDelete = uiState.rows.size > 1,
            onReorder = actions.reorder,
        )
        if (uiState.rows.any { it.group.isSmart }) {
            TonalButton(
                text = stringResource(R.string.edit_groups_populate_all),
                onClick = { actions.requestPopulate(null) },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).testTag("edit_groups_populate_all"),
            )
        }
    }

    GroupSheets(uiState, sheet, { sheet = it }, onOpenGroupApps, actions, requestDelete)
    pendingDelete?.let { row ->
        DeleteGroupDialog(
            row = row,
            others = uiState.rows.map { it.group }.filter { it.id != row.group.id }.toImmutableList(),
            onConfirm = { destination -> pendingDelete = null; sheet = null; actions.delete(row.group.id, destination) },
            onDismiss = { pendingDelete = null },
        )
    }
    uiState.pendingPopulate?.let { request ->
        PopulateDialog(request, uiState.rows.firstOrNull { it.group.id == request.groupId }?.group?.label(), actions)
    }
}

@Composable
private fun GroupSheets(
    uiState: EditGroupsUiState,
    sheet: GroupSheet?,
    onSheetChange: (GroupSheet?) -> Unit,
    onOpenGroupApps: (Long) -> Unit,
    actions: EditGroupsActions,
    requestDelete: (GroupRow) -> Unit,
) {
    when (sheet) {
        null -> Unit
        GroupSheet.Add -> AddGroupSheet(
            suggestions = uiState.suggestions,
            onPickCategory = { suggestion, name -> actions.addSmart(suggestion.category, name) { id -> onSheetChange(null); actions.requestPopulate(id) } },
            onCreateOwn = { onSheetChange(GroupSheet.NewCustom) },
            onDismiss = { onSheetChange(null) },
        )
        GroupSheet.NewCustom -> GroupEditorSheet(
            group = null,
            appCount = 0,
            canDelete = false,
            onSave = { name, icon -> actions.addCustom(name, icon) { id -> onSheetChange(null); onOpenGroupApps(id) } },
            onOpenApps = {},
            onPopulate = {},
            onDelete = {},
            onDismiss = { onSheetChange(null) },
        )
        is GroupSheet.Edit -> {
            val row = uiState.rows.firstOrNull { it.group.id == sheet.groupId }
            if (row == null) {
                onSheetChange(null)
            } else {
                GroupEditorSheet(
                    group = row.group,
                    appCount = row.appCount,
                    canDelete = uiState.rows.size > 1,
                    onSave = { name, icon -> actions.update(row.group.id, name, icon); onSheetChange(null) },
                    onOpenApps = { onSheetChange(null); onOpenGroupApps(row.group.id) },
                    onPopulate = { actions.requestPopulate(row.group.id) },
                    onDelete = { requestDelete(row) },
                    onDismiss = { onSheetChange(null) },
                )
            }
        }
    }
}

/** Asks where a group's apps go: automatically (each to its smart group, else the fallback) or all to one group. */
@Composable
private fun DeleteGroupDialog(row: GroupRow, others: ImmutableList<DrawerGroup>, onConfirm: (Long?) -> Unit, onDismiss: () -> Unit) {
    var destination by remember(row.group.id) { mutableStateOf<Long?>(null) }
    ConfirmDialog(
        title = stringResource(R.string.edit_groups_delete),
        message = stringResource(R.string.edit_groups_delete_message, row.group.label()),
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = { onConfirm(destination) },
        onDismiss = onDismiss,
        extraContent = {
            LabeledDropdownRow(
                title = stringResource(R.string.edit_groups_delete_move_title),
                options = listOf<Long?>(null) + others.map { it.id },
                selected = destination,
                label = { id ->
                    val group = others.firstOrNull { it.id == id }
                    if (group == null) stringResource(R.string.edit_groups_delete_move_auto) else stringResource(R.string.edit_groups_delete_move_to, group.label())
                },
                onSelect = { destination = it },
                testTag = "edit_groups_delete_move_row",
            )
        },
    )
}

/** Warns before smart grouping moves anything; says how many of the moves undo the user's own placements. */
@Composable
private fun PopulateDialog(request: PopulateRequest, groupName: String?, actions: EditGroupsActions) {
    val nothing = request.moveCount == 0
    val moves = when {
        nothing -> stringResource(R.string.edit_groups_populate_nothing)
        request.userPlacedCount > 0 -> stringResource(R.string.edit_groups_populate_message, request.moveCount) + "\n\n" +
            stringResource(R.string.edit_groups_populate_warning, request.userPlacedCount)
        else -> stringResource(R.string.edit_groups_populate_message, request.moveCount)
    }
    // Regrouping one group asks first whether to re-organize the apps into it.
    val message = if (groupName != null && !nothing) stringResource(R.string.edit_groups_regroup_into, groupName) + "\n\n" + moves else moves
    ConfirmDialog(
        title = stringResource(R.string.edit_groups_populate_title),
        message = message,
        confirmLabel = stringResource(if (nothing) R.string.action_done else R.string.edit_groups_populate_confirm),
        onConfirm = if (nothing) actions.dismissPopulate else actions.confirmPopulate,
        onDismiss = actions.dismissPopulate,
        destructive = request.userPlacedCount > 0,
    )
}

@Composable
private fun GroupsReorderList(
    rows: ImmutableList<GroupRow>,
    onEdit: (GroupRow) -> Unit,
    onDelete: (GroupRow) -> Unit,
    canDelete: Boolean,
    onReorder: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var order by remember(rows) { mutableStateOf<List<GroupRow>>(rows) }
    val rowHeightPx = with(LocalDensity.current) { GROUP_ROW_HEIGHT.toPx() }
    val reorderState = rememberDragReorderState(
        items = order,
        key = { it.group.id },
        axis = Orientation.Vertical,
        slotSizePx = rowHeightPx,
        onOrderChange = { order = it },
        onDragCommit = { committed -> onReorder(committed.map { it.group.id }) },
    )
    val rowShape = MaterialTheme.shapes.medium
    LazyColumn(
        modifier = modifier.fillMaxWidth().height(GROUP_ROW_HEIGHT * order.size).testTag("edit_groups_list"),
        userScrollEnabled = false,
    ) {
        items(order, key = { it.group.id }) { row ->
            val isDragging = reorderState.isDragging(row)
            GroupListRow(
                row = row,
                canDelete = canDelete,
                onEdit = { onEdit(row) },
                onDelete = { onDelete(row) },
                dragHandleModifier = reorderState.dragModifier(row),
                modifier = Modifier
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) reorderState.dragOffset else 0f
                        scaleX = if (isDragging) ReorderRowDefaults.DRAG_SCALE else 1f
                        scaleY = if (isDragging) ReorderRowDefaults.DRAG_SCALE else 1f
                        shadowElevation = if (isDragging) ReorderRowDefaults.DRAG_ELEVATION.toPx() else 0f
                        shape = rowShape
                        clip = false
                    }
                    .then(if (isDragging) Modifier.background(Surface, rowShape) else Modifier.animateItem()),
            )
        }
    }
}

@Composable
private fun GroupListRow(
    row: GroupRow,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier,
) {
    val group = row.group
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(GROUP_ROW_HEIGHT)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onEdit)
            .testTag("edit_groups_row_${group.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            Icons.Default.DragHandle,
            contentDescription = stringResource(R.string.drag_to_reorder_content_description),
            tint = Faint,
            modifier = Modifier.testTag("edit_groups_handle_${group.id}").then(dragHandleModifier),
        )
        AccentIconBadge(group.icon())
        Column(modifier = Modifier.weight(1f)) {
            Text(group.label(), style = MaterialTheme.typography.bodyLarge, color = Ink)
            Text(
                text = stringResource(if (group.isSmart) R.string.edit_groups_kind_smart else R.string.edit_groups_kind_custom) + " · " +
                    pluralStringResource(R.plurals.folder_app_count, row.appCount, row.appCount),
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("edit_groups_menu_${group.id}")) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.drawer_search_more_options), tint = Muted)
            }
            ThemedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                ThemedDropdownMenuItem(
                    label = stringResource(R.string.edit_groups_edit),
                    onClick = { menuOpen = false; onEdit() },
                    modifier = Modifier.testTag("edit_groups_menu_edit_${group.id}"),
                )
                if (canDelete) {
                    ThemedDropdownMenuItem(
                        label = stringResource(R.string.action_delete),
                        onClick = { menuOpen = false; onDelete() },
                        destructive = true,
                        modifier = Modifier.testTag("edit_groups_menu_delete_${group.id}"),
                    )
                }
            }
        }
    }
}

/** A group's icon in the list: the user's accent as a glyph on a low-alpha circle of it, shaped like a Settings badge. */
@Composable
private fun AccentIconBadge(icon: ImageVector) {
    val accent = Accent
    Box(
        modifier = Modifier
            .size(SettingsIconBadgeSize)
            .clip(CircleShape)
            .background(accent.copy(alpha = if (LocalIsDarkTheme.current) 0.24f else 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EditGroupsScreenPreview() {
    val groups = StarterGroup.entries.mapIndexed { index, starter ->
        DrawerGroup(index + 1L, "", starter, starter.iconKey, starter.categories)
    }
    FacetLauncherTheme {
        EditGroupsContent(
            uiState = EditGroupsUiState(
                rows = groups.map { GroupRow(it, 12) }.toImmutableList(),
                suggestions = persistentListOf(),
                fallback = groups.last(),
            ),
            onBack = {},
            onOpenGroupApps = {},
            actions = EditGroupsActions({ _, _, _ -> }, { _, _, _ -> }, { _, _, _ -> }, { _, _ -> }, {}, {}, {}, {}),
        )
    }
}
