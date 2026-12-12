package com.facetlauncher.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.GroupSource
import com.facetlauncher.app.data.model.StarterGroup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DrawerGroupRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
    private val repository = DrawerGroupRepository(database)

    @After
    fun tearDown() = database.close()

    @Test
    fun `seeding makes the starter groups once`() = runTest {
        // When seeded twice
        repository.ensureSeeded()
        repository.ensureSeeded()

        // Then there is one set of starters, in order, with their categories
        val groups = repository.groups.first()
        assertEquals(StarterGroup.entries.toList(), groups.map { it.starter })
        assertEquals(setOf(AppCategory.GAMES, AppCategory.MEDIA, AppCategory.PHOTOS, AppCategory.NEWS, AppCategory.BOOKS), groups[1].categories)
    }

    @Test
    fun `a new smart group takes its category from the group that had it`() = runTest {
        repository.ensureSeeded()

        val id = repository.addGroup("Media", "music", setOf(AppCategory.MEDIA))!!

        val groups = repository.groups.first()
        assertEquals(listOf(id), groups.filter { AppCategory.MEDIA in it.categories }.map { it.id })
    }

    @Test
    fun `a custom group can be added renamed re-iconed and reordered`() = runTest {
        repository.ensureSeeded()

        val id = repository.addGroup("  Kids  ", "heart", emptySet())!!
        repository.update(id, "Family", "home")
        val first = repository.groups.first().first().id
        repository.reorder(listOf(id))

        val groups = repository.groups.first()
        assertEquals(id, groups.first().id)
        assertEquals("Family", groups.first().name)
        assertEquals("home", groups.first().iconKey)
        assertFalse(groups.first().isSmart)
        assertEquals(first, groups[1].id)
    }

    @Test
    fun `reordering the groups on the bar leaves the others in place`() = runTest {
        // Given the starter groups, with only the first, third and fourth on the bar
        repository.ensureSeeded()
        val all = repository.groups.first().map { it.id }

        // When the fourth is moved to the front of those three
        repository.reorderShown(listOf(all[3], all[0], all[2]))

        // Then they swap among their own places and the rest stay put
        assertEquals(listOf(all[3], all[1], all[0], all[2]) + all.drop(4), repository.groups.first().map { it.id })
    }

    @Test
    fun `groups stop at the limit`() = runTest {
        repository.ensureSeeded()

        repeat(MAX_DRAWER_GROUPS - StarterGroup.entries.size) { assertNotNull(repository.addGroup("g$it", "star", emptySet())) }

        assertNull(repository.addGroup("one too many", "star", emptySet()))
    }

    @Test
    fun `a name is cut to the limit`() = runTest {
        repository.ensureSeeded()

        repository.addGroup("x".repeat(40), "star", emptySet())

        assertEquals(MAX_GROUP_NAME_LENGTH, repository.groups.first().last().name.length)
    }

    @Test
    fun `deleting a group drops its apps choices and keeps the others`() = runTest {
        repository.ensureSeeded()
        val groups = repository.groups.first()
        repository.assign("com.a", groups[0].id)
        repository.assign("com.b", groups[1].id)

        assertTrue(repository.delete(groups[0].id))

        assertEquals(setOf("com.b"), repository.assignments.first().keys)
        assertEquals(groups.size - 1, repository.groups.first().size)
    }

    @Test
    fun `the last group cannot be deleted`() = runTest {
        repository.replaceAll(listOf(com.facetlauncher.app.data.model.DrawerGroup(1, "Only", null, "star", emptySet())), emptyMap())
        val only = repository.groups.first().single()

        assertFalse(repository.delete(only.id))

        assertEquals(1, repository.groups.first().size)
    }

    @Test
    fun `assigning again replaces the choice and records who made it`() = runTest {
        repository.ensureSeeded()
        val (a, b) = repository.groups.first()

        repository.assign("com.a", a.id, GroupSource.SMART)
        repository.assign("com.a", b.id)

        val choice = repository.assignments.first().getValue("com.a")
        assertEquals(b.id, choice.groupId)
        assertEquals(GroupSource.USER, choice.source)
    }

    @Test
    fun `restoring replaces the groups and drops choices that point nowhere`() = runTest {
        repository.ensureSeeded()
        repository.assign("com.old", repository.groups.first().first().id)
        val restored = listOf(
            com.facetlauncher.app.data.model.DrawerGroup(0, "Work", null, "work", setOf(AppCategory.PRODUCTIVITY)),
            com.facetlauncher.app.data.model.DrawerGroup(1, "Fun", null, "play", emptySet()),
        )

        repository.replaceAll(restored, mapOf("com.new" to com.facetlauncher.app.domain.GroupAssignment(1, GroupSource.USER), "com.lost" to com.facetlauncher.app.domain.GroupAssignment(7, GroupSource.USER)))

        val groups = repository.groups.first()
        assertEquals(listOf("Work", "Fun"), groups.map { it.name })
        assertEquals(mapOf("com.new" to groups[1].id), repository.assignments.first().mapValues { it.value.groupId })
    }

    @Test
    fun `restoring an empty list brings the starters back`() = runTest {
        repository.replaceAll(emptyList(), emptyMap())

        assertEquals(StarterGroup.entries.size, repository.groups.first().size)
    }
}
