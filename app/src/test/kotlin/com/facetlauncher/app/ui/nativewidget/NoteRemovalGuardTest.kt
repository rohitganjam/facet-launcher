package com.facetlauncher.app.ui.nativewidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NoteRemovalGuardTest {

    @Test
    fun `a filled note is held back until confirmed, anything else goes at once`() {
        // Given a guard and a removal to make
        val guard = NoteRemovalGuard()
        var removed = 0

        // Then with no note it happens straight away
        guard.remove(hasNote = false) { removed++ }
        assertEquals(1, removed)

        // And with one it waits
        guard.remove(hasNote = true) { removed++ }
        assertEquals(1, removed)
        assertNotNull(guard.pending)
    }
}
