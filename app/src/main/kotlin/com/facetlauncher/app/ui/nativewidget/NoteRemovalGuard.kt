package com.facetlauncher.app.ui.nativewidget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.facetlauncher.app.R
import com.facetlauncher.app.ui.components.ConfirmDialog
import com.facetlauncher.app.ui.components.DismissOnHomePress

/** Holds a removal back until the user agrees, when it would delete a note that has something in it. */
internal class NoteRemovalGuard {
    var pending by mutableStateOf<(() -> Unit)?>(null)
        private set

    fun remove(hasNote: Boolean, action: () -> Unit) = if (hasNote) pending = action else action()

    fun dismiss() {
        pending = null
    }
}

/** The guard, with its confirmation shown while a removal is held. */
@Composable
internal fun rememberNoteRemovalGuard(): NoteRemovalGuard {
    val guard = remember { NoteRemovalGuard() }
    NoteRemovalDialog(guard)
    return guard
}

@Composable
private fun NoteRemovalDialog(guard: NoteRemovalGuard) {
    val action = guard.pending ?: return
    DismissOnHomePress { guard.dismiss() }
    ConfirmDialog(
        title = stringResource(R.string.native_widget_note_remove_title),
        message = stringResource(R.string.native_widget_note_remove_message),
        confirmLabel = stringResource(R.string.hub_orphaned_remove),
        onConfirm = {
            guard.dismiss()
            action()
        },
        onDismiss = guard::dismiss,
    )
}
