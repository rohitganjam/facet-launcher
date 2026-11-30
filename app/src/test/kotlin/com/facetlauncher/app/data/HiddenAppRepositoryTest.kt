package com.facetlauncher.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.vaultKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HiddenAppRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
    private val facets = FacetRepository(database.facetDao(), database.clockStackItemDao())
    private val repository = HiddenAppRepository(database.hiddenAppDao())
    private val chat = vaultKey("com.example.chat", 0)
    private val maps = vaultKey("com.example.maps", 10)

    @After
    fun tearDown() = database.close()

    @Test
    fun `each facet hides its own apps`() = runTest {
        // Given two facets
        val work = facets.restoreFacet(Facet(name = "Work", position = 0))
        val home = facets.restoreFacet(Facet(name = "Home", position = 1))

        // When one hides two apps, one of them twice
        repository.hide(work, listOf(chat, maps, chat))

        // Then only that facet hides them
        assertEquals(setOf(chat, maps), repository.observe(work).first())
        assertEquals(emptySet<String>(), repository.observe(home).first())
    }

    @Test
    fun `unhiding and removing a profile drop only their own entries`() = runTest {
        // Given a facet hiding an app in each of two profiles
        val work = facets.restoreFacet(Facet(name = "Work", position = 0))
        repository.hide(work, listOf(chat, maps))

        // When the second profile is removed
        repository.removeByUserId(10)
        // Then the first profile's app stays hidden, until it is unhidden
        assertEquals(setOf(chat), repository.observe(work).first())
        repository.unhide(work, chat)
        assertEquals(emptyMap<Long, Set<String>>(), repository.observeAll().first())
    }

    @Test
    fun `deleting a facet deletes what it hid`() = runTest {
        // Given a facet hiding an app
        val work = facets.restoreFacet(Facet(name = "Work", position = 0))
        repository.hide(work, listOf(chat))

        // When the facet goes
        facets.deleteAllFacets()

        // Then nothing is left behind
        assertEquals(emptyMap<Long, Set<String>>(), repository.observeAll().first())
    }
}
