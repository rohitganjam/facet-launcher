package com.facetlauncher.app.ui.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.facetlauncher.app.data.model.AppCategory
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.domain.AppNotificationsState
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppMenuCategoryRowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = AppInfo(packageName = "com.example.chess", activityName = ".Main", label = "Chess", icon = null)

    private fun show(choice: CategoryChoice?) = composeRule.setContent {
        FacetLauncherTheme {
            AppMenuMainPage(
                app = app,
                notifications = AppNotificationsState(enabled = false),
                placementActions = persistentListOf(),
                onOpenApp = {}, onAppInfo = {}, onUninstall = {}, onOpenNotification = {},
                onDismissNotifications = { false }, onEnableNotificationAccess = {},
                categoryChoice = choice,
            )
        }
    }

    @Test
    fun `the menu has no category row outside the tabs dock`() {
        show(null)

        composeRule.onAllNodesWithTag("app_context_menu_category_row").assertCountEquals(0)
    }

    @Test
    fun `picking another category in the menu reports it`() {
        // Given an app in Other on the tabs dock
        var picked: AppCategory? = null
        show(CategoryChoice(AppCategory.OTHER) { picked = it })
        composeRule.onNodeWithTag("app_context_menu_category_row").assertIsDisplayed()

        // When Entertainment is chosen from the row
        composeRule.onNodeWithTag("app_context_menu_category_row").performClick()
        composeRule.onNodeWithText("Entertainment").performClick()

        // Then the choice is reported
        composeRule.waitForIdle()
        assertEquals(AppCategory.ENTERTAINMENT, picked)
    }
}
