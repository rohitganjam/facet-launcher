package com.facetlauncher.app.ui.home.clock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.facetlauncher.app.data.model.ClockAlignment
import com.facetlauncher.app.data.model.ClockFontOption
import com.facetlauncher.app.data.model.ClockTemplateId
import com.facetlauncher.app.ui.home.weather.WeatherIconKind
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import java.time.LocalDateTime
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ClockDisplayTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun everyTemplateRendersWithAlarmAndBatteryAccessories() {
        // Given each template id in turn, with both accessories present
        var templateId by mutableStateOf(ClockTemplateId.entries.first())
        composeRule.setContent {
            FacetLauncherTheme {
                ClockDisplay(
                    templateId = templateId,
                    fontOption = ClockFontOption.entries.first(),
                    now = LocalDateTime.of(2026, 10, 22, 9, 41),
                    use24HourTime = false,
                    showMeridiem = true,
                    textColor = Color.Black,
                    mutedTextColor = Color.Gray,
                    nextAlarmMillis = 1_800_000_000_000L,
                    batteryPercent = 80,
                    isCharging = true,
                    extraAccessories = persistentListOf(
                        ClockExtraAccessory(ClockExtraKind.STEPS, "6.2k", "6204 steps"),
                        ClockExtraAccessory(ClockExtraKind.WATER, "5/8", "5 of 8 glasses", onClick = {}),
                    ),
                )
            }
        }

        // When switching through all of them
        ClockTemplateId.entries.forEach { id ->
            templateId = id
            composeRule.waitForIdle()
        }

        // Then none crashes while rendering (a missing renderer or bad template wiring would throw)
    }

    private fun setHourTile(alignment: ClockAlignment) {
        composeRule.setContent {
            FacetLauncherTheme {
                ClockDisplay(
                    templateId = ClockTemplateId.HOUR_TILE,
                    fontOption = ClockFontOption.entries.first(),
                    now = LocalDateTime.of(2026, 10, 22, 9, 41),
                    use24HourTime = false,
                    showMeridiem = false,
                    textColor = Color.Black,
                    mutedTextColor = Color.Gray,
                    nextAlarmMillis = 1_800_000_000_000L,
                    batteryPercent = 80,
                    weather = ClockWeatherAccessory(WeatherIconKind.PARTLY_SUN, "21°C", "21°C, Partly cloudy", onClick = {}),
                    clockAlignment = alignment,
                )
            }
        }
        composeRule.waitForIdle()
    }

    /** How far the weather text starts from the left edge of the weather item: about an icon's width when the icon leads, none when it follows. */
    private fun weatherTextInset(): Float {
        val item = composeRule.onNodeWithContentDescription("21°C, Partly cloudy").fetchSemanticsNode().boundsInRoot
        val text = composeRule.onNodeWithTag("clock_weather_text", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return text.left - item.left
    }

    @Test
    fun hourTileAccessoriesPutTheIconBeforeTheTextWhenLeftAligned() {
        // Given the hour tile, left aligned
        setHourTile(ClockAlignment.LEFT)

        // Then the icon comes first, so the text starts after it
        assertTrue("text inset ${weatherTextInset()}", weatherTextInset() > 8f)
    }

    @Test
    fun hourTileAccessoriesPutTheIconBeforeTheTextWhenCentred() {
        // Given the hour tile, centred
        setHourTile(ClockAlignment.CENTER)

        // Then the icon still comes first
        assertTrue("text inset ${weatherTextInset()}", weatherTextInset() > 8f)
    }

    @Test
    fun hourTileAccessoriesPutTheIconAfterTheTextWhenRightAligned() {
        // Given the hour tile, right aligned
        setHourTile(ClockAlignment.RIGHT)

        // Then the text comes first and the icon is shifted to the right of it
        assertEquals(0f, weatherTextInset(), 1f)
    }

    @Test
    fun activityItemsShowAfterTheWeatherAndWaterTapsAddAGlass() {
        // Given a clock with weather and all four activity items
        var glasses = 0
        composeRule.setContent {
            FacetLauncherTheme {
                ClockDisplay(
                    templateId = ClockTemplateId.LIGHT_STACK,
                    fontOption = ClockFontOption.entries.first(),
                    now = LocalDateTime.of(2026, 10, 22, 9, 41),
                    use24HourTime = true,
                    showMeridiem = false,
                    textColor = Color.White,
                    mutedTextColor = Color.White,
                    extraAccessories = persistentListOf(
                        ClockExtraAccessory(ClockExtraKind.STEPS, "6.2k", "6204 steps"),
                        ClockExtraAccessory(ClockExtraKind.SCREEN_TIME, "2h 14m", "Screen time today, 2h 14m"),
                        ClockExtraAccessory(ClockExtraKind.UNLOCKS, "41", "41 unlocks"),
                        ClockExtraAccessory(ClockExtraKind.WATER, "5/8", "5 of 8 glasses", onClick = { glasses++ }),
                    ),
                )
            }
        }

        // Then each item is announced, and only the water one is tappable
        composeRule.onNodeWithContentDescription("6204 steps").assertExists().assertHasNoClickAction()
        composeRule.onNodeWithContentDescription("Screen time today, 2h 14m").assertExists()
        composeRule.onNodeWithContentDescription("41 unlocks").assertExists()

        // When tapping water
        composeRule.onNodeWithContentDescription("5 of 8 glasses").performClick()

        // Then it asks to add a glass
        assertEquals(1, glasses)
    }

    @Test
    fun everyTemplateShowsTheActivityItems() {
        // Given each template in turn, with the alarm, the battery and two activity items
        var templateId by mutableStateOf(ClockTemplateId.entries.first())
        composeRule.setContent {
            FacetLauncherTheme {
                ClockDisplay(
                    templateId = templateId,
                    fontOption = ClockFontOption.entries.first(),
                    now = LocalDateTime.of(2026, 10, 22, 9, 41),
                    use24HourTime = false,
                    showMeridiem = false,
                    textColor = Color.Black,
                    mutedTextColor = Color.Gray,
                    nextAlarmMillis = 1_800_000_000_000L,
                    batteryPercent = 80,
                    extraAccessories = persistentListOf(
                        ClockExtraAccessory(ClockExtraKind.STEPS, "6.2k", "6204 steps"),
                        ClockExtraAccessory(ClockExtraKind.WATER, "5/8", "5 of 8 glasses", onClick = {}),
                    ),
                )
            }
        }

        ClockTemplateId.entries.forEach { id ->
            // When showing the template
            templateId = id
            composeRule.waitForIdle()

            // Then both items are there
            composeRule.onNodeWithContentDescription("6204 steps").assertExists("${id.name} has no steps item")
            composeRule.onNodeWithContentDescription("5 of 8 glasses").assertExists("${id.name} has no water item")

            // And they read battery, steps, water: the same order everywhere
            val battery = composeRule.onNodeWithText("80%").fetchSemanticsNode().boundsInRoot
            val steps = composeRule.onNodeWithContentDescription("6204 steps").fetchSemanticsNode().boundsInRoot
            val water = composeRule.onNodeWithContentDescription("5 of 8 glasses").fetchSemanticsNode().boundsInRoot
            assertTrue("${id.name} order", battery.readsBefore(steps) && steps.readsBefore(water))
        }
    }

    /** Left to right on a line, a lower line after a higher one. */
    private fun Rect.readsBefore(other: Rect): Boolean = if (kotlin.math.abs(center.y - other.center.y) > height / 2) center.y < other.center.y else center.x < other.center.x
}
