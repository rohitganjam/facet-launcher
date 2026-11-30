package com.facetlauncher.app.domain

import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.PlacementRepository
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.data.model.PlacementTarget
import com.facetlauncher.app.data.model.vaultKey
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UnhideAppUseCaseTest {

    private fun app(name: String) = AppInfo(packageName = "com.example.$name", activityName = ".Main", label = name, icon = null)

    private val chat = app("chat")
    private val dock = PlacementTarget(PlacementList.DOCK, 1L)
    private val favorites = PlacementTarget(PlacementList.FAVORITES, 1L)
    private val hidden = mock(HiddenAppRepository::class.java)
    private val placements = mock(PlacementRepository::class.java)
    private val placed = mock(ObservePlacedItemsUseCase::class.java)

    private fun givenDock(shownOthers: Int) {
        val others = (1..shownOthers).map { PlacedItem.SingleApp(app("other$it")) }
        `when`(placed.items(dock)).thenReturn(flowOf(listOf(PlacedItem.SingleApp(chat)) + others))
        `when`(placed.shownItems(dock)).thenReturn(flowOf(others))
        `when`(placed.items(favorites)).thenReturn(flowOf(emptyList()))
    }

    @Test
    fun `with room in the dock the app keeps its place`() = runTest {
        // Given a dock holding four apps besides the hidden one
        givenDock(shownOthers = 4)

        // When unhiding
        UnhideAppUseCase(hidden, placements, placed)(1L, chat.vaultKey)

        // Then its placement is untouched
        verifyNoInteractions(placements)
        verify(hidden).unhide(1L, chat.vaultKey)
    }

    @Test
    fun `with the dock filled up meanwhile the app is taken off it`() = runTest {
        // Given five apps added around the hidden one
        givenDock(shownOthers = 5)

        // When unhiding
        UnhideAppUseCase(hidden, placements, placed)(1L, chat.vaultKey)

        // Then the five stay and the app only leaves the dock
        verify(placements).removeApp(dock, chat)
        verify(hidden).unhide(1L, chat.vaultKey)
    }
}
