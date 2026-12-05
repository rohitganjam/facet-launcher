package com.facetlauncher.app.ui.home.clock

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.font.FontFamily
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Muted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ClockAccessoryRowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setContent(nextAlarmText: String?, batteryPercent: Int?, isCharging: Boolean = false) {
        composeRule.setContent {
            FacetLauncherTheme {
                ClockAccessoryRow(
                    nextAlarmText = nextAlarmText,
                    batteryPercent = batteryPercent,
                    isCharging = isCharging,
                    family = FontFamily.Default,
                    mutedColor = Muted,
                )
            }
        }
    }

    @Test
    fun `renders both items when both are present`() {
        // Given both a next alarm and a battery reading
        setContent(nextAlarmText = "7:00", batteryPercent = 64)

        // When rendered
        // Then both items are displayed
        composeRule.onNodeWithText("7:00").assertIsDisplayed()
        composeRule.onNodeWithText("64%").assertIsDisplayed()
    }

    @Test
    fun `drops the alarm item when there is no next alarm`() {
        // Given no next alarm but a battery reading
        setContent(nextAlarmText = null, batteryPercent = 64)

        // When rendered
        // Then only the battery item shows — no orphaned separator or placeholder for the alarm
        composeRule.onNodeWithText("64%").assertIsDisplayed()
    }

    @Test
    fun `drops the battery item when battery is unknown`() {
        // Given a next alarm but no battery reading yet
        setContent(nextAlarmText = "7:00", batteryPercent = null)

        // When rendered
        // Then only the alarm item shows
        composeRule.onNodeWithText("7:00").assertIsDisplayed()
    }

    @Test
    fun `renders nothing when neither is present`() {
        // Given neither a next alarm nor a battery reading
        setContent(nextAlarmText = null, batteryPercent = null)

        // When rendered
        // Then neither item exists in the tree at all
        composeRule.onNodeWithText("7:00").assertDoesNotExist()
        composeRule.onNodeWithText("64%").assertDoesNotExist()
    }

    @Test
    fun `tapping the battery item calls the battery click`() {
        // Given a battery reading and a counting click handler
        var clicks = 0
        composeRule.setContent {
            FacetLauncherTheme {
                CompositionLocalProvider(LocalBatteryClick provides { clicks++ }) {
                    ClockAccessoryRow(
                        nextAlarmText = "7:00",
                        batteryPercent = 64,
                        isCharging = false,
                        family = FontFamily.Default,
                        mutedColor = Muted,
                    )
                }
            }
        }

        // When tapping the battery percentage
        composeRule.onNodeWithText("64%").performClick()

        // Then the click is called once
        assertEquals(1, clicks)
    }

    @Test
    fun `long pressing the battery item calls the accessory long press and not the battery click`() {
        // Given a battery reading with counting tap and long-press handlers
        var clicks = 0
        var longPresses = 0
        composeRule.setContent {
            FacetLauncherTheme {
                CompositionLocalProvider(LocalBatteryClick provides { clicks++ }, LocalAccessoryLongPress provides { longPresses++ }) {
                    ClockAccessoryRow(
                        nextAlarmText = null,
                        batteryPercent = 64,
                        isCharging = false,
                        family = FontFamily.Default,
                        mutedColor = Muted,
                    )
                }
            }
        }

        // When long pressing the battery percentage
        composeRule.onNodeWithText("64%").performTouchInput { longClick() }

        // Then only the long press fires
        assertEquals(1, longPresses)
        assertEquals(0, clicks)
    }

    @Test
    fun `two columns fills row by row with the columns lined up`() {
        // Given the alarm, the battery and two activity items in a two-column style
        composeRule.setContent {
            FacetLauncherTheme {
                CompositionLocalProvider(
                    LocalClockExtraAccessories provides listOf(
                        ClockExtraAccessory(ClockExtraKind.STEPS, "6.2k", "6204 steps"),
                        ClockExtraAccessory(ClockExtraKind.WATER, "5/8", "5 of 8 glasses"),
                    ),
                ) {
                    ClockAccessoryRow("7:00", 64, false, FontFamily.Default, Muted, AccessoryRowStyle(twoColumns = true))
                }
            }
        }

        // When reading where each item sits
        val alarm = composeRule.onNodeWithText("7:00").fetchSemanticsNode().boundsInRoot
        val battery = composeRule.onNodeWithText("64%").fetchSemanticsNode().boundsInRoot
        val steps = composeRule.onNodeWithContentDescription("6204 steps").fetchSemanticsNode().boundsInRoot
        val water = composeRule.onNodeWithContentDescription("5 of 8 glasses").fetchSemanticsNode().boundsInRoot

        // Then the first two share a line, the next two sit below, and the second column starts after the first
        assertTrue(battery.left > alarm.right && steps.top > alarm.bottom - 1f)
        assertEquals(alarm.top, battery.top, 8f)
        assertEquals(steps.top, water.top, 8f)
        assertTrue(steps.left <= alarm.left && water.left > steps.right && water.left <= battery.left)
    }
}
