package com.facetlauncher.app.ui.home.clock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import com.facetlauncher.app.data.model.ClockFontOption
import com.facetlauncher.app.data.model.ClockTemplateId
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test

class AnalogAndFlipClockTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var now by mutableStateOf(LocalDateTime.of(2026, 10, 22, 10, 8))

    private fun show(id: ClockTemplateId) {
        composeRule.setContent {
            FacetLauncherTheme {
                ClockDisplay(
                    templateId = id,
                    fontOption = ClockFontOption.entries.first(),
                    now = now,
                    use24HourTime = true,
                    showMeridiem = false,
                    textColor = Color.White,
                    mutedTextColor = Color.Gray,
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun analogFacesAnnounceTheTimeSinceTheyShowNoDigits() {
        // Given an analog face at 10:08
        show(ClockTemplateId.ANALOG_BARS)

        // Then its description carries the time
        composeRule.onNodeWithContentDescription("10:08").assertExists()
    }

    @Test
    fun flipCardsShowTheHourAndMinuteAndFollowAMinuteChange() {
        // Given the flip cards at 10:08
        show(ClockTemplateId.FLIP_CARDS)
        composeRule.onAllNodesWithText("10").assertCountEquals(1)
        composeRule.onAllNodesWithText("08").assertCountEquals(1)

        // When the minute changes
        now = LocalDateTime.of(2026, 10, 22, 10, 9)

        // Then the minute card settles on the new value once the flip ends
        composeRule.waitUntil(timeoutMillis = 5_000) { composeRule.onAllNodesWithText("09").fetchSemanticsNodes().isNotEmpty() && composeRule.onAllNodesWithText("08").fetchSemanticsNodes().isEmpty() }
    }
}
