package com.facetlauncher.app.ui.settings

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.facetlauncher.app.data.model.DrawerSettingChange
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchSettingsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val changes = mutableListOf<DrawerSettingChange>()
    private var homeOpensSearch: Boolean? = null

    private fun setContent(settings: LauncherSettings) {
        composeRule.setContent {
            FacetLauncherTheme {
                SearchSettingsContent(settings = settings, onBack = {}, onChange = { changes += it }, onHomeOpensSearchChange = { homeOpensSearch = it })
            }
        }
    }

    @Test
    fun theSwitchesShowWhatIsSaved() {
        setContent(LauncherSettings(searchSettingsEnabled = true, homeOpensSearch = false))

        composeRule.onNodeWithTag("search_contacts_toggle").assertIsOff()
        composeRule.onNodeWithTag("search_settings_toggle").assertIsOn()
        composeRule.onNodeWithTag("search_hidden_apps_toggle").assertIsOff()
        composeRule.onNodeWithTag("search_home_opens_search_toggle").assertIsOff()
    }

    @Test
    fun flippingASwitchReportsTheChange() {
        setContent(LauncherSettings(searchSettingsEnabled = true, homeOpensSearch = false))

        composeRule.onNodeWithTag("search_settings_toggle").performClick()
        composeRule.onNodeWithTag("search_home_opens_search_toggle").performClick()
        composeRule.onNodeWithTag("search_hidden_apps_toggle").performClick()

        assertEquals(listOf(DrawerSettingChange.SearchSettings(false), DrawerSettingChange.SearchHiddenApps(true)), changes)
        assertEquals(true, homeOpensSearch)
    }
}
