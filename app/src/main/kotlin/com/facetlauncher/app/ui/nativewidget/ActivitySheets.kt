package com.facetlauncher.app.ui.nativewidget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.facetlauncher.app.data.WaterState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.ui.components.TextActionButton
import com.facetlauncher.app.ui.components.ThemedModalBottomSheet
import com.facetlauncher.app.ui.home.clock.ClockExtraKind
import com.facetlauncher.app.ui.home.clock.ExtraIcon
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** The sheet a tap on an activity widget opens: its day in detail. */
@Composable
internal fun ActivitySheet(
    type: NativeWidgetType,
    state: NativeWidgetState,
    actions: NativeWidgetActions,
    onOpenScreenTime: () -> Unit,
    onDismiss: () -> Unit,
) {
    ThemedModalBottomSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true) {
        ActivitySheetBody(type, state, actions, onOpenScreenTime)
    }
}

/** What the sheet shows, without the sheet around it. */
@Composable
internal fun ActivitySheetBody(
    type: NativeWidgetType,
    state: NativeWidgetState,
    actions: NativeWidgetActions,
    onOpenScreenTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 28.dp).testTag("activity_sheet_${type.name}"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (type) {
            NativeWidgetType.STEPS -> StepsDetail(state.activity)
            NativeWidgetType.UNLOCKS -> UnlocksDetail(state.activity)
            else -> TodayDetail(state, actions, onOpenScreenTime)
        }
    }
}

@Composable
private fun SheetTitle(kind: ClockExtraKind, title: String, color: Color = Accent) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ExtraIcon(kind, color, Modifier.size(18.dp).clearAndSetSemantics { })
        Text(title, style = MaterialTheme.typography.labelLarge, color = Muted)
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
        Text(value, style = MaterialTheme.typography.titleMedium, color = Ink)
    }
}

@Composable
private fun StepsDetail(activity: ActivityWidgetState) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val locale = Locale.getDefault()
        val steps = activity.steps ?: 0
        val goal = activity.stepsGoal
        val hours = activity.stepsByHour
        val format = NumberFormat.getIntegerInstance(locale)
        SheetTitle(ClockExtraKind.STEPS, stringResource(R.string.native_widget_steps), StepsColor)
        Text(format.format(steps), style = MaterialTheme.typography.displaySmall, color = Ink, modifier = Modifier.testTag("steps_sheet_count"))
        Text(
            stringResource(R.string.native_widget_steps_progress, (steps * 100L / goal).toInt(), distanceText(steps, locale)),
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
        )
        val barMax = niceCeil(hours.maxOrNull() ?: 0, 500, 1_000)
        val lineMax = niceCeil(maxOf(goal, steps), 1_000, 1_000)
        HourChart(
            bars = hours,
            barMax = barMax,
            barColor = StepsColor.copy(alpha = 0.35f),
            barLabels = persistentListOf(axisCount(barMax), axisCount(barMax / 2), "0"),
            description = stringResource(R.string.native_widget_steps_chart_description),
            line = hours.take(LocalTime.now().hour + 1).toImmutableList(),
            lineMax = lineMax,
            lineLabels = persistentListOf(axisCount(lineMax), axisCount(lineMax / 2), "0"),
            goalFraction = goal / lineMax.toFloat(),
            lineColor = StepsColor,
        )
        Row(Modifier.fillMaxWidth()) {
            Stat(stringResource(R.string.native_widget_stat_goal), format.format(goal), Modifier.weight(1f))
            val busiest = hours.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }
            Stat(stringResource(R.string.native_widget_stat_most_active), busiest?.let { hourText(it.index) } ?: DASH, Modifier.weight(1f))
        }
    }
}

@Composable
private fun UnlocksDetail(activity: ActivityWidgetState) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val hours = activity.unlocksByHour
        val max = niceCeil(hours.maxOrNull() ?: 0, 2, 6)
        SheetTitle(ClockExtraKind.UNLOCKS, stringResource(R.string.native_widget_unlocks))
        Text(
            activity.unlocks?.let { NumberFormat.getIntegerInstance().format(it) } ?: DASH,
            style = MaterialTheme.typography.displaySmall, color = Ink, modifier = Modifier.testTag("unlocks_sheet_count"),
        )
        HourChart(
            bars = hours,
            barMax = max,
            barColor = Accent,
            barLabels = persistentListOf(max.toString(), (max / 2).toString(), "0"),
            description = stringResource(R.string.native_widget_unlocks_chart_description),
        )
        UnlockTimes(activity)
    }
}

@Composable
private fun UnlockTimes(activity: ActivityWidgetState) {
    Row(Modifier.fillMaxWidth()) {
        Stat(stringResource(R.string.native_widget_stat_first_unlock), activity.firstUnlockMillis?.let(::clockText) ?: DASH, Modifier.weight(1f))
        Stat(stringResource(R.string.native_widget_stat_last_unlock), activity.lastUnlockMillis?.let(::clockText) ?: DASH, Modifier.weight(1f))
    }
}

@Composable
private fun TodayDetail(state: NativeWidgetState, actions: NativeWidgetActions, onOpenScreenTime: () -> Unit) {
    val activity = state.activity
    val format = NumberFormat.getIntegerInstance()
    Text(stringResource(R.string.native_widget_pulse_sheet_title), style = MaterialTheme.typography.titleLarge, color = Ink)
    if (activity.steps == null && state.access.stepsMissing) {
        AccessPrompt(stringResource(R.string.native_widget_steps_off), actions.onRequestActivityAccess, "today_steps_prompt")
    } else {
        TodayRow(ClockExtraKind.STEPS, stringResource(R.string.native_widget_steps), activity.steps?.let { stringResource(R.string.native_widget_legend_of, format.format(it), format.format(activity.stepsGoal)) } ?: DASH, StepsColor) {
            GoalBar((activity.steps ?: 0) / activity.stepsGoal.toFloat(), StepsColor)
        }
    }
    activity.water?.let { water ->
        WaterRow(water, actions)
    }
    if (activity.screenTimeMinutes == null && state.access.usageMissing) {
        AccessPrompt(stringResource(R.string.native_widget_usage_off), actions.onRequestUsageAccess, "today_usage_prompt")
    } else {
        ScreenTimeRow(activity, onOpenScreenTime)
        TodayRow(ClockExtraKind.UNLOCKS, stringResource(R.string.native_widget_unlocks), activity.unlocks?.let { format.format(it) } ?: DASH, Accent) {
            UnlockTimes(activity)
        }
    }
}

/** Water with a minus and a plus either side of the count, so a glass can be logged or taken back here. */
@Composable
private fun WaterRow(water: WaterState, actions: NativeWidgetActions) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SheetTitle(ClockExtraKind.WATER, stringResource(R.string.native_widget_water), WaterColor)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = actions.onRemoveWater, enabled = water.glasses > 0, modifier = Modifier.testTag("today_water_minus")) {
                Icon(Icons.Outlined.Remove, stringResource(R.string.native_widget_water_remove), tint = if (water.glasses > 0) Ink else Muted)
            }
            Text(stringResource(R.string.native_widget_legend_of, water.glasses, water.goal), style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.testTag("today_water_value"))
            IconButton(onClick = actions.onAddWater, modifier = Modifier.testTag("today_water_plus")) {
                Icon(Icons.Outlined.Add, stringResource(R.string.native_widget_water_add), tint = Ink)
            }
        }
        DropletRow(water.glasses, water.goal, dropSize = 20.dp)
    }
}

@Composable
private fun ScreenTimeRow(activity: ActivityWidgetState, onOpenScreenTime: () -> Unit) {
    val minutes = activity.screenTimeMinutes
    val hours = activity.screenMinutesByHour
    val max = niceCeil(hours.maxOrNull() ?: 0, 15, 30)
    val unit = stringResource(R.string.native_widget_minutes_axis)
    TodayRow(ClockExtraKind.SCREEN_TIME, stringResource(R.string.native_widget_screen_time), minutes?.let { durationText(it) } ?: DASH, Accent) {
        HourChart(
            bars = hours,
            barMax = max,
            barColor = Accent,
            barLabels = persistentListOf(String.format(Locale.getDefault(), unit, max), String.format(Locale.getDefault(), unit, max / 2), "0"),
            description = stringResource(R.string.native_widget_screen_time_chart_description),
            height = 90.dp,
        )
        TextActionButton(text = stringResource(R.string.native_widget_open_wellbeing), onClick = onOpenScreenTime, modifier = Modifier.testTag("today_open_wellbeing"))
    }
}

@Composable
private fun TodayRow(kind: ClockExtraKind, label: String, value: String, color: Color, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SheetTitle(kind, label, color)
            Text(value, style = MaterialTheme.typography.titleMedium, color = Ink)
        }
        content()
    }
}

@Composable
private fun GoalBar(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Hairline)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(color))
    }
}

private const val DASH = "–"

private val timeFormat: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault())

/** The clock time of [millis] in the phone's zone, in its locale's short style. */
internal fun clockText(millis: Long): String = timeFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** The start of [hour] as a clock time. */
internal fun hourText(hour: Int): String = timeFormat.format(LocalTime.of(hour.coerceIn(0, 23), 0))

private val MilesCountries = setOf("US", "GB", "LR", "MM")

/** A rough walking distance for [steps] (a fixed stride, so approximate): miles where the locale uses them, otherwise km. */
internal fun distanceText(steps: Int, locale: Locale): String {
    val metres = steps * STRIDE_METRES
    val miles = locale.country in MilesCountries
    val value = if (miles) metres / METRES_PER_MILE else metres / 1_000.0
    val number = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1; minimumFractionDigits = 1 }.format(value)
    return "≈ $number ${if (miles) "mi" else "km"}"
}

private const val STRIDE_METRES = 0.75
private const val METRES_PER_MILE = 1_609.344
