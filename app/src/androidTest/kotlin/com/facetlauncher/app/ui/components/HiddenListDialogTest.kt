package com.facetlauncher.app.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.PlacedItem
import com.facetlauncher.app.data.model.PlacementList
import com.facetlauncher.app.domain.HiddenAdd
import com.facetlauncher.app.domain.HiddenContent
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HiddenListDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val confirmed = mutableListOf<Boolean>()
    private var cancelled = 0

    private fun setContent(list: PlacementList, content: HiddenContent) {
        val item = PlacedItem.SingleApp(AppInfo("com.example.a", ".Main", "A", null))
        composeRule.setContent {
            FacetLauncherTheme {
                HiddenListDialog(HiddenAdd(list, item, content), onConfirm = { confirmed += it }, onCancel = { cancelled++ })
            }
        }
    }

    @Test
    fun `the message says what the hidden dock already holds`() {
        setContent(PlacementList.DOCK, HiddenContent(apps = 3, folders = 1))

        composeRule.onNodeWithText("The dock is hidden").assertExists()
        composeRule.onNodeWithText("already has 3 apps and 1 folder", substring = true).assertExists()
    }

    @Test
    fun `an empty hidden apps list says so`() {
        setContent(PlacementList.FAVORITES, HiddenContent(apps = 0, folders = 0))

        composeRule.onNodeWithText("apps list is empty", substring = true).assertExists()
    }

    @Test
    fun `each button answers with its own choice`() {
        setContent(PlacementList.DOCK, HiddenContent(apps = 4, folders = 0))

        composeRule.onNodeWithTag("hidden_part_show").performClick()
        composeRule.onNodeWithTag("hidden_part_keep_hidden").performClick()
        composeRule.onNodeWithTag("hidden_part_cancel").performClick()

        assertEquals(listOf(true, false), confirmed)
        assertEquals(1, cancelled)
    }
}
