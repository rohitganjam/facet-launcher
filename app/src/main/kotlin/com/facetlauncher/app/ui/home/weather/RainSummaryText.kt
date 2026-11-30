package com.facetlauncher.app.ui.home.weather

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.RainUnit
import com.facetlauncher.app.domain.RainIntensity
import com.facetlauncher.app.domain.RainSummary
import com.facetlauncher.app.domain.WeatherCondition
import java.time.format.DateTimeFormatter

@Composable
internal fun rainSummaryText(summary: RainSummary, timeFormat: DateTimeFormatter, unit: RainUnit): String? = when (summary) {
    RainSummary.NoData -> null
    RainSummary.Dry -> stringResource(R.string.weather_summary_dry)
    is RainSummary.RainNow -> {
        val name = intensityName(summary.intensity)
        val total = rainWithUnit(summary.totalMm, unit)
        if (summary.until != null) {
            stringResource(R.string.weather_summary_now_until, name, timeFormat.format(summary.until), total)
        } else {
            stringResource(R.string.weather_summary_now_continues, name, total)
        }
    }
    is RainSummary.RainLater -> {
        val name = intensityName(summary.intensity)
        val total = rainWithUnit(summary.totalMm, unit)
        if (summary.until != null) {
            stringResource(R.string.weather_summary_later, name, timeFormat.format(summary.from), timeFormat.format(summary.until), total)
        } else {
            stringResource(R.string.weather_summary_later_open, name, timeFormat.format(summary.from), total)
        }
    }
}

@Composable
internal fun intensityName(intensity: RainIntensity): String = conditionName(
    when (intensity) {
        RainIntensity.LIGHT -> WeatherCondition.LIGHT_RAIN
        RainIntensity.MODERATE -> WeatherCondition.RAIN
        RainIntensity.HEAVY -> WeatherCondition.HEAVY_RAIN
    },
)
