package com.facetlauncher.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HiddenAppsTest {

    private fun app(name: String) = AppInfo(packageName = "com.example.$name", activityName = ".Main", label = name, icon = null)

    private val chat = app("chat")
    private val maps = app("maps")
    private val notes = app("notes")

    @Test
    fun `hidden apps leave lists and folders, and an emptied folder stays`() {
        // Given a list with an app and a folder of that app
        val items = listOf(PlacedItem.SingleApp(chat), PlacedItem.SingleApp(maps), PlacedItem.FolderItem(Folder(1, "Talk", listOf(chat))))

        // When that app is hidden
        val shown = items.itemsWithoutHidden(setOf(chat.vaultKey))

        // Then it is gone from both, and the folder remains
        assertEquals(listOf(PlacedItem.SingleApp(maps), PlacedItem.FolderItem(Folder(1, "Talk", emptyList()))), shown)
    }

    @Test
    fun `a reorder leaves hidden entries in their own slots`() {
        // Given a stored order with the middle entry not shown
        val full = listOf("a", "hidden", "b", "c")

        // When the shown ones are dragged into a new order
        val merged = mergeReorder(full, listOf("c", "a", "b")) { it == "hidden" }

        // Then the hidden one has not moved
        assertEquals(listOf("c", "hidden", "a", "b"), merged)
    }

    @Test
    fun `a reorder keeps every shown entry even when the stored list is behind`() {
        val merged = mergeReorder(listOf("a"), listOf("b", "a")) { false }

        assertEquals(listOf("b", "a"), merged)
        assertEquals(listOf(notes), listOf(notes).withoutHidden(emptySet()))
    }

    @Test
    fun `search gets the hidden apps alone, each marked as hidden`() {
        // Given two apps, one hidden
        val apps = listOf(chat, maps)

        // Then search is given that one, marked, and nothing when nothing is hidden
        assertEquals(listOf(chat.copy(isHiddenResult = true)), apps.hiddenForSearch(setOf(chat.vaultKey)))
        assertEquals(emptyList<AppInfo>(), apps.hiddenForSearch(emptySet()))
    }
}
