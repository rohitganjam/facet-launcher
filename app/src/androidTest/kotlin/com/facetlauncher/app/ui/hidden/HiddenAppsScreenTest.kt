package com.facetlauncher.app.ui.hidden

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HiddenAppsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val chat = AppInfo(packageName = "com.example.chat", activityName = ".Main", label = "Chat", icon = null)

    private fun show(state: HiddenAppsUiState, callbacks: HiddenAppsCallbacks) {
        composeRule.setContent { FacetLauncherTheme { HiddenAppsScreen(state, callbacks) } }
        composeRule.waitForIdle()
    }

    private val listed = HiddenAppsUiState(isLoading = false, facetName = "Work", apps = persistentListOf(chat))

    @Test
    fun tappingAHiddenAppOpensIt() {
        var opened: AppInfo? = null
        show(listed, HiddenAppsCallbacks(onAppClick = { opened = it }))

        composeRule.onNodeWithTag("hidden_apps_row_com.example.chat").performClick()

        assertEquals(chat, opened)
    }

    @Test
    fun theHeaderNamesTheFacetAndItsBackButtonCloses() {
        var closed = false
        show(listed, HiddenAppsCallbacks(onClose = { closed = true }))

        composeRule.onNodeWithText("Work").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(true, closed)
    }

    @Test
    fun theListSaysItsAppsAreHiddenFromThisFacetOnly() {
        show(listed, HiddenAppsCallbacks())

        composeRule.onNodeWithTag("hidden_apps_note").assertTextContains("hidden from Work only", substring = true)
    }

    @Test
    fun longPressingAHiddenAppOffersUnhide() {
        // Given the list
        var unhidden: AppInfo? = null
        show(listed, HiddenAppsCallbacks(onUnhide = { unhidden = it }))

        // When long-pressing the row and choosing Unhide
        composeRule.onNodeWithTag("hidden_apps_row_com.example.chat").performTouchInput { longClick() }
        composeRule.onNodeWithTag("hidden_apps_unhide").performClick()

        // Then that app is unhidden
        assertEquals(chat, unhidden)
    }

    @Test
    fun anEmptyListExplainsItselfAndOffersAddApps() {
        var added = false
        show(HiddenAppsUiState(isLoading = false, facetName = "Work"), HiddenAppsCallbacks(onAddApps = { added = true }))

        composeRule.onNodeWithTag("hidden_apps_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("hidden_apps_add").performClick()

        assertEquals(true, added)
    }
}
