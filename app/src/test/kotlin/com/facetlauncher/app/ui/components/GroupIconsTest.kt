package com.facetlauncher.app.ui.components

import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.StarterGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupIconsTest {

    @Test
    fun `the library holds 25 icons`() {
        assertEquals(25, GROUP_ICONS.size)
    }

    @Test
    fun `every starter group's icon is in the library`() {
        // Then a starter never falls back to the grid by accident
        StarterGroup.entries.forEach { assertTrue("${it.name} icon ${it.iconKey}", it.iconKey in GROUP_ICONS) }
    }

    @Test
    fun `every category's default icon is in the library`() {
        AppCategory.entries.forEach { assertTrue("${it.name} icon ${it.defaultIconKey}", it.defaultIconKey in GROUP_ICONS) }
    }

    @Test
    fun `a key the library does not know shows the grid icon`() {
        // Given a group with a key from a newer version
        val group = com.facetlauncher.app.data.model.DrawerGroup(1L, "X", null, "from_the_future", emptySet())

        // Then it shows the grid
        assertEquals(GROUP_ICONS.getValue("grid"), group.icon())
    }
}
