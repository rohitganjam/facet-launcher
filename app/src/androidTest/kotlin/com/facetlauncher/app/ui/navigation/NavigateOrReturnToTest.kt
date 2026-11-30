package com.facetlauncher.app.ui.navigation

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigateOrReturnToTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController

    private fun setContent() {
        composeRule.setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = "menu") {
                composable("menu") { Text("menu") }
                composable("first") { Text("first") }
                composable("second") { Text("second") }
            }
        }
        composeRule.waitForIdle()
    }

    private fun run(action: NavHostController.() -> Unit) {
        composeRule.runOnIdle { navController.action() }
        composeRule.waitForIdle()
    }

    private fun current() = composeRule.runOnIdle { navController.currentDestination?.route }

    @Test
    fun hoppingBetweenTwoLinkedScreensNeverStacksThem() {
        // Given the first of two linked screens, opened from a menu
        setContent()
        run { navigate("first") }

        // When its link and the link back are followed again and again
        repeat(3) {
            run { navigateOrReturnTo("second", "second") }
            assertEquals("second", current())
            run { navigateOrReturnTo("first", "first") }
            assertEquals("first", current())
        }

        // Then one Back is still all it takes to reach the menu
        run { popBackStack() }
        assertEquals("menu", current())
    }
}
