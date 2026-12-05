package com.facetlauncher.app.ui.home.clock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.facetlauncher.app.R
import com.facetlauncher.app.data.WaterState
import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** What the activity items show; `null` is "not shown" (switched off, or its access is missing). */
@Immutable
data class HomeExtraAccessories(
    val steps: Int? = null,
    val screenTimeMinutes: Int? = null,
    val unlocks: Int? = null,
    val water: WaterState? = null,
)

/** "842", "6.2k", "12k": under a thousand as is, then thousands with one decimal below ten thousand. */
fun stepsText(steps: Int, locale: Locale = Locale.getDefault()): String = when {
    steps < 1_000 -> String.format(locale, "%d", steps)
    steps < 10_000 -> String.format(locale, "%.1fk", steps / 1_000f)
    else -> String.format(locale, "%dk", steps / 1_000)
}

/** The activity items in row order, with their text and spoken description built from [values]. [onWaterClick] adds a glass. */
@Composable
fun rememberClockExtraAccessories(values: HomeExtraAccessories, onWaterClick: () -> Unit): ImmutableList<ClockExtraAccessory> {
    val locale = Locale.getDefault()
    val currentWaterClick by rememberUpdatedState(onWaterClick)
    val steps = values.steps?.let {
        ClockExtraAccessory(
            ClockExtraKind.STEPS, stepsText(it, locale),
            pluralStringResource(R.plurals.accessory_steps_description, it, it),
        )
    }
    val screenTime = values.screenTimeMinutes?.let { minutes ->
        val hours = minutes / 60
        val rest = minutes % 60
        val text = if (hours > 0) stringResource(R.string.accessory_duration_hours_minutes, hours, rest) else stringResource(R.string.accessory_duration_minutes, rest)
        ClockExtraAccessory(ClockExtraKind.SCREEN_TIME, text, stringResource(R.string.accessory_screen_time_description, text))
    }
    val unlocks = values.unlocks?.let {
        ClockExtraAccessory(ClockExtraKind.UNLOCKS, String.format(locale, "%d", it), pluralStringResource(R.plurals.accessory_unlocks_description, it, it))
    }
    val water = values.water?.let { state ->
        val text = stringResource(R.string.accessory_water_text, state.glasses, state.goal)
        ClockExtraAccessory(
            ClockExtraKind.WATER, text, stringResource(R.string.accessory_water_description, state.glasses, state.goal),
            onClick = { currentWaterClick() },
        )
    }
    return remember(steps, screenTime, unlocks, water) { listOfNotNull(steps, screenTime, unlocks, water).toImmutableList() }
}
