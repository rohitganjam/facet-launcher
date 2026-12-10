package com.facetlauncher.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.facetlauncher.app.data.local.CategoryOverrideEntity
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.model.AppCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryOverrideRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
    private val repository = CategoryOverrideRepository(database.categoryOverrideDao())

    @After
    fun tearDown() = database.close()

    @Test
    fun `an app starts with no choice`() = runTest {
        assertEquals(emptyMap<String, AppCategory>(), repository.overrides.first())
    }

    @Test
    fun `choosing a category again replaces the earlier choice`() = runTest {
        // Given an app put in Entertainment
        repository.set("com.example.a", AppCategory.ENTERTAINMENT)

        // When it is moved to Tools
        repository.set("com.example.a", AppCategory.UTILITIES)

        // Then only the latest choice is kept
        assertEquals(mapOf("com.example.a" to AppCategory.UTILITIES), repository.overrides.first())
    }

    @Test
    fun `clearing a choice leaves the others`() = runTest {
        // Given two apps with a choice each
        repository.set("com.example.a", AppCategory.ENTERTAINMENT)
        repository.set("com.example.b", AppCategory.PRODUCTIVITY)

        // When one is cleared
        repository.clear("com.example.a")

        // Then only the other remains
        assertEquals(mapOf("com.example.b" to AppCategory.PRODUCTIVITY), repository.getAll())
    }

    @Test
    fun `a stored name this version does not know is ignored and not deleted`() = runTest {
        // Given a row from a newer build next to a known one
        database.categoryOverrideDao().upsert(CategoryOverrideEntity("com.example.future", "TELEPORTATION"))
        repository.set("com.example.a", AppCategory.SOCIAL)

        // Then only the known one is read
        assertEquals(mapOf("com.example.a" to AppCategory.SOCIAL), repository.getAll())

        // And the unknown row is still stored
        assertEquals(2, database.categoryOverrideDao().getAll().size)
    }

    @Test
    fun `replacing all swaps the whole set, as a restore does`() = runTest {
        // Given an existing choice
        repository.set("com.example.old", AppCategory.ENTERTAINMENT)

        // When a backup's set replaces it
        repository.replaceAll(mapOf("com.example.new" to AppCategory.SHOPPING))

        // Then only the backup's choice is left
        assertEquals(mapOf("com.example.new" to AppCategory.SHOPPING), repository.getAll())
    }
}
