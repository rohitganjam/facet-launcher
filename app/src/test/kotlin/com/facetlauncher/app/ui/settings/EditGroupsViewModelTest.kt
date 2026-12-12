package com.facetlauncher.app.ui.settings

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.MAX_DRAWER_GROUPS
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.GroupSource
import com.facetlauncher.app.data.model.StarterGroup
import com.facetlauncher.app.domain.DeleteGroupUseCase
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.PopulateGroupsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EditGroupsViewModelTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
    private val repository = DrawerGroupRepository(database)

    private fun app(pkg: String) = AppInfo(packageName = pkg, activityName = ".Main", label = pkg, icon = null)
    private val apps = listOf(app("com.whatsapp"), app("com.example.bank"), app("com.example.chess"), app("com.example.unknown"))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    private fun viewModel(): EditGroupsViewModel {
        val installed = mock(GetInstalledAppsUseCase::class.java)
        `when`(installed.observe()).thenReturn(flowOf(apps))
        return EditGroupsViewModel(repository, installed, PopulateGroupsUseCase(repository), DeleteGroupUseCase(repository)).also { it.uiState.launchIn(kotlinx.coroutines.MainScope()) }
    }

    /** The view model's writes run on Room's own thread, so a callback or row can land a moment after the call. */
    private fun waitFor(condition: () -> Boolean) {
        repeat(100) { if (!condition()) Thread.sleep(20) }
    }

    @Test
    fun `starter groups are shown with the count of apps in each`() = runTest {
        // Given the starter groups and apps nobody has placed yet
        val vm = viewModel()

        // Then every app sits in the fallback group and the rows follow the starters
        val state = vm.uiState.first { it.rows.size == StarterGroup.entries.size }
        assertEquals(StarterGroup.entries.toList(), state.rows.map { it.group.starter })
        assertEquals(apps.size, state.rows.last().appCount)
    }

    @Test
    fun `suggestions list the categories on the phone that no group has`() = runTest {
        // Given the Finance group is deleted
        val vm = viewModel()
        val finance = vm.uiState.first { it.rows.isNotEmpty() }.rows.first { it.group.starter == StarterGroup.FINANCE }
        vm.delete(finance.group.id)

        // Then Finance is suggested again, with the bank app counted
        val suggestion = vm.uiState.first { state -> state.suggestions.any { it.category == AppCategory.FINANCE } }.suggestions.first { it.category == AppCategory.FINANCE }
        assertEquals(1, suggestion.appCount)
    }

    @Test
    fun `adding a smart group links its category and reports its id`() = runTest {
        // Given a view model
        val vm = viewModel()
        vm.uiState.first { it.rows.isNotEmpty() }
        var added: Long? = null

        // When adding a smart group for Health
        vm.addSmartGroup(AppCategory.HEALTH, "Health") { added = it }

        // Then the group exists and holds the category
        val group = repository.groups.first { groups -> groups.any { it.categories == setOf(AppCategory.HEALTH) } }.last()
        waitFor { added != null }
        assertEquals(group.id, added)
    }

    @Test
    fun `adding stops at the group limit`() = runTest {
        // Given the maximum number of groups
        val vm = viewModel()
        vm.uiState.first { it.rows.isNotEmpty() }
        repeat(MAX_DRAWER_GROUPS - StarterGroup.entries.size) { repository.addGroup("G$it", "star", emptySet()) }
        var added: Long? = 0L

        // When adding one more
        vm.addCustomGroup("Extra", "star") { added = it }
        Thread.sleep(300)

        // Then it is refused and the screen cannot add
        assertEquals(0L, added)
        assertTrue(!vm.uiState.first { it.rows.size == MAX_DRAWER_GROUPS }.canAdd)
    }

    @Test
    fun `populate warns about the users own placements and moves nothing until confirmed`() = runTest {
        // Given the user put WhatsApp in Utilities
        val vm = viewModel()
        val groups = vm.uiState.first { it.rows.isNotEmpty() }.rows.map { it.group }
        val social = groups.first { it.starter == StarterGroup.SOCIAL }
        val utilities = groups.first { it.starter == StarterGroup.UTILITIES }
        repository.assign("com.whatsapp", utilities.id, GroupSource.USER)

        // When asking to populate Social
        vm.requestPopulate(social.id)

        // Then the warning counts that move, and nothing has moved yet
        val request = vm.uiState.first { it.pendingPopulate != null }.pendingPopulate!!
        assertEquals(1, request.userPlacedCount)
        assertEquals(utilities.id, repository.getAssignments().getValue("com.whatsapp").groupId)

        // When confirming
        vm.confirmPopulate()

        // Then WhatsApp is in Social and the warning is gone
        repository.assignments.first { it["com.whatsapp"]?.groupId == social.id }
        assertNull(vm.uiState.first { it.pendingPopulate == null }.pendingPopulate)
    }

    @Test
    fun `renaming and re-iconing a group is stored`() = runTest {
        // Given a view model
        val vm = viewModel()
        val kids = repository.addGroup("Kids", "star", emptySet())!!

        // When updating it
        vm.update(kids, "Family", "home")

        // Then the row shows the new name and icon
        val row = vm.uiState.first { state -> state.rows.any { it.group.name == "Family" } }.rows.first { it.group.id == kids }
        assertEquals("home", row.group.iconKey)
    }

    @Test
    fun `reordering stores the new order`() = runTest {
        // Given the starters
        val vm = viewModel()
        val ids = vm.uiState.first { it.rows.isNotEmpty() }.rows.map { it.group.id }

        // When moving the last group first
        vm.reorder(listOf(ids.last()) + ids.dropLast(1))

        // Then the rows follow
        val reordered = vm.uiState.first { it.rows.first().group.id == ids.last() }.rows.map { it.group.id }
        assertEquals(listOf(ids.last()) + ids.dropLast(1), reordered)
    }

    @Test
    fun `deleting a group moves its apps to where their category falls back`() = runTest {
        // Given WhatsApp placed in Social
        val vm = viewModel()
        val groups = vm.uiState.first { it.rows.isNotEmpty() }.rows.map { it.group }
        val social = groups.first { it.starter == StarterGroup.SOCIAL }
        repository.assign("com.whatsapp", social.id, GroupSource.SMART)
        val before = vm.uiState.first { state -> state.rows.first { it.group.id == social.id }.appCount == 1 }
        assertEquals(StarterGroup.OTHER, before.fallback?.starter)

        // When deleting Social
        vm.delete(social.id)

        // Then the row is gone and the chat app counts under Productivity, the fallback for communication
        val after = vm.uiState.first { state -> state.rows.none { it.group.id == social.id } }
        assertEquals(1, after.rows.first { it.group.starter == StarterGroup.PRODUCTIVITY }.appCount)
        assertEquals(apps.size - 1, after.rows.first { it.group.starter == StarterGroup.OTHER }.appCount)
    }

    @Test
    fun `a category a starter holds under another name is suggested`() = runTest {
        // Given the starters as seeded, with a chat app installed
        val vm = viewModel()

        // Then Communication can be split out of Social, while Finance, which has its own group, is not offered
        val suggestions = vm.uiState.first { it.suggestions.isNotEmpty() }.suggestions.map { it.category }
        assertTrue(AppCategory.COMMUNICATION in suggestions)
        assertTrue(AppCategory.FINANCE !in suggestions)
    }

    @Test
    fun `the last group cannot be deleted`() = runTest {
        // Given only one group left
        val vm = viewModel()
        val ids = vm.uiState.first { it.rows.isNotEmpty() }.rows.map { it.group.id }
        ids.dropLast(1).forEach { repository.delete(it) }

        // When deleting it
        vm.delete(ids.last())
        Thread.sleep(200)

        // Then it stays
        assertEquals(1, repository.getGroups().size)
    }

    @Test
    fun `a category with no apps on the phone and the Other category are never suggested`() = runTest {
        // Given every group deleted but one, so most categories are unlinked
        val vm = viewModel()
        val rows = vm.uiState.first { it.rows.isNotEmpty() }.rows
        rows.filter { it.group.starter != StarterGroup.OTHER }.forEach { repository.delete(it.group.id) }

        // Then only categories with apps are suggested, never Other, most apps first
        val suggestions = vm.uiState.first { it.rows.size == 1 }.suggestions
        assertTrue(suggestions.none { it.category == AppCategory.OTHER })
        assertTrue(suggestions.none { it.category == AppCategory.HEALTH })
        assertEquals(suggestions.map { it.appCount }.sortedDescending(), suggestions.map { it.appCount })
        assertTrue(suggestions.any { it.category == AppCategory.COMMUNICATION })
    }

    @Test
    fun `populate all leaves every smart group filled and reports nothing to move the second time`() = runTest {
        // Given apps that all start in the fallback group
        val vm = viewModel()
        vm.uiState.first { it.rows.isNotEmpty() }

        // When populating all, and confirming
        vm.requestPopulate(null)
        val first = vm.uiState.first { it.pendingPopulate != null }.pendingPopulate!!
        assertTrue(first.moveCount >= 2)
        assertEquals(0, first.userPlacedCount)
        vm.confirmPopulate()
        repository.assignments.first { it.containsKey("com.whatsapp") }
        Thread.sleep(200)

        // Then asking again has nothing to move
        vm.requestPopulate(null)
        assertEquals(0, vm.uiState.first { it.pendingPopulate != null }.pendingPopulate!!.moveCount)
    }

    @Test
    fun `dismissing populate moves nothing`() = runTest {
        // Given a pending populate
        val vm = viewModel()
        vm.uiState.first { it.rows.isNotEmpty() }
        vm.requestPopulate(null)
        vm.uiState.first { it.pendingPopulate != null }

        // When dismissing it
        vm.dismissPopulate()

        // Then the request is gone and no app was placed
        assertNull(vm.uiState.first { it.pendingPopulate == null }.pendingPopulate)
        assertTrue(repository.getAssignments().isEmpty())
    }

    @Test
    fun `confirming with no request does nothing`() = runTest {
        val vm = viewModel()
        vm.uiState.first { it.rows.isNotEmpty() }
        vm.confirmPopulate()
        assertTrue(repository.getAssignments().isEmpty())
    }

    @Test
    fun `a custom group is added empty with the chosen icon`() = runTest {
        // Given a view model
        val vm = viewModel()
        vm.uiState.first { it.rows.isNotEmpty() }
        var added: Long? = null

        // When adding a custom group
        vm.addCustomGroup("Kids", "heart") { added = it }
        val row = vm.uiState.first { state -> state.rows.any { it.group.name == "Kids" } }.rows.first { it.group.name == "Kids" }

        // Then it has no categories, so it is custom, and holds no apps
        assertTrue(!row.group.isSmart)
        assertEquals("heart", row.group.iconKey)
        assertEquals(0, row.appCount)
    }

    @Test
    fun `deleting into a chosen group moves the apps there`() = runTest {
        // Given WhatsApp in Social and Utilities as the destination
        val vm = viewModel()
        val groups = vm.uiState.first { it.rows.isNotEmpty() }.rows.map { it.group }
        val social = groups.first { it.starter == StarterGroup.SOCIAL }
        val utilities = groups.first { it.starter == StarterGroup.UTILITIES }
        repository.assign("com.whatsapp", social.id, GroupSource.SMART)

        // When deleting Social into Utilities
        vm.delete(social.id, utilities.id)

        // Then WhatsApp is in Utilities as the user's choice
        repository.assignments.first { it["com.whatsapp"]?.groupId == utilities.id }
        assertEquals(GroupSource.USER, repository.getAssignments().getValue("com.whatsapp").source)
    }
}
