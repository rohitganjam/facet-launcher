package com.facetlauncher.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DrawerGroupDaoTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
    private val dao = database.drawerGroupDao()

    @After
    fun tearDown() = database.close()

    private suspend fun group(name: String, position: Int) = dao.insertGroup(DrawerGroupEntity(name = name, starterKey = null, iconKey = "star", position = position))

    @Test
    fun `groups come back in position order whatever the insert order`() = runTest {
        // Given groups inserted out of order
        group("Second", 1)
        group("First", 0)

        // Then they are read by position, by both the one-shot and the live query
        assertEquals(listOf("First", "Second"), dao.getGroups().map { it.name })
        assertEquals(listOf("First", "Second"), dao.observeGroups().first().map { it.name })
    }

    @Test
    fun `update changes the name and icon but not the position`() = runTest {
        // Given a group
        val id = group("Old", 3)

        // When updating it
        dao.update(id, "New", "heart")

        // Then the name and icon changed and the position did not
        val row = dao.getGroups().single()
        assertEquals(Triple("New", "heart", 3), Triple(row.name, row.iconKey, row.position))
    }

    @Test
    fun `setPosition moves one group`() = runTest {
        // Given two groups
        val a = group("A", 0)
        group("B", 1)

        // When moving A last
        dao.setPosition(a, 5)

        // Then B is first
        assertEquals(listOf("B", "A"), dao.getGroups().map { it.name })
    }

    @Test
    fun `inserting a category again replaces it instead of failing`() = runTest {
        // Given a group with a category
        val id = group("G", 0)
        dao.insertCategories(listOf(GroupCategoryEntity(id, "SOCIAL")))

        // When inserting the same category and another
        dao.insertCategories(listOf(GroupCategoryEntity(id, "SOCIAL"), GroupCategoryEntity(id, "NEWS")))

        // Then there are two rows
        assertEquals(setOf("SOCIAL", "NEWS"), dao.getCategories().map { it.category }.toSet())
        assertEquals(2, dao.getCategories().size)
    }

    @Test
    fun `deleteCategories clears one group's categories only`() = runTest {
        // Given two groups with a category each
        val a = group("A", 0)
        val b = group("B", 1)
        dao.insertCategories(listOf(GroupCategoryEntity(a, "SOCIAL"), GroupCategoryEntity(b, "NEWS")))

        // When clearing A's
        dao.deleteCategories(a)

        // Then B keeps its own
        assertEquals(listOf(b), dao.getCategories().map { it.groupId })
    }

    @Test
    fun `upserting an assignment moves the app to the new group`() = runTest {
        // Given an app in A
        val a = group("A", 0)
        val b = group("B", 1)
        dao.upsertAssignments(listOf(AppGroupAssignmentEntity("com.x", a, "SMART")))

        // When upserting it into B as a user choice
        dao.upsertAssignments(listOf(AppGroupAssignmentEntity("com.x", b, "USER")))

        // Then there is one row, in B, from the user
        assertEquals(listOf(AppGroupAssignmentEntity("com.x", b, "USER")), dao.observeAssignments().first())
    }

    @Test
    fun `deleting a group cascades to its categories and assignments`() = runTest {
        // Given a group with a category and an app
        val a = group("A", 0)
        val b = group("B", 1)
        dao.insertCategories(listOf(GroupCategoryEntity(a, "SOCIAL"), GroupCategoryEntity(b, "NEWS")))
        dao.upsertAssignments(listOf(AppGroupAssignmentEntity("com.x", a, "USER"), AppGroupAssignmentEntity("com.y", b, "USER")))

        // When deleting A
        dao.deleteGroup(a)

        // Then only B's rows remain
        assertEquals(listOf(b), dao.getGroups().map { it.id })
        assertEquals(listOf(b), dao.getCategories().map { it.groupId })
        assertEquals(listOf("com.y"), dao.getAssignments().map { it.packageName })
    }

    @Test
    fun `deleteAllGroups also empties assignments and deleteAllAssignments keeps groups`() = runTest {
        // Given a group and an app
        val a = group("A", 0)
        dao.upsertAssignments(listOf(AppGroupAssignmentEntity("com.x", a, "USER")))

        // When deleting every assignment
        dao.deleteAllAssignments()

        // Then the group stays
        assertEquals(1, dao.getGroups().size)

        // When deleting every group
        dao.upsertAssignments(listOf(AppGroupAssignmentEntity("com.x", a, "USER")))
        dao.deleteAllGroups()

        // Then everything is gone
        assertTrue(dao.getGroups().isEmpty() && dao.getAssignments().isEmpty())
    }
}
