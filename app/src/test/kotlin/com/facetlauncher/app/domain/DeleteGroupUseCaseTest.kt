package com.facetlauncher.app.domain

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.GroupSource
import com.facetlauncher.app.data.model.StarterGroup
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeleteGroupUseCaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
    private val repository = DrawerGroupRepository(database)
    private val useCase = DeleteGroupUseCase(repository)

    private fun app(pkg: String) = AppInfo(packageName = pkg, activityName = ".Main", label = pkg, icon = null)
    private val whatsapp = app("com.whatsapp")
    private val chess = app("com.example.game.chess")
    private val bank = app("com.example.bank")
    private val apps = listOf(whatsapp, chess, bank)

    @After
    fun tearDown() = database.close()

    private suspend fun group(starter: StarterGroup): DrawerGroup {
        repository.ensureSeeded()
        return repository.getGroups().first { it.starter == starter }
    }

    @Test
    fun `apps go to the chosen group as the user's own choice`() = runTest {
        // Given WhatsApp and chess in Entertainment
        val entertainment = group(StarterGroup.ENTERTAINMENT)
        val utilities = group(StarterGroup.UTILITIES)
        repository.assignAll(mapOf(whatsapp.packageName to entertainment.id, chess.packageName to entertainment.id), GroupSource.SMART)

        // When deleting Entertainment into Utilities
        val deleted = useCase(entertainment.id, apps, utilities.id)

        // Then both are in Utilities as user choices, and the group is gone
        assertTrue(deleted)
        val assignments = repository.getAssignments()
        listOf(whatsapp, chess).forEach {
            assertEquals(GroupAssignment(utilities.id, GroupSource.USER), assignments.getValue(it.packageName))
        }
        assertTrue(repository.getGroups().none { it.id == entertainment.id })
    }

    @Test
    fun `automatically sends each app to its smart group else the fallback`() = runTest {
        // Given a social app and a game both parked in Entertainment
        val entertainment = group(StarterGroup.ENTERTAINMENT)
        val social = group(StarterGroup.SOCIAL)
        val other = group(StarterGroup.OTHER)
        repository.assignAll(mapOf(whatsapp.packageName to entertainment.id, chess.packageName to entertainment.id), GroupSource.USER)

        // When deleting it automatically
        useCase(entertainment.id, apps, destination = null)

        // Then WhatsApp is in Social and the game, with no smart group left, in Other
        val assignments = repository.getAssignments()
        assertEquals(GroupAssignment(social.id, GroupSource.SMART), assignments.getValue(whatsapp.packageName))
        assertEquals(GroupAssignment(other.id, GroupSource.SMART), assignments.getValue(chess.packageName))
    }

    @Test
    fun `apps in other groups are left alone`() = runTest {
        // Given the bank in Finance and WhatsApp in Entertainment
        val entertainment = group(StarterGroup.ENTERTAINMENT)
        val finance = group(StarterGroup.FINANCE)
        repository.assign(bank.packageName, finance.id, GroupSource.USER)
        repository.assign(whatsapp.packageName, entertainment.id, GroupSource.USER)

        // When deleting Entertainment
        useCase(entertainment.id, apps)

        // Then the bank still sits in Finance as the user's choice
        assertEquals(GroupAssignment(finance.id, GroupSource.USER), repository.getAssignments().getValue(bank.packageName))
    }

    @Test
    fun `deleting the fallback group moves the apps that had no choice`() = runTest {
        // Given apps with no stored choice, which sit in Other
        val other = group(StarterGroup.OTHER)
        val utilities = group(StarterGroup.UTILITIES)

        // When deleting Other into Utilities
        useCase(other.id, apps, utilities.id)

        // Then every one of them is now explicitly in Utilities
        assertEquals(apps.map { it.packageName }.toSet(), repository.getAssignments().filterValues { it.groupId == utilities.id }.keys)
    }

    @Test
    fun `an unknown or deleted destination is treated as automatic`() = runTest {
        // Given WhatsApp in Entertainment
        val entertainment = group(StarterGroup.ENTERTAINMENT)
        val social = group(StarterGroup.SOCIAL)
        repository.assign(whatsapp.packageName, entertainment.id, GroupSource.USER)

        // When the destination is the group being deleted
        useCase(entertainment.id, apps, destination = entertainment.id)

        // Then it was placed automatically
        assertEquals(social.id, repository.getAssignments().getValue(whatsapp.packageName).groupId)
    }

    @Test
    fun `the last group is never deleted`() = runTest {
        // Given a single group
        val all = group(StarterGroup.SOCIAL).let { repository.getGroups() }
        all.dropLast(1).forEach { repository.delete(it.id) }
        val last = repository.getGroups().single()

        // When deleting it
        val deleted = useCase(last.id, apps)

        // Then nothing happens
        assertFalse(deleted)
        assertEquals(1, repository.getGroups().size)
        assertTrue(repository.getAssignments().isEmpty())
    }

    @Test
    fun `a group that does not exist changes nothing`() = runTest {
        group(StarterGroup.SOCIAL)
        assertFalse(useCase(9999L, apps))
        assertTrue(repository.getAssignments().isEmpty())
    }
}
