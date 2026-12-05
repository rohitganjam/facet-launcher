package com.facetlauncher.app.ui.drawer

import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerFolderDisplayMode
import com.facetlauncher.app.data.model.DrawerItem
import com.facetlauncher.app.data.model.DrawerPresentation
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.domain.GroupedItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DrawerPagedGridTest {

    private fun app(name: String) = DrawerItem.AppEntry(AppInfo(packageName = "com.example.$name", activityName = ".Main", label = name, icon = null))

    private val folder = Folder(id = 1L, name = "F", apps = emptyList())

    @Test
    fun `page count rounds up and is never zero`() {
        // Given 20 items per page
        assertEquals(1, drawerPageCount(itemCount = 0, pageSize = 20))
        assertEquals(1, drawerPageCount(itemCount = 20, pageSize = 20))
        assertEquals(2, drawerPageCount(itemCount = 21, pageSize = 20))
        assertEquals(3, drawerPageCount(itemCount = 41, pageSize = 20))
    }

    @Test
    fun `an index maps to the page that holds it`() {
        assertEquals(0, drawerPageOfIndex(19, pageSize = 20))
        assertEquals(1, drawerPageOfIndex(20, pageSize = 20))
        assertEquals(2, drawerPageOfIndex(45, pageSize = 20))
    }

    @Test
    fun `a page size of zero or less falls back to the first page`() {
        assertEquals(0, drawerPageOfIndex(5, pageSize = 0))
        assertEquals(1, drawerPageCount(itemCount = 5, pageSize = 0))
    }

    @Test
    fun `pinned folders sit before or after the apps as in the scrolling grid`() {
        // Given two apps and one pinned folder
        val apps = listOf(app("a"), app("b"))

        // Then show first puts the folder at index 0 and show last at the end
        assertTrue(pagedGridItems(apps, listOf(folder), DrawerFolderDisplayMode.SHOW_FIRST).first() is DrawerItem.FolderEntry)
        assertTrue(pagedGridItems(apps, listOf(folder), DrawerFolderDisplayMode.SHOW_LAST).last() is DrawerItem.FolderEntry)
    }

    @Test
    fun `other folder modes leave the apps untouched`() {
        val apps = listOf(app("a"), app("b"))

        assertEquals(apps, pagedGridItems(apps, listOf(folder), DrawerFolderDisplayMode.DO_NOT_SHOW))
        assertEquals(apps, pagedGridItems(apps, listOf(folder), DrawerFolderDisplayMode.INLINE))
    }

    @Test
    fun `pages count as a grid presentation but list does not`() {
        assertTrue(DrawerPresentation.PAGES.isGrid)
        assertTrue(DrawerPresentation.GRID.isGrid)
        assertFalse(DrawerPresentation.LIST.isGrid)
    }

    @Test
    fun `item letters map each item to its letter group`() {
        // Given apps grouped under A and B
        val a = app("a1")
        val b = app("b1")
        val grouped = GroupedItems(
            groups = linkedMapOf("A" to listOf<DrawerItem>(a), "B" to listOf<DrawerItem>(b)),
            letters = listOf("A", "B"),
            headerIndexForLetter = emptyMap(),
            firstAppIndexForLetter = emptyMap(),
        )

        // When the letters are mapped
        val letters = itemLettersOf(grouped)

        // Then each item resolves to its own letter and an unknown item to none
        assertEquals("A", letters[a.itemKey()])
        assertEquals("B", letters[b.itemKey()])
        assertEquals(null, letters[DrawerItem.FolderEntry(folder).itemKey()])
    }
}
