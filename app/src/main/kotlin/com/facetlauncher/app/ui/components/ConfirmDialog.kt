package com.facetlauncher.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.ErrorColor
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Surface

/** Shared confirm/cancel dialog — used for facet deletion (F4 requires confirmation before it completes). */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = true,
    extraContent: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("confirm_dialog"),
        shape = MaterialTheme.shapes.extraLarge,
        // AlertDialog's default containerColor resolves to Material3's own
        // surfaceContainerHigh tone, which FacetLightColorScheme never maps — left at the
        // default it renders a faintly different off-white than every other Surface-colored
        // card in the app. Force it explicitly instead of relying on M3's fallback.
        containerColor = Surface,
        title = { Text(text = title, style = MaterialTheme.typography.titleMedium, color = Ink) },
        text = {
            Column {
                Text(text = message, style = MaterialTheme.typography.bodyMedium, color = Muted)
                extraContent?.invoke()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm_dialog_confirm")) {
                Text(text = confirmLabel, style = MaterialTheme.typography.bodyLarge, color = if (destructive) ErrorColor else Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("confirm_dialog_cancel")) {
                Text(text = stringResource(R.string.action_cancel), style = MaterialTheme.typography.bodyLarge, color = Muted)
            }
        },
    )
}
