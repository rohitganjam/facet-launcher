package com.facetlauncher.app.domain

/** A checklist item is a plain line starting with one of these marks, so a note stays one string. */
const val NOTE_UNCHECKED = "☐ "
const val NOTE_CHECKED = "☑ "

/** One line of a note's body: [checked] is `null` for plain text. */
data class NoteLine(val index: Int, val text: String, val checked: Boolean?)

fun noteLines(body: String): List<NoteLine> = if (body.isEmpty()) {
    emptyList()
} else {
    body.split('\n').mapIndexed { index, line ->
        when {
            line.startsWith(NOTE_UNCHECKED) -> NoteLine(index, line.removePrefix(NOTE_UNCHECKED), false)
            line.startsWith(NOTE_CHECKED) -> NoteLine(index, line.removePrefix(NOTE_CHECKED), true)
            else -> NoteLine(index, line, null)
        }
    }
}

/** [body] with the checklist item on line [index] ticked or unticked, left where it is. */
fun toggleNoteLine(body: String, index: Int): String = body.split('\n').mapIndexed { i, line ->
    when {
        i != index -> line
        line.startsWith(NOTE_UNCHECKED) -> NOTE_CHECKED + line.removePrefix(NOTE_UNCHECKED)
        line.startsWith(NOTE_CHECKED) -> NOTE_UNCHECKED + line.removePrefix(NOTE_CHECKED)
        else -> line
    }
}.joinToString("\n")

fun clearTickedNoteLines(body: String): String = body.split('\n').filterNot { it.startsWith(NOTE_CHECKED) }.joinToString("\n")

/** An edit of the body: the text and where the cursor ends up. */
data class NoteEdit(val text: String, val cursor: Int)

private fun markOf(line: String): String? = listOf(NOTE_UNCHECKED, NOTE_CHECKED).firstOrNull { line.startsWith(it) }

/** Whether the line the cursor is on is a checklist item. */
fun isNoteChecklistLine(text: String, cursor: Int): Boolean = markOf(text.substring(text.lastIndexOf('\n', cursor - 1) + 1)) != null

/** Turns the line the cursor is on into a checklist item, or back into plain text. */
fun toggleNoteChecklist(text: String, cursor: Int): NoteEdit {
    val start = text.lastIndexOf('\n', cursor - 1) + 1
    val mark = markOf(text.substring(start))
    return if (mark == null) {
        NoteEdit(text.substring(0, start) + NOTE_UNCHECKED + text.substring(start), cursor + NOTE_UNCHECKED.length)
    } else {
        NoteEdit(text.removeRange(start, start + mark.length), (cursor - mark.length).coerceAtLeast(start))
    }
}

/**
 * What typing Enter does in a checklist: the next line is an item too, and Enter on an empty item ends the list.
 * [text] and [cursor] are the field after the keystroke; any other edit is returned as it is.
 */
fun continueNoteChecklist(before: String, text: String, cursor: Int): NoteEdit {
    val unchanged = NoteEdit(text, cursor)
    val typedEnter = text.length == before.length + 1 && cursor > 0 && text[cursor - 1] == '\n' && text.removeRange(cursor - 1, cursor) == before
    if (!typedEnter) return unchanged
    val start = text.lastIndexOf('\n', cursor - 2) + 1
    val line = text.substring(start, cursor - 1)
    val mark = markOf(line) ?: return unchanged
    return if (line.length == mark.length) {
        NoteEdit(text.removeRange(start, cursor), start)
    } else {
        NoteEdit(text.substring(0, cursor) + NOTE_UNCHECKED + text.substring(cursor), cursor + NOTE_UNCHECKED.length)
    }
}
