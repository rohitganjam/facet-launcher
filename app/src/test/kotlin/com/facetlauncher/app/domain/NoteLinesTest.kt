package com.facetlauncher.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteLinesTest {

    private val body = "Shop\n☐ Milk\n☑ Bread"

    @Test
    fun `marked lines are checklist items and the rest is text`() {
        assertEquals(listOf(NoteLine(0, "Shop", null), NoteLine(1, "Milk", false), NoteLine(2, "Bread", true)), noteLines(body))
    }

    @Test
    fun `ticking an item leaves it where it is`() {
        assertEquals("Shop\n☑ Milk\n☑ Bread", toggleNoteLine(body, 1))
        assertEquals("Shop\n☐ Milk\n☐ Bread", toggleNoteLine(body, 2))
    }

    @Test
    fun `clearing removes only ticked items`() {
        assertEquals("Shop\n☐ Milk", clearTickedNoteLines(body))
    }

    @Test
    fun `the checklist button marks the cursor's line and unmarks it again`() {
        val marked = toggleNoteChecklist("one\ntwo", 7)

        assertEquals(NoteEdit("one\n☐ two", 9), marked)
        assertEquals(NoteEdit("one\ntwo", 7), toggleNoteChecklist(marked.text, marked.cursor))
    }

    @Test
    fun `the cursor's line says whether it is a checklist item`() {
        assertEquals(false, isNoteChecklistLine(body, 2))
        assertEquals(true, isNoteChecklistLine(body, body.length))
        assertEquals(false, isNoteChecklistLine("", 0))
    }

    @Test
    fun `enter after an item starts the next one`() {
        assertEquals(NoteEdit("☐ Milk\n☐ ", 9), continueNoteChecklist("☐ Milk", "☐ Milk\n", 7))
    }

    @Test
    fun `enter on an empty item ends the list`() {
        assertEquals(NoteEdit("☐ Milk\n", 7), continueNoteChecklist("☐ Milk\n☐ ", "☐ Milk\n☐ \n", 10))
    }

    @Test
    fun `enter after plain text is left alone`() {
        assertEquals(NoteEdit("hi\n", 3), continueNoteChecklist("hi", "hi\n", 3))
    }
}
