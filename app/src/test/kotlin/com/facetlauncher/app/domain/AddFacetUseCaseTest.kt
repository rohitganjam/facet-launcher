package com.facetlauncher.app.domain

import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.FakeEntitlementRepository
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.FacetLayoutPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.mock
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class AddFacetUseCaseTest {

    private fun repository(count: Int): FacetRepository {
        val facets = MutableStateFlow(List(count) { Facet(id = it + 1L, name = "F$it", position = it) })
        return mock(FacetRepository::class.java).also {
            `when`(it.observeFacets()).thenReturn(facets)
            runBlocking { `when`(it.addFacet()).thenReturn(Facet(id = 99L, name = "New", position = count)) }
        }
    }

    private val applyDefaults = mock(ApplyFacetDefaultsUseCase::class.java)
    private val settings = mock(com.facetlauncher.app.data.SettingsRepository::class.java).also {
        `when`(it.settings).thenReturn(kotlinx.coroutines.flow.flowOf(com.facetlauncher.app.data.model.LauncherSettings()))
    }

    private fun useCase(repository: FacetRepository, pro: Boolean) =
        AddFacetUseCase(repository, FakeEntitlementRepository(pro), applyDefaults, settings)

    @Test
    fun `a free user adds a facet below three`() = runTest {
        val result = useCase(repository(2), pro = false)()

        assertTrue(result is AddFacetResult.Added)
    }

    @Test
    fun `a new facet is seeded from the launcher defaults`() = runTest {
        val result = useCase(repository(1), pro = false)()

        assertTrue(result is AddFacetResult.Added)
        verify(applyDefaults).applyAll(99L)
    }

    @Test
    fun `a free user at three is refused and nothing is added or seeded`() = runTest {
        val repository = repository(3)

        val result = useCase(repository, pro = false)()

        assertEquals(AddFacetResult.LimitReached, result)
        verify(repository, never()).addFacet()
        verify(applyDefaults, never()).applyAll(anyLong())
    }

    @Test
    fun `a pro user can go past three`() = runTest {
        assertTrue(useCase(repository(3), pro = true)() is AddFacetResult.Added)
    }

    @Test
    fun `a pro user at ten is refused`() = runTest {
        assertEquals(AddFacetResult.LimitReached, useCase(repository(10), pro = true)())
    }

    @Test
    fun `a free user who still has more than three after a refund cannot add`() = runTest {
        assertEquals(AddFacetResult.LimitReached, useCase(repository(7), pro = false)())
    }

    @Test
    fun `a chosen layout is applied after the launcher defaults`() = runTest {
        val repository = repository(1)

        useCase(repository, pro = false)(FacetLayoutPreset.GRID)

        val order = inOrder(applyDefaults, repository)
        order.verify(applyDefaults).applyAll(99L)
        order.verify(repository).applyLayout(99L, FacetLayoutPreset.GRID, com.facetlauncher.app.data.model.FacetNotifications())
    }
}
