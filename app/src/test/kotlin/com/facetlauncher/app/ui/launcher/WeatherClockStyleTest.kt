package com.facetlauncher.app.ui.launcher

import com.facetlauncher.app.data.model.ClockWidgetConfig
import com.facetlauncher.app.ui.home.weather.WeatherUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherClockStyleTest {

    @Test
    fun `the weather sheet takes its time format from the facet's clock`() {
        // Given weather that carries no facet's format
        val weather = WeatherUiState()

        // When it is drawn for a 24-hour clock, then for a 12-hour one
        val formats = listOf(true, false).map { weather.inClockStyle(ClockWidgetConfig(use24HourTime = it)).use24HourTime }

        // Then each follows its clock
        assertEquals(listOf(true, false), formats)
    }
}
