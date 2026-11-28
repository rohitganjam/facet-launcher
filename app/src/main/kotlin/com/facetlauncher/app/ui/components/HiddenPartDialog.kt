package com.facetlauncher.app.ui.components

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.domain.HiddenAdd
import com.facetlauncher.app.domain.HiddenContent
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Surface

/**
 * Asked when something is about to go into a part of Home the facet does not show: show it, add it anyway, or neither.
 * [onAddOnly] `null` leaves that choice out. Home press cancels it.
 */
@Composable
fun HiddenPartDialog(
    title: String,
    message: String,
    showLabel: String,
    onShowClick: () -> Unit,
    onAddOnly: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DismissOnHomePress(onDismiss = onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("hidden_part_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = Surface,
        title = { Text(text = title, style = MaterialTheme.typography.titleMedium, color = Ink) },
        text = { Text(text = message, style = MaterialTheme.typography.bodyMedium, color = Muted) },
        // Stacked, since three labels do not fit on a line.
        confirmButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Top) {
                TextActionButton(text = showLabel, onClick = onShowClick, color = Accent, modifier = Modifier.testTag("hidden_part_show"))
                if (onAddOnly != null) {
                    TextActionButton(
                        text = stringResource(R.string.hidden_part_keep_hidden),
                        onClick = onAddOnly,
                        color = Accent,
                        modifier = Modifier.testTag("hidden_part_keep_hidden"),
                    )
                }
                TextActionButton(text = stringResource(R.string.action_cancel), onClick = onDismiss, color = Muted, modifier = Modifier.testTag("hidden_part_cancel"))
            }
        },
    )
}

/** The [HiddenPartDialog] for an app or folder headed to a hidden dock or apps list. [onConfirm] adds it, showing the part when `true`. */
@Composable
fun HiddenListDialog(pending: HiddenAdd, onConfirm: (show: Boolean) -> Unit, onCancel: () -> Unit) {
    val dock = pending.list == PlacementList.DOCK
    val content = listContentSummary(pending.content)
    val context = LocalContext.current
    val keptMessage = stringResource(if (dock) R.string.hidden_dock_added else R.string.hidden_apps_added)
    HiddenPartDialog(
        title = stringResource(if (dock) R.string.hidden_dock_title else R.string.hidden_apps_title),
        message = if (content == null) {
            stringResource(if (dock) R.string.hidden_dock_empty else R.string.hidden_apps_empty)
        } else {
            stringResource(if (dock) R.string.hidden_dock_content else R.string.hidden_apps_content, content)
        },
        showLabel = stringResource(R.string.hidden_part_add_and_show),
        onShowClick = { onConfirm(true) },
        onAddOnly = {
            // Nothing on screen changes, so say it happened.
            Toast.makeText(context, keptMessage, Toast.LENGTH_SHORT).show()
            onConfirm(false)
        },
        onDismiss = onCancel,
    )
}

/** "3 apps and 1 folder", or `null` for nothing. */
@Composable
private fun listContentSummary(content: HiddenContent): String? {
    val apps = pluralStringResource(R.plurals.format_count_apps, content.apps, content.apps).takeIf { content.apps > 0 }
    val folders = pluralStringResource(R.plurals.format_count_folders, content.folders, content.folders).takeIf { content.folders > 0 }
    return if (apps != null && folders != null) stringResource(R.string.format_and, apps, folders) else apps ?: folders
}

@Preview(showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HiddenPartDialogPreview() {
    FacetLauncherTheme {
        HiddenPartDialog(
            title = stringResource(R.string.hidden_dock_title),
            message = stringResource(R.string.hidden_dock_empty),
            showLabel = stringResource(R.string.hidden_part_add_and_show),
            onShowClick = {},
            onAddOnly = {},
            onDismiss = {},
        )
    }
}
