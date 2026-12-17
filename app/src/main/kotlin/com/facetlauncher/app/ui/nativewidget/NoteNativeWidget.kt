package com.facetlauncher.app.ui.nativewidget

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.data.model.NoteContent
import com.facetlauncher.app.domain.NoteLine
import com.facetlauncher.app.domain.WidgetTier
import com.facetlauncher.app.domain.noteLines
import com.facetlauncher.app.domain.toggleNoteLine
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted

private val EDIT_TOUCH_SIZE = 36.dp
private val EDIT_CIRCLE_SIZE = 32.dp
private const val EDIT_CIRCLE_ALPHA = 0.18f

/** A run of plain lines, drawn as one paragraph, or one checklist item. */
private data class NoteBlock(val text: String, val item: NoteLine?)

private fun noteBlocks(body: String): List<NoteBlock> {
    val blocks = mutableListOf<NoteBlock>()
    noteLines(body).forEach { line ->
        val last = blocks.lastOrNull()
        when {
            line.checked != null -> blocks += NoteBlock(line.text, line)
            last != null && last.item == null -> blocks[blocks.lastIndex] = NoteBlock(last.text + "\n" + line.text, null)
            else -> blocks += NoteBlock(line.text, null)
        }
    }
    return blocks
}

/**
 * A note. Empty, a tap anywhere opens the editor; filled, only the pencil does, and its checklist boxes tick in place.
 * The short size shows the first line, the middle one what fits, the wide one scrolls through all of it.
 */
@Composable
internal fun NoteNativeWidget(tier: WidgetTier, note: NoteContent?, onEdit: () -> Unit, onChange: (NoteContent) -> Unit) {
    if (note == null || note.isEmpty) {
        Box(modifier = Modifier.fillMaxSize().clickable(onClick = onEdit).testTag("note_widget_empty"), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.native_widget_note_add), style = MaterialTheme.typography.labelMedium, color = Muted, textAlign = TextAlign.Center)
        }
        return
    }
    val toggle = { index: Int -> onChange(note.copy(body = toggleNoteLine(note.body, index))) }
    Box(modifier = Modifier.fillMaxSize().clipToBounds().testTag("note_widget")) {
        if (tier == WidgetTier.SMALL) ShortNote(note, toggle) else FullNote(note, scrolls = tier == WidgetTier.LARGE, toggle)
        EditButton(onEdit, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun EditButton(onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(EDIT_TOUCH_SIZE).clip(CircleShape).clickable(onClick = onEdit).testTag("note_widget_edit"),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.size(EDIT_CIRCLE_SIZE).background(Accent.copy(alpha = EDIT_CIRCLE_ALPHA), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.native_widget_note_edit), tint = Accent, modifier = Modifier.size(18.dp))
        }
    }
}

/** The title or first line, then how many items are left, or the next line. */
@Composable
private fun ShortNote(note: NoteContent, onToggle: (Int) -> Unit) {
    val lines = remember(note.body) { noteLines(note.body).filter { it.text.isNotBlank() } }
    val open = lines.count { it.checked == false }
    val first = lines.firstOrNull()
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.padding(end = EDIT_TOUCH_SIZE)) {
            when {
                note.title.isNotBlank() -> NoteTitle(note.title)
                first != null -> NoteRow(first, onToggle)
            }
        }
        if (lines.any { it.checked != null }) {
            Text(pluralStringResource(R.plurals.native_widget_note_items_left, open, open), style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
        } else {
            lines.getOrNull(if (note.title.isNotBlank()) 0 else 1)?.let { NoteRow(it, onToggle) }
        }
    }
}

@Composable
private fun FullNote(note: NoteContent, scrolls: Boolean, onToggle: (Int) -> Unit) {
    val blocks = remember(note.body) { noteBlocks(note.body) }
    val hasTitle = note.title.isNotBlank()

    @Composable
    fun Block(index: Int, block: NoteBlock) {
        // The first row stops short of the pencil.
        val inset = if (index == 0 && !hasTitle) Modifier.padding(end = EDIT_TOUCH_SIZE) else Modifier
        Box(modifier = inset) {
            val item = block.item
            if (item != null) {
                NoteRow(item, onToggle)
            } else {
                Text(block.text, style = MaterialTheme.typography.bodyMedium, color = Ink, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val title: @Composable () -> Unit = {
        Box(modifier = Modifier.padding(end = EDIT_TOUCH_SIZE, bottom = 4.dp)) { NoteTitle(note.title) }
    }
    if (scrolls) {
        LazyColumn(modifier = Modifier.fillMaxSize().testTag("note_widget_scroll")) {
            if (hasTitle) item { title() }
            items(blocks.size) { Block(it, blocks[it]) }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            if (hasTitle) title()
            blocks.forEachIndexed { index, block -> Block(index, block) }
        }
    }
}

@Composable
private fun NoteTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun NoteRow(line: NoteLine, onToggle: (Int) -> Unit) {
    val checked = line.checked
    if (checked == null) {
        Text(line.text, style = MaterialTheme.typography.bodyMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(width = 32.dp, height = 28.dp)
                .toggleable(value = checked, role = Role.Checkbox) { onToggle(line.index) }
                .testTag("note_widget_box_${line.index}"),
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(
                if (checked) Icons.Default.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                contentDescription = line.text,
                tint = if (checked) Muted else Accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            line.text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (checked) Muted else Ink,
            textDecoration = if (checked) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteMediumPreview() = FacetLauncherTheme { NativeWidgetPreviewBox(NativeWidgetType.NOTE, 148, 148) }

@Preview
@Composable
private fun NoteShortPreview() = FacetLauncherTheme { NativeWidgetPreviewBox(NativeWidgetType.NOTE, 148, 72) }
