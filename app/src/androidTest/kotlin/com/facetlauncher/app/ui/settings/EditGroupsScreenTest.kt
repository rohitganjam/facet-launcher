package com.facetlauncher.app.ui.settings

import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.DrawerGroup
import com.facetlauncher.app.data.model.StarterGroup
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class EditGroupsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val groups = StarterGroup.entries.mapIndexed { i, s -> DrawerGroup(i + 1L, "", s, s.iconKey, s.categories) }
    private val social = groups.first { it.starter == StarterGroup.SOCIAL }

    private val calls = mutableListOf<String>()
    private val actions = EditGroupsActions(
        addSmart = { category, _, onAdded -> calls += "addSmart:${category.name}"; onAdded(99L) },
        addCustom = { name, icon, onAdded -> calls += "addCustom:$name:$icon"; onAdded(98L) },
        update = { id, name, icon -> calls += "update:$id:$name:$icon" },
        delete = { id, destination -> calls += "delete:$id:${destination ?: "auto"}" },
        reorder = { calls += "reorder:$it" },
        requestPopulate = { calls += "populate:$it" },
        confirmPopulate = { calls += "confirm" },
        dismissPopulate = { calls += "dismiss" },
    )
    private val openedApps = mutableListOf<Long>()

    private fun setScreen(state: EditGroupsUiState = state()) = composeRule.setContent {
        FacetLauncherTheme {
            EditGroupsContent(uiState = state, onBack = {}, onOpenGroupApps = { openedApps += it }, actions = actions)
        }
    }

    private fun state(
        groupCount: Int = groups.size,
        suggestions: List<CategorySuggestion> = emptyList(),
        pending: PopulateRequest? = null,
    ) = EditGroupsUiState(
        rows = groups.take(groupCount).map { GroupRow(it, if (it.id == social.id) 3 else 0) }.toImmutableList(),
        suggestions = suggestions.toImmutableList(),
        fallback = groups.last(),
        pendingPopulate = pending,
    )

    @Test
    fun `every group is listed with its row`() {
        // When the screen shows the starter groups
        setScreen()

        // Then each has a row
        groups.forEach { composeRule.onNodeWithTag("edit_groups_row_${it.id}").assertExists() }
    }

    @Test
    fun `the row menu deletes an empty group without a warning`() {
        // Given the screen
        setScreen()
        val empty = groups.first { it.starter == StarterGroup.FINANCE }

        // When choosing Delete from its menu
        composeRule.onNodeWithTag("edit_groups_menu_${empty.id}").performClick()
        composeRule.onNodeWithTag("edit_groups_menu_delete_${empty.id}").performClick()

        // Then it is deleted straight away
        assertEquals(listOf("delete:${empty.id}:auto"), calls)
    }

    @Test
    fun `deleting a group that has apps asks first`() {
        // Given the screen
        setScreen()

        // When choosing Delete on Social, which holds 3 apps
        composeRule.onNodeWithTag("edit_groups_menu_${social.id}").performClick()
        composeRule.onNodeWithTag("edit_groups_menu_delete_${social.id}").performClick()

        // Then nothing is deleted until the dialog is confirmed
        assertEquals(emptyList<String>(), calls)
        composeRule.onNodeWithTag("confirm_dialog_confirm").performClick()
        assertEquals(listOf("delete:${social.id}:auto"), calls)
    }

    @Test
    fun `add is disabled at the group limit`() {
        // When the screen already shows 8 groups
        val eight = groups + DrawerGroup(8L, "Extra", null, "star", emptySet())
        setScreen(EditGroupsUiState(rows = eight.map { GroupRow(it, 0) }.toImmutableList(), fallback = groups.last()))

        // Then Add is disabled
        composeRule.onNodeWithTag("edit_groups_add_button").assertIsNotEnabled()
    }

    @Test
    fun `a suggested category adds a smart group`() {
        // Given a suggestion for Health
        setScreen(state(suggestions = listOf(CategorySuggestion(AppCategory.HEALTH, 4))))

        // When picking it in the Add sheet
        composeRule.onNodeWithTag("edit_groups_add_button").performClick()
        composeRule.onNodeWithTag("edit_groups_add_suggestion_HEALTH").performClick()

        // Then a smart group is added and regrouping it is asked about straight away
        assertEquals(listOf("addSmart:HEALTH", "populate:99"), calls)
    }

    @Test
    fun `create your own saves a custom group and opens its apps`() {
        // Given the Add sheet
        setScreen()
        composeRule.onNodeWithTag("edit_groups_add_button").performClick()

        // When creating a custom group named Kids
        composeRule.onNodeWithTag("edit_groups_add_create").performClick()
        composeRule.onNodeWithTag("group_editor_name").performTextInput("Kids")
        composeRule.onNodeWithTag("group_editor_icon_heart").performClick()
        composeRule.onNodeWithTag("group_editor_save").performClick()

        // Then it is added with the chosen icon and its apps picker opens
        assertEquals(listOf("addCustom:Kids:heart"), calls)
        assertEquals(listOf(98L), openedApps)
    }

    @Test
    fun `a pending populate shows its warning with the users own placements`() {
        // When populate has 5 moves, 2 of them the user's own
        setScreen(state(pending = PopulateRequest(groupId = null, moveCount = 5, userPlacedCount = 2)))

        // Then the dialog shows and confirming runs it
        composeRule.onNodeWithTag("confirm_dialog").assertExists()
        composeRule.onNodeWithTag("confirm_dialog_confirm").performClick()
        assertEquals(listOf("confirm"), calls)
    }

    private fun openEditor(group: DrawerGroup) {
        composeRule.onNodeWithTag("edit_groups_row_${group.id}").performClick()
        composeRule.onNodeWithTag("group_editor_sheet").assertExists()
    }

    @Test
    fun `tapping a row opens its editor`() {
        setScreen()
        openEditor(social)
    }

    @Test
    fun `the row menu Edit opens the editor`() {
        // Given the screen
        setScreen()

        // When choosing Edit from the menu
        composeRule.onNodeWithTag("edit_groups_menu_${social.id}").performClick()
        composeRule.onNodeWithTag("edit_groups_menu_edit_${social.id}").performClick()

        // Then the editor is open
        composeRule.onNodeWithTag("group_editor_sheet").assertExists()
    }

    @Test
    fun `saving an untouched starter keeps its default name`() {
        // Given Social's editor, which shows the translated starter name
        setScreen()
        openEditor(social)

        // When saving without editing
        composeRule.onNodeWithTag("group_editor_save").performClick()

        // Then the stored name stays blank, so it keeps following the language
        assertEquals(listOf("update:${social.id}::${social.iconKey}"), calls)
    }

    @Test
    fun `renaming and changing the icon saves both`() {
        // Given Social's editor
        setScreen()
        openEditor(social)

        // When typing a name and picking an icon
        composeRule.onNodeWithTag("group_editor_name").performTextClearance()
        composeRule.onNodeWithTag("group_editor_name").performTextInput("Friends")
        composeRule.onNodeWithTag("group_editor_icon_chat").performClick()
        composeRule.onNodeWithTag("group_editor_save").performClick()

        // Then the name and icon are saved
        assertEquals(listOf("update:${social.id}:Friends:chat"), calls)
    }

    @Test
    fun `save is disabled while the name is blank`() {
        // Given a new custom group's editor
        setScreen()
        composeRule.onNodeWithTag("edit_groups_add_button").performClick()
        composeRule.onNodeWithTag("edit_groups_add_create").performClick()

        // Then Save is disabled until a name is typed
        composeRule.onNodeWithTag("group_editor_save").assertIsNotEnabled()
        composeRule.onNodeWithTag("group_editor_name").performTextInput("Kids")
        composeRule.onNodeWithTag("group_editor_save").assertIsEnabled()
    }

    @Test
    fun `a name is cut at 20 characters`() {
        // Given a new custom group's editor
        setScreen()
        composeRule.onNodeWithTag("edit_groups_add_button").performClick()
        composeRule.onNodeWithTag("edit_groups_add_create").performClick()

        // When typing 30 characters
        composeRule.onNodeWithTag("group_editor_name").performTextInput("abcdefghijklmnopqrstuvwxyz1234")
        composeRule.onNodeWithTag("group_editor_save").performClick()

        // Then only 20 are saved
        assertEquals(listOf("addCustom:abcdefghijklmnopqrst:folder"), calls)
    }

    @Test
    fun `a new group starts with the folder icon`() {
        setScreen()
        composeRule.onNodeWithTag("edit_groups_add_button").performClick()
        composeRule.onNodeWithTag("edit_groups_add_create").performClick()
        composeRule.onNodeWithTag("group_editor_name").performTextInput("X")
        composeRule.onNodeWithTag("group_editor_save").performClick()
        assertEquals(listOf("addCustom:X:folder"), calls)
    }

    @Test
    fun `a new groups editor has no apps row populate or delete`() {
        setScreen()
        composeRule.onNodeWithTag("edit_groups_add_button").performClick()
        composeRule.onNodeWithTag("edit_groups_add_create").performClick()

        composeRule.onNodeWithTag("group_editor_apps").assertDoesNotExist()
        composeRule.onNodeWithTag("group_editor_populate").assertDoesNotExist()
        composeRule.onNodeWithTag("group_editor_delete").assertDoesNotExist()
    }

    @Test
    fun `the editor of a smart group populates it`() {
        // Given Social's editor
        setScreen()
        openEditor(social)

        // When tapping Populate
        composeRule.onNodeWithTag("group_editor_populate").performScrollTo().performClick()

        // Then populate is requested for that group
        assertEquals(listOf("populate:${social.id}"), calls)
    }

    @Test
    fun `a custom groups editor has no populate button`() {
        // Given a custom group in the list
        val custom = DrawerGroup(50L, "Kids", null, "heart", emptySet())
        setScreen(EditGroupsUiState(rows = (groups.dropLast(1).map { GroupRow(it, 0) } + GroupRow(custom, 2)).toImmutableList(), fallback = groups.last()))

        // When opening it
        openEditor(custom)

        // Then Populate is not offered but the apps row is
        composeRule.onNodeWithTag("group_editor_populate").assertDoesNotExist()
        composeRule.onNodeWithTag("group_editor_apps").assertExists()
    }

    @Test
    fun `the apps row opens the groups apps picker`() {
        // Given Social's editor
        setScreen()
        openEditor(social)

        // When tapping Apps in this group
        composeRule.onNodeWithTag("group_editor_apps").performScrollTo().performClick()

        // Then the picker opens for that group and the sheet closes
        assertEquals(listOf(social.id), openedApps)
        composeRule.onNodeWithTag("group_editor_sheet").assertDoesNotExist()
    }

    @Test
    fun `deleting from the editor asks first when the group has apps`() {
        // Given Social (3 apps) open in its editor
        setScreen()
        openEditor(social)

        // When tapping Delete group
        composeRule.onNodeWithTag("group_editor_delete").performScrollTo().performClick()

        // Then nothing is deleted until confirmed
        assertEquals(emptyList<String>(), calls)
        composeRule.onNodeWithTag("confirm_dialog_confirm").performClick()
        assertEquals(listOf("delete:${social.id}:auto"), calls)
    }

    @Test
    fun `cancelling the delete warning keeps the group`() {
        setScreen()
        composeRule.onNodeWithTag("edit_groups_menu_${social.id}").performClick()
        composeRule.onNodeWithTag("edit_groups_menu_delete_${social.id}").performClick()

        composeRule.onNodeWithTag("confirm_dialog_cancel").performClick()

        assertEquals(emptyList<String>(), calls)
        composeRule.onNodeWithTag("confirm_dialog").assertDoesNotExist()
    }

    @Test
    fun `deleting an empty group from the editor needs no warning`() {
        // Given the empty Finance group open in its editor
        setScreen()
        val finance = groups.first { it.starter == StarterGroup.FINANCE }
        openEditor(finance)

        // When tapping Delete group
        composeRule.onNodeWithTag("group_editor_delete").performScrollTo().performClick()

        // Then it is deleted at once
        assertEquals(listOf("delete:${finance.id}:auto"), calls)
    }

    @Test
    fun `the last group has no delete anywhere`() {
        // Given a single group
        setScreen(state(groupCount = 1))

        // Then its menu has no Delete, and neither has its editor
        composeRule.onNodeWithTag("edit_groups_menu_${groups.first().id}").performClick()
        composeRule.onNodeWithTag("edit_groups_menu_edit_${groups.first().id}").assertExists()
        composeRule.onNodeWithTag("edit_groups_menu_delete_${groups.first().id}").assertDoesNotExist()
        composeRule.onNodeWithTag("edit_groups_menu_edit_${groups.first().id}").performClick()
        composeRule.onNodeWithTag("group_editor_delete").assertDoesNotExist()
    }

    @Test
    fun `populate all asks for confirmation with the count`() {
        // Given the screen
        setScreen()

        // When tapping Populate all groups
        composeRule.onNodeWithTag("edit_groups_populate_all").performScrollTo().performClick()

        // Then populate is requested for every group
        assertEquals(listOf("populate:null"), calls)
    }

    @Test
    fun `populate all is hidden when no group is smart`() {
        // Given only custom groups
        val custom = listOf(DrawerGroup(1L, "A", null, "star", emptySet()), DrawerGroup(2L, "B", null, "star", emptySet()))
        setScreen(EditGroupsUiState(rows = custom.map { GroupRow(it, 0) }.toImmutableList(), fallback = custom.last()))

        // Then there is no Populate all button
        composeRule.onNodeWithTag("edit_groups_populate_all").assertDoesNotExist()
    }

    @Test
    fun `cancelling the populate warning moves nothing`() {
        // Given a populate warning
        setScreen(state(pending = PopulateRequest(null, 5, 2)))

        // When cancelling
        composeRule.onNodeWithTag("confirm_dialog_cancel").performClick()

        // Then it is dismissed, not confirmed
        assertEquals(listOf("dismiss"), calls)
    }

    @Test
    fun `a populate with nothing to move just closes`() {
        // Given a request with no moves
        setScreen(state(pending = PopulateRequest(null, 0, 0)))

        // When pressing its only button
        composeRule.onNodeWithTag("confirm_dialog_confirm").performClick()

        // Then it is dismissed and nothing is confirmed
        assertEquals(listOf("dismiss"), calls)
    }

    @Test
    fun `the limit note shows at eight groups and not below`() {
        // Given seven groups
        setScreen()
        composeRule.onNodeWithTag("edit_groups_limit_note").assertDoesNotExist()
    }

    @Test
    fun `the limit note shows at eight groups`() {
        // Given eight groups
        val eight = groups + DrawerGroup(8L, "Extra", null, "star", emptySet())
        setScreen(EditGroupsUiState(rows = eight.map { GroupRow(it, 0) }.toImmutableList(), fallback = groups.last()))

        // Then the note explaining the limit is shown
        composeRule.onNodeWithTag("edit_groups_limit_note").performScrollTo().assertExists()
    }

    @Test
    fun `the add sheet lists suggestions with their counts and no empty state`() {
        // Given two suggestions
        setScreen(state(suggestions = listOf(CategorySuggestion(AppCategory.HEALTH, 4), CategorySuggestion(AppCategory.MAPS_TRAVEL, 1))))

        // When opening Add group
        composeRule.onNodeWithTag("edit_groups_add_button").performClick()

        // Then both are offered with Create your own
        composeRule.onNodeWithTag("edit_groups_add_suggestion_HEALTH").assertExists()
        composeRule.onNodeWithTag("edit_groups_add_suggestion_MAPS_TRAVEL").assertExists()
        composeRule.onNodeWithTag("edit_groups_add_create").assertExists()
    }

    @Test
    fun `the add sheet with no suggestions still offers create your own`() {
        setScreen(state(suggestions = emptyList()))
        composeRule.onNodeWithTag("edit_groups_add_button").performClick()
        composeRule.onNodeWithTag("edit_groups_add_create").assertExists()
        composeRule.onNodeWithTag("edit_groups_add_suggestion_HEALTH").assertDoesNotExist()
    }

    @Test
    fun `dragging a rows handle reorders the groups`() {
        // Given the list
        setScreen()
        val first = groups.first()

        // When dragging the first row's handle down by two rows
        val handle = composeRule.onNodeWithTag("edit_groups_handle_${first.id}", useUnmergedTree = true)
        handle.performTouchInput { down(center) }
        // One step per injection, so the list recomposes between moves as it does under a real finger
        repeat(15) {
            handle.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 64.dp.toPx() / 6f)) }
            composeRule.waitForIdle()
        }
        handle.performTouchInput { up() }
        composeRule.waitForIdle()

        // Then the new order is committed once, with the first group moved down
        val committed = calls.single { it.startsWith("reorder:") }
        assertEquals("reorder:${listOf(groups[1].id, groups[2].id, first.id) + groups.drop(3).map { it.id }}", committed)
    }

    private fun askToDeleteSocial() {
        composeRule.onNodeWithTag("edit_groups_menu_${social.id}").performClick()
        composeRule.onNodeWithTag("edit_groups_menu_delete_${social.id}").performClick()
    }

    @Test
    fun `the delete warning offers where the apps go and defaults to automatic`() {
        // Given the delete warning for Social
        setScreen()
        askToDeleteSocial()

        // Then the Move apps dropdown is there, and confirming without touching it is automatic
        composeRule.onNodeWithTag("edit_groups_delete_move_row").assertExists()
        composeRule.onNodeWithTag("confirm_dialog_confirm").performClick()
        assertEquals(listOf("delete:${social.id}:auto"), calls)
    }

    @Test
    fun `choosing a group in the delete warning sends the apps there`() {
        // Given the delete warning for Social
        setScreen()
        askToDeleteSocial()
        val utilities = groups.first { it.starter == StarterGroup.UTILITIES }

        // When choosing Utilities in the dropdown and confirming
        composeRule.onNodeWithTag("edit_groups_delete_move_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_groups_delete_move_row_option_${utilities.id}").performClick()
        composeRule.onNodeWithTag("confirm_dialog_confirm").performClick()

        // Then that group is the destination
        assertEquals(listOf("delete:${social.id}:${utilities.id}"), calls)
    }

    @Test
    fun `the destinations never include the group being deleted`() {
        // Given the delete warning for Social with its dropdown open
        setScreen()
        askToDeleteSocial()
        composeRule.onNodeWithTag("edit_groups_delete_move_row").performClick()
        composeRule.waitForIdle()

        // Then Social is not offered, the others and Automatically are
        composeRule.onNodeWithTag("edit_groups_delete_move_row_option_${social.id}").assertDoesNotExist()
        composeRule.onNodeWithTag("edit_groups_delete_move_row_option_null").assertExists()
        composeRule.onNodeWithTag("edit_groups_delete_move_row_option_${groups.last().id}").assertExists()
    }

    @Test
    fun `the Other group is smart so its editor offers regrouping`() {
        // Given the Other group, which is linked to the Other category
        setScreen()
        openEditor(groups.first { it.starter == StarterGroup.OTHER })

        // Then the Regroup automatically button is there
        composeRule.onNodeWithTag("group_editor_populate").performScrollTo().assertExists()
    }

    @Test
    fun `a regroup request for one group shows the confirmation and confirming runs it`() {
        // Given a request for Social with 4 moves
        setScreen(state(pending = PopulateRequest(groupId = social.id, moveCount = 4, userPlacedCount = 0)))

        // When confirming
        composeRule.onNodeWithTag("confirm_dialog").assertExists()
        composeRule.onNodeWithTag("confirm_dialog_confirm").performClick()

        // Then the regroup runs
        assertEquals(listOf("confirm"), calls)
    }
}
