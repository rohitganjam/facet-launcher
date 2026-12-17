package com.facetlauncher.app.ui.nativewidget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.NoteContent
import com.facetlauncher.app.domain.NOTE_CHECKED
import com.facetlauncher.app.domain.NoteEdit
import com.facetlauncher.app.domain.clearTickedNoteLines
import com.facetlauncher.app.domain.continueNoteChecklist
import com.facetlauncher.app.domain.isNoteChecklistLine
import com.facetlauncher.app.domain.toggleNoteChecklist
import com.facetlauncher.app.ui.components.ConfirmDialog
import com.facetlauncher.app.ui.components.DismissOnHomePress
import com.facetlauncher.app.ui.components.ThemedModalBottomSheet
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.SurfaceContainer

private const val MAX_TITLE_LENGTH = 60
private const val MAX_BODY_LENGTH = 2000
private const val HALF_HEIGHT = 0.5f
private const val MAX_HEIGHT = 0.92f
private const val SELECTED_ALPHA = 0.18f

/** The drag handle, title and toolbar, which the body's height makes up to half the screen with. */
private val EDITOR_CHROME_HEIGHT = 168.dp

/** A Note widget's editor. It saves as it is typed in, so closing it any way keeps the note. */
@Composable
internal fun NoteEditorSheet(note: NoteContent, onChange: (NoteContent) -> Unit, onDismiss: () -> Unit) {
    ThemedModalBottomSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true, containerColor = SurfaceContainer) {
        NoteEditorContent(note, onChange)
    }
}

@Composable
internal fun NoteEditorContent(note: NoteContent, onChange: (NoteContent) -> Unit) {
    // Held here while typing: the saved value comes back a moment later and would move the cursor.
    var title by rememberSaveable { mutableStateOf(note.title) }
    var body by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(note.body, TextRange(note.body.length))) }
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    // Only a new note brings the keyboard up: an existing one opens at half height, to be read first.
    val startsEmpty = remember { note.isEmpty }
    LaunchedEffect(Unit) { if (startsEmpty) titleFocus.requestFocus() }
    val screenHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val bodyMinHeight = (screenHeight * HALF_HEIGHT - EDITOR_CHROME_HEIGHT).coerceAtLeast(0.dp)

    fun set(edit: NoteEdit) {
        body = TextFieldValue(edit.text, TextRange(edit.cursor))
        onChange(NoteContent(title, edit.text))
    }
    var confirmingClear by rememberSaveable { mutableStateOf(false) }
    if (confirmingClear) {
        ClearNoteDialog(
            onConfirm = {
                confirmingClear = false
                title = ""
                body = TextFieldValue()
                onChange(NoteContent())
            },
            onDismiss = { confirmingClear = false },
        )
    }
    val colors = TextFieldDefaults.colors(
        focusedTextColor = Ink,
        unfocusedTextColor = Ink,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        focusedPlaceholderColor = Muted,
        unfocusedPlaceholderColor = Muted,
        cursorColor = Accent,
    )
    Column(modifier = Modifier.fillMaxWidth().heightIn(max = screenHeight * MAX_HEIGHT).navigationBarsPadding().imePadding().padding(start = 8.dp, end = 8.dp, bottom = 8.dp).testTag("note_editor")) {
        TextField(
            value = title,
            onValueChange = {
                title = it.take(MAX_TITLE_LENGTH)
                onChange(NoteContent(title, body.text))
            },
            placeholder = { Text(stringResource(R.string.native_widget_note_title_hint), style = MaterialTheme.typography.titleMedium) },
            textStyle = MaterialTheme.typography.titleMedium,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { bodyFocus.requestFocus() }),
            colors = colors,
            modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).testTag("note_editor_title"),
        )
        TextField(
            value = body,
            onValueChange = { next ->
                if (next.text == body.text) {
                    body = next
                } else if (next.text.length <= MAX_BODY_LENGTH) {
                    val edit = continueNoteChecklist(body.text, next.text, next.selection.start)
                    if (edit.text == next.text) {
                        body = next
                        onChange(NoteContent(title, next.text))
                    } else {
                        set(edit)
                    }
                }
            },
            placeholder = { Text(stringResource(R.string.native_widget_note_body_hint), style = MaterialTheme.typography.bodyLarge) },
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            colors = colors,
            // Half height until the note needs more, then it grows and scrolls.
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = bodyMinHeight).focusRequester(bodyFocus).testTag("note_editor_body"),
        )
        EditorToolbar(
            body = body,
            canClear = title.isNotEmpty() || body.text.isNotEmpty(),
            onEdit = ::set,
            onClear = { confirmingClear = true },
        )
    }
}

@Composable
private fun EditorToolbar(body: TextFieldValue, canClear: Boolean, onEdit: (NoteEdit) -> Unit, onClear: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChecklistChip(on = isNoteChecklistLine(body.text, body.selection.start)) { onEdit(toggleNoteChecklist(body.text, body.selection.start)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (body.text.lineSequence().any { it.startsWith(NOTE_CHECKED) }) {
                ToolbarChip(stringResource(R.string.native_widget_note_clear_ticked), Icons.Outlined.RemoveDone, "note_editor_clear") {
                    val cleared = clearTickedNoteLines(body.text)
                    onEdit(NoteEdit(cleared, cleared.length))
                }
            }
            if (canClear) ToolbarChip(stringResource(R.string.native_widget_note_clear), Icons.Outlined.Delete, "note_editor_clear_all", onClear)
        }
    }
}

/** The toolbar's one-off actions, in the same chip as the checkbox toggle beside them. */
@Composable
private fun ToolbarChip(label: String, icon: ImageVector, tag: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        colors = AssistChipDefaults.assistChipColors(labelColor = Muted, leadingIconContentColor = Muted),
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = Hairline),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun ClearNoteDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    DismissOnHomePress(onDismiss = onDismiss)
    ConfirmDialog(
        title = stringResource(R.string.native_widget_note_clear_title),
        message = stringResource(R.string.native_widget_note_remove_message),
        confirmLabel = stringResource(R.string.native_widget_note_clear),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

/** Says whether the cursor's line has a checkbox, and turns it on or off: the icon and the fill change with it. */
@Composable
private fun ChecklistChip(on: Boolean, onToggle: () -> Unit) {
    FilterChip(
        selected = on,
        onClick = onToggle,
        label = { Text(stringResource(R.string.native_widget_note_checklist), style = MaterialTheme.typography.labelLarge) },
        leadingIcon = {
            Icon(if (on) Icons.Default.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, contentDescription = null, modifier = Modifier.size(18.dp))
        },
        colors = FilterChipDefaults.filterChipColors(
            labelColor = Muted,
            iconColor = Muted,
            selectedContainerColor = Accent.copy(alpha = SELECTED_ALPHA),
            selectedLabelColor = Ink,
            selectedLeadingIconColor = Accent,
        ),
        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = on, borderColor = Hairline),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.testTag("note_editor_checklist"),
    )
}
