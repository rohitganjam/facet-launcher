package com.facetlauncher.app.ui.settings

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.facetlauncher.app.data.DrawerGroupRepository
import com.facetlauncher.app.data.LaunchHistoryRepository
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.GroupSource
import com.facetlauncher.app.data.model.StarterGroup
import com.facetlauncher.app.domain.GetInstalledAppsUseCase
import com.facetlauncher.app.domain.SortAppsForPickerUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GroupAppPickerViewModelTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = Room.inMemoryDatabaseBuilder(context, FacetDatabase::class.java).allowMainThreadQueries().build()
    private val repository = DrawerGroupRepository(database)

    private fun app(pkg: String, label: String) = AppInfo(packageName = pkg, activityName = ".Main", label = label, icon = null)
    private val chat = app("com.whatsapp", "Chat")
    private val bank = app("com.example.bank", "Bank")
    private val chess = app("com.example.chess", "Chess")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    /** [before] runs once the groups exist but before the screen opens, so what it stores is there when the member list latches. */
    private suspend fun viewModel(starter: StarterGroup, before: suspend (Long) -> Unit = {}): Pair<GroupAppPickerViewModel, Long> {
        repository.ensureSeeded()
        val groupId = repository.getGroups().first { it.starter == starter }.id
        before(groupId)
        val installed = mock(GetInstalledAppsUseCase::class.java)
        `when`(installed.invoke()).thenReturn(listOf(chat, bank, chess))
        val history = mock(LaunchHistoryRepository::class.java)
        `when`(history.getLastUsedTimestamps()).thenReturn(emptyMap())
        val sort = SortAppsForPickerUseCase(history)
        val vm = GroupAppPickerViewModel(SavedStateHandle(mapOf("groupId" to groupId)), installed, repository, sort)
        vm.uiState.launchIn(MainScope())
        return vm to groupId
    }

    private fun waitFor(condition: () -> Boolean) {
        repeat(100) { if (!condition()) Thread.sleep(20) }
    }

    @Test
    fun `the group's own apps are listed first and the rest below`() = runTest {
        // Given WhatsApp placed in Social
        val (vm, _) = viewModel(StarterGroup.SOCIAL) { repository.assign("com.whatsapp", it, GroupSource.SMART) }

        // Then it is in the group section and the others are not
        val state = vm.uiState.first { it.selectedResults.isNotEmpty() }
        assertEquals(listOf("Chat"), state.selectedResults.map { it.label })
        assertEquals(setOf("Bank", "Chess"), state.otherResults.map { it.label }.toSet())
    }

    @Test
    fun `adding an app stores it as the user's own choice`() = runTest {
        // Given an app in the fallback group
        val (vm, socialId) = viewModel(StarterGroup.SOCIAL)
        vm.uiState.first { it.otherResults.isNotEmpty() }

        // When toggling it on
        vm.toggleApp(bank)

        // Then it is assigned here by the user
        waitFor { repository.run { kotlinx.coroutines.runBlocking { getAssignments() } }.containsKey("com.example.bank") }
        val assignment = repository.getAssignments().getValue("com.example.bank")
        assertEquals(socialId, assignment.groupId)
        assertEquals(GroupSource.USER, assignment.source)
    }

    @Test
    fun `removing an app sends it to the fallback group`() = runTest {
        // Given WhatsApp in Social
        val (vm, _) = viewModel(StarterGroup.SOCIAL) { repository.assign("com.whatsapp", it, GroupSource.SMART) }
        vm.uiState.first { it.groupAppComponents.isNotEmpty() }
        val otherId = repository.getGroups().first { it.starter == StarterGroup.OTHER }.id

        // When toggling it off
        vm.toggleApp(chat)

        // Then it is in Other
        waitFor { repository.run { kotlinx.coroutines.runBlocking { getAssignments() } }["com.whatsapp"]?.groupId == otherId }
        assertEquals(otherId, repository.getAssignments().getValue("com.whatsapp").groupId)
    }

    @Test
    fun `the fallback group cannot have apps removed from it`() = runTest {
        // Given the Other group, which holds every app with no choice
        val (vm, _) = viewModel(StarterGroup.OTHER)

        // Then removing is not offered, and toggling an app of it changes nothing
        val state = vm.uiState.first { it.selectedResults.isNotEmpty() }
        assertFalse(state.canRemove)
        vm.toggleApp(chat)
        Thread.sleep(200)
        assertTrue(repository.getAssignments().isEmpty())
    }

    @Test
    fun `a normal group allows removing`() = runTest {
        val (vm, _) = viewModel(StarterGroup.SOCIAL)
        assertTrue(vm.uiState.first { it.group != null }.canRemove)
    }

    @Test
    fun `the search query narrows both sections`() = runTest {
        // Given the picker open
        val (vm, _) = viewModel(StarterGroup.SOCIAL)
        vm.uiState.first { it.otherResults.size == 3 }

        // When searching for ch
        vm.onQueryChange("ch")

        // Then only Chat and Chess remain
        val state = vm.uiState.first { it.query == "ch" }
        assertEquals(setOf("Chat", "Chess"), (state.selectedResults + state.otherResults).map { it.label }.toSet())
    }

    @Test
    fun `an app toggled on stays in its section for the visit`() = runTest {
        // Given the picker open with Bank in the others
        val (vm, _) = viewModel(StarterGroup.SOCIAL)
        vm.uiState.first { it.otherResults.isNotEmpty() }

        // When adding Bank
        vm.toggleApp(bank)
        vm.uiState.first { it.groupAppComponents.any { key -> key.startsWith("com.example.bank") } }

        // Then it is still listed in the others section until the screen reopens
        assertTrue(vm.uiState.value.otherResults.any { it.label == "Bank" })
        assertTrue(vm.uiState.value.selectedResults.none { it.label == "Bank" })
    }
}
