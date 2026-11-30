package com.facetlauncher.app.domain

import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.domain.ObservePlacedItemsUseCase
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.Folder
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacementTarget
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddToActiveListUseCaseTest {

    private val app = AppInfo(packageName = "com.example.mail", activityName = ".Main", label = "Mail", icon = null)
    private val folder = Folder(id = 7L, name = "Games", apps = emptyList())

    private class Fixture(val target: PlacementTarget, existingItems: Int) {
        val resolveTarget = mock(ResolveActivePlacementTargetUseCase::class.java)
        val placementRepository = mock(PlacementRepository::class.java)
        val observePlacedItems = mock(ObservePlacedItemsUseCase::class.java)
        val facetRepository = mock(FacetRepository::class.java)
        val useCase = AddToActiveListUseCase(resolveTarget, placementRepository, observePlacedItems, facetRepository)

        init {
            kotlinx.coroutines.runBlocking { `when`(resolveTarget(target.list)).thenReturn(target) }
            val existing = List(existingItems) { PlacedItem.FolderItem(Folder(it.toLong(), "f$it", emptyList())) }
            `when`(observePlacedItems.items(target)).thenReturn(flowOf(existing))
            `when`(observePlacedItems.shownItems(target)).thenReturn(flowOf(existing))
        }
    }

    @Test
    fun `an app is appended to the resolved list at the next position`() = runTest {
        listOf(PlacementTarget(PlacementList.DOCK, 1L), PlacementTarget(PlacementList.FAVORITES, 1L), PlacementTarget(PlacementList.DOCK, 2L), PlacementTarget(PlacementList.FAVORITES, 2L)).forEach { target ->
            // Given the resolved list already holds 3 items
            val fixture = Fixture(target, existingItems = 3)

            // When adding an app to that list
            fixture.useCase(target.list, PlacedItem.SingleApp(app))

            // Then it is written to the resolved target, after the existing items
            verify(fixture.placementRepository).addApp(target, app, 3)
        }
    }

    @Test
    fun `a folder is placed in the resolved list at the next position`() = runTest {
        listOf(PlacementTarget(PlacementList.DOCK, 1L), PlacementTarget(PlacementList.FAVORITES, 1L), PlacementTarget(PlacementList.DOCK, 2L), PlacementTarget(PlacementList.FAVORITES, 2L)).forEach { target ->
            // Given the resolved list is empty
            val fixture = Fixture(target, existingItems = 0)

            // When adding a folder
            fixture.useCase(target.list, PlacedItem.FolderItem(folder))

            // Then the folder is placed at position 0 of the resolved target
            verify(fixture.placementRepository).placeFolder(target, folder.id, 0)
        }
    }

    @Test
    fun `nothing is written when there is no active facet`() = runTest {
        // Given no active facet to resolve a list for
        val resolveTarget = mock(ResolveActivePlacementTargetUseCase::class.java)
        `when`(resolveTarget(PlacementList.DOCK)).thenReturn(null)
        val placementRepository = mock(PlacementRepository::class.java)

        // When adding an app
        AddToActiveListUseCase(resolveTarget, placementRepository, mock(ObservePlacedItemsUseCase::class.java), mock(FacetRepository::class.java))(PlacementList.DOCK, PlacedItem.SingleApp(app))

        // Then nothing is written
        org.mockito.Mockito.verifyNoInteractions(placementRepository)
    }

    @Test
    fun `the position counts folders as well as apps`() = runTest {
        // Given a list holding only folders, which an app-only count would read as empty
        val fixture = Fixture(PlacementTarget(PlacementList.DOCK, 1L), existingItems = 2)

        // When adding an app
        fixture.useCase(PlacementList.DOCK, PlacedItem.SingleApp(app))

        // Then it lands after both folders
        verify(fixture.placementRepository).addApp(PlacementTarget(PlacementList.DOCK, 1L), app, 2)
    }

    private suspend fun Fixture.facetIs(facet: Facet) = `when`(facetRepository.getById(target.facetId)).thenReturn(facet)

    private val facet = Facet(id = 1L, name = "Work", position = 0)

    @Test
    fun `a shown list has nothing to ask about`() = runTest {
        val fixture = Fixture(PlacementTarget(PlacementList.DOCK, 1L), existingItems = 2)
        fixture.facetIs(facet)

        assertNull(fixture.useCase.hiddenContent(PlacementList.DOCK))
    }

    @Test
    fun `a hidden list reports its apps and folders`() = runTest {
        val target = PlacementTarget(PlacementList.FAVORITES, 1L)
        val fixture = Fixture(target, existingItems = 0)
        fixture.facetIs(facet.copy(showAppList = false))
        `when`(fixture.observePlacedItems.shownItems(target)).thenReturn(flowOf(listOf(PlacedItem.SingleApp(app), PlacedItem.FolderItem(folder))))

        assertEquals(HiddenContent(apps = 1, folders = 1), fixture.useCase.hiddenContent(PlacementList.FAVORITES))
    }

    @Test
    fun `show puts the right part back`() = runTest {
        val dock = Fixture(PlacementTarget(PlacementList.DOCK, 1L), existingItems = 0)
        val favorites = Fixture(PlacementTarget(PlacementList.FAVORITES, 1L), existingItems = 0)

        dock.useCase.show(PlacementList.DOCK)
        favorites.useCase.show(PlacementList.FAVORITES)

        verify(dock.facetRepository).setShowDock(1L, true)
        verify(favorites.facetRepository).setShowAppList(1L, true)
    }
}
