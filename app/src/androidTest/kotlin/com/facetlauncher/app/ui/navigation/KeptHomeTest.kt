package com.facetlauncher.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val SUB_PAGE = "subPage"

class KeptHomeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController
    private var built = 0
    private var dropped = 0
    private var clicks = 0

    private fun setContent() {
        composeRule.setContent {
            navController = rememberNavController()
            val state = remember { KeptHomeState() }
            Box(Modifier.fillMaxSize().testTag("host")) {
                KeptHome(state, navController) {
                    DisposableEffect(Unit) {
                        built++
                        onDispose { dropped++ }
                    }
                    Box(Modifier.fillMaxSize().clickable { clicks++ }) { Text("Home") }
                }
                NavHost(navController, startDestination = FacetDestinations.HOME, modifier = Modifier.fillMaxSize()) {
                    composable(FacetDestinations.HOME) { HomePlaceholder(state) }
                    composable(FacetDestinations.SETTINGS) { Box(Modifier.fillMaxSize()) }
                    composable(SUB_PAGE) { Box(Modifier.fillMaxSize()) }
                }
            }
        }
    }

    private fun go(route: String) = composeRule.runOnIdle { navController.navigate(route) }

    private fun back() = composeRule.runOnIdle { navController.popBackStack() }

    @Test
    fun homeStaysBuiltAndUntouchableUnderAScreenThatRoseFromIt() {
        // Given Home
        setContent()
        composeRule.onNodeWithText("Home").assertIsDisplayed()

        // When Settings opens over it, and the screen is tapped
        go(FacetDestinations.SETTINGS)
        composeRule.onNodeWithText("Home").assertIsNotDisplayed()
        composeRule.onNodeWithTag("host").performTouchInput { click() }

        // Then Home got no tap, and going back shows the same one
        back()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(0, clicks)
            assertEquals(1, built)
            assertEquals(0, dropped)
        }
    }

    @Test
    fun homeStaysBuiltUnderAPageOpenedFromARisenScreen() {
        setContent()
        go(FacetDestinations.SETTINGS)
        go(SUB_PAGE)
        composeRule.waitForIdle()

        back()
        back()

        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, built) }
    }

    @Test
    fun homeIsDroppedUnderAScreenThatSlidInSideways() {
        setContent()

        go(SUB_PAGE)

        composeRule.waitUntil { dropped == 1 }
        back()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(2, built) }
    }
}
