package com.facetlauncher.app.ui.nativewidget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.data.WaterState
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ActivityNativeWidgetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val readings = ActivityWidgetState(steps = 6204, screenTimeMinutes = 154, unlocks = 37, water = WaterState(glasses = 5, goal = 8))

    private fun show(
        type: NativeWidgetType,
        size: DpSize = DpSize(148.dp, 148.dp),
        state: NativeWidgetState = NativeWidgetState(activity = readings),
        actions: NativeWidgetActions = NativeWidgetActions(),
    ) {
        composeRule.setContent { FacetLauncherTheme { NativeWidget(type, size, state, actions) } }
    }

    @Test
    fun stepsShowsTodaysCountAtEverySize() {
        // Given a Steps widget that grows from a tile to a wide card
        var size by mutableStateOf(DpSize(72.dp, 72.dp))
        composeRule.setContent { FacetLauncherTheme { NativeWidget(NativeWidgetType.STEPS, size, NativeWidgetState(activity = readings), NativeWidgetActions()) } }

        listOf(DpSize(72.dp, 72.dp), DpSize(148.dp, 148.dp), DpSize(292.dp, 148.dp)).forEach {
            // When it is this size
            size = it
            composeRule.waitForIdle()

            // Then the steps are announced
            composeRule.onNodeWithContentDescription("6204 steps").assertExists()
        }
    }

    @Test
    fun screenTimeShowsTodaysTotal() {
        show(NativeWidgetType.SCREEN_TIME)
        composeRule.onNodeWithContentDescription("Screen time", substring = true).assertExists()
    }

    @Test
    fun unlocksShowsTheCount() {
        show(NativeWidgetType.UNLOCKS)
        composeRule.onNodeWithContentDescription("37 unlocks").assertExists()
    }

    @Test
    fun aTapOnWaterAddsAGlass() {
        // Given a Water widget showing 5 of 8
        var added = 0
        show(NativeWidgetType.WATER, actions = NativeWidgetActions(onAddWater = { added += 1 }))

        // When tapping it
        composeRule.onNodeWithContentDescription("5 of 8 glasses", substring = true).performClick()

        // Then one glass is added once the double tap window has passed
        composeRule.waitUntil(timeoutMillis = 3_000) { added == 1 }
        assertEquals(1, added)
    }

    @Test
    fun stepsWithoutPermissionAsksForIt() {
        // Given no step reading because the permission is off
        var asked = 0
        show(
            NativeWidgetType.STEPS,
            state = NativeWidgetState(access = NativeWidgetAccess(stepsMissing = true)),
            actions = NativeWidgetActions(onRequestActivityAccess = { asked += 1 }),
        )

        // When tapping Allow
        composeRule.onNodeWithTag("activity_STEPS_prompt_allow").performClick()

        // Then the permission is requested
        assertEquals(1, asked)
    }

    @Test
    fun unlocksWithoutUsageAccessAsksForIt() {
        var asked = 0
        show(
            NativeWidgetType.UNLOCKS,
            state = NativeWidgetState(access = NativeWidgetAccess(usageMissing = true)),
            actions = NativeWidgetActions(onRequestUsageAccess = { asked += 1 }),
        )

        composeRule.onNodeWithTag("activity_UNLOCKS_prompt_allow").performClick()

        assertEquals(1, asked)
    }

    @Test
    fun pulseShowsTheFourCountsWhenSquareAndALegendWhenWide() {
        // Given a Pulse widget that grows from a 2 x 2 grid to a row
        var size by mutableStateOf(DpSize(148.dp, 148.dp))
        composeRule.setContent { FacetLauncherTheme { NativeWidget(NativeWidgetType.PULSE, size, NativeWidgetState(activity = readings), NativeWidgetActions()) } }

        // Then the square one has an icon and count for each of the four
        listOf("STEPS", "SCREEN_TIME", "UNLOCKS", "WATER").forEach { kind -> composeRule.onNodeWithTag("pulse_$kind", useUnmergedTree = true).assertExists() }

        // When it is wide
        size = DpSize(296.dp, 148.dp)
        composeRule.waitForIdle()

        // Then the rings have a legend beside them
        composeRule.onNodeWithTag("pulse_legend", useUnmergedTree = true).assertExists()
    }

    @Test
    fun pulseKeepsTheCountsBelowTheRingsWhenTooNarrowForALegend() {
        // Given a Pulse widget tall enough for the large layout but only 227dp wide
        show(NativeWidgetType.PULSE, size = DpSize(227.dp, 168.dp))

        // Then the counts sit below the rings and there is no legend to overflow
        composeRule.onNodeWithTag("pulse_legend", useUnmergedTree = true).assertDoesNotExist()
        listOf("STEPS", "SCREEN_TIME", "UNLOCKS", "WATER").forEach { kind -> composeRule.onNodeWithTag("pulse_$kind", useUnmergedTree = true).assertExists() }
    }

    @Test
    fun aDoubleTapOnWaterTakesAGlassBack() {
        // Given a Water widget showing 5 of 8
        var added = 0
        var removed = 0
        show(NativeWidgetType.WATER, actions = NativeWidgetActions(onAddWater = { added += 1 }, onRemoveWater = { removed += 1 }))

        // When double tapping it
        composeRule.onNodeWithContentDescription("5 of 8 glasses", substring = true).performTouchInput { doubleClick() }
        composeRule.waitForIdle()

        // Then a glass is taken back and none added
        assertEquals(1, removed)
        assertEquals(0, added)
    }

    @Test
    fun aTapOnStepsOpensTheStepsSheet() {
        // Given a Steps widget with steps counted by hour
        show(NativeWidgetType.STEPS, state = NativeWidgetState(activity = readings.copy(stepsByHour = hourly(300))))

        // When tapping it
        composeRule.onNodeWithContentDescription("6204 steps").performClick()

        // Then the sheet shows today's count and the goal stats
        composeRule.onNodeWithTag("activity_sheet_STEPS").assertExists()
        composeRule.onNodeWithTag("steps_sheet_count").assertExists()
        composeRule.onNodeWithText("Goal").assertExists()
        composeRule.onNodeWithText("Most active hour").assertExists()
    }

    @Test
    fun aTapOnUnlocksOpensTheUnlocksSheet() {
        // Given an Unlocks widget with unlocks counted by hour
        show(NativeWidgetType.UNLOCKS, state = NativeWidgetState(activity = readings.copy(unlocksByHour = hourly(2), firstUnlockMillis = 1_700_000_000_000L, lastUnlockMillis = 1_700_040_000_000L)))

        // When tapping it
        composeRule.onNodeWithContentDescription("37 unlocks").performClick()

        // Then the sheet shows the first and last unlock
        composeRule.onNodeWithTag("activity_sheet_UNLOCKS").assertExists()
        composeRule.onNodeWithText("First unlock").assertExists()
        composeRule.onNodeWithText("Last unlock").assertExists()
    }

    @Test
    fun aTapOnPulseOpensTodaysSheetWithWellbeingLink() {
        // Given a Pulse widget
        show(NativeWidgetType.PULSE, state = NativeWidgetState(activity = readings.copy(stepsByHour = hourly(200), screenMinutesByHour = hourly(5), unlocksByHour = hourly(1))))

        // When tapping it
        composeRule.onNodeWithTag("activity_widget_PULSE").performClick()

        // Then Today's sheet opens with the link to Digital Wellbeing
        composeRule.onNodeWithTag("activity_sheet_PULSE").assertExists()
        composeRule.onNodeWithText("Today").assertExists()
        composeRule.onNodeWithTag("today_open_wellbeing").assertExists()
    }

    @Test
    fun todaysSheetAddsAndRemovesAGlassOfWater() {
        // Given Pulse with its Today sheet open on 5 of 8 glasses
        var added = 0
        var removed = 0
        show(NativeWidgetType.PULSE, actions = NativeWidgetActions(onAddWater = { added += 1 }, onRemoveWater = { removed += 1 }))
        composeRule.onNodeWithTag("activity_widget_PULSE").performClick()

        // When pressing plus then minus
        composeRule.onNodeWithTag("today_water_plus").performClick()
        composeRule.onNodeWithTag("today_water_minus").performClick()

        // Then a glass was added and one taken back
        assertEquals(1, added)
        assertEquals(1, removed)
    }

    @Test
    fun aWaterGoalTooBigForTheWidgetShowsThePlusInsteadOfDroplets() {
        // Given the narrowest large Water widget with a 30 glass goal, more droplets than fit even wrapped
        val state = NativeWidgetState(activity = readings.copy(water = WaterState(glasses = 5, goal = 30)))

        // When it is shown
        show(NativeWidgetType.WATER, size = DpSize(220.dp, 140.dp), state = state)

        // Then the count shows as 5/30 with the plus rather than a line of droplets
        composeRule.onNodeWithText("5/30").assertExists()
    }

    @Test
    fun todaysSheetAsksForAccessItIsMissing() {
        // Given Pulse with no step or usage reading
        var steps = 0
        var usage = 0
        show(
            NativeWidgetType.PULSE,
            state = NativeWidgetState(access = NativeWidgetAccess(stepsMissing = true, usageMissing = true)),
            actions = NativeWidgetActions(onRequestActivityAccess = { steps += 1 }, onRequestUsageAccess = { usage += 1 }),
        )

        // When opening the sheet and tapping both Allow buttons
        composeRule.onNodeWithTag("activity_widget_PULSE").performClick()
        composeRule.onNodeWithTag("today_steps_prompt_allow").performClick()
        composeRule.onNodeWithTag("today_usage_prompt_allow").performClick()

        // Then each access is requested
        assertEquals(1, steps)
        assertEquals(1, usage)
    }

    private fun hourly(value: Int) = List(24) { value }.toImmutableList()
}
