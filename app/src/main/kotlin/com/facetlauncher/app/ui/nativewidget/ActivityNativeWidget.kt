package com.facetlauncher.app.ui.nativewidget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.content.Intent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.facetlauncher.app.R
import com.facetlauncher.app.data.WaterState
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.domain.WidgetTier
import com.facetlauncher.app.ui.home.clock.ClockExtraKind
import com.facetlauncher.app.ui.home.clock.ExtraIcon
import com.facetlauncher.app.ui.home.clock.stepsText
import com.facetlauncher.app.ui.settings.openUsageAccessSettings
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.Hairline
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import java.text.NumberFormat
import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** One number of the activity widgets: its icon, text, how far it is to the goal (`null` for none) and a line under it. */
private data class Metric(
    val kind: ClockExtraKind,
    /** `null` while there is no reading. */
    val value: String?,
    val label: String,
    val progress: Float?,
    val detail: String?,
    val description: String,
    /** A tap: add a glass, or open the detail sheet or Digital Wellbeing; `null` while there is nothing to open. */
    val onTap: (() -> Unit)?,
    /** A double tap: take a glass back. */
    val onDoubleTap: (() -> Unit)? = null,
    /** Asks for the access this is missing; set only while it has no reading for that reason. */
    val onAccess: (() -> Unit)? = null,
)

/** Steps, Screen time, Unlocks, Water or Pulse (all four) in the box it is given. */
@Composable
internal fun ActivityNativeWidget(
    type: NativeWidgetType,
    tier: WidgetTier,
    size: DpSize,
    state: NativeWidgetState,
    actions: NativeWidgetActions,
    modifier: Modifier = Modifier,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val openScreenTime = remember(context) { { context.openScreenTime() } }
    val metrics = activityMetrics(type, state, actions, { sheetOpen = true }, openScreenTime)
    Box(modifier = modifier.fillMaxSize().testTag("activity_widget_${type.name}"), contentAlignment = Alignment.Center) {
        when (type) {
            NativeWidgetType.PULSE -> PulseWidget(metrics, state.activity, tier, size) { sheetOpen = true }
            NativeWidgetType.WATER -> WaterWidget(metrics.first(), state.activity.water, tier)
            NativeWidgetType.SCREEN_TIME -> ScreenTimeWidget(metrics.first(), state.activity, tier)
            else -> SingleMetric(metrics.first(), tier, size)
        }
    }
    if (sheetOpen) ActivitySheet(type, state, actions, openScreenTime) { sheetOpen = false }
}

private const val WELLBEING_PACKAGE = "com.google.android.apps.wellbeing"

/** Digital Wellbeing's own screen where it is installed (it has no launcher icon on many phones), else the Usage access page. */
private fun Context.openScreenTime() {
    val wellbeing = listOfNotNull(
        packageManager.getLaunchIntentForPackage(WELLBEING_PACKAGE),
        Intent().setClassName(WELLBEING_PACKAGE, "$WELLBEING_PACKAGE.settings.TopLevelSettingsActivity"),
    )
    val launched = wellbeing.any { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
    if (!launched) openUsageAccessSettings()
}

@Composable
private fun activityMetrics(
    type: NativeWidgetType,
    state: NativeWidgetState,
    actions: NativeWidgetActions,
    openSheet: () -> Unit,
    openScreenTime: () -> Unit,
): ImmutableList<Metric> {
    val all = type == NativeWidgetType.PULSE
    return listOfNotNull(
        if (all || type == NativeWidgetType.STEPS) stepsMetric(state, actions, openSheet) else null,
        if (all || type == NativeWidgetType.SCREEN_TIME) screenTimeMetric(state, actions, openScreenTime) else null,
        if (all || type == NativeWidgetType.UNLOCKS) unlocksMetric(state, actions, openSheet) else null,
        if (all || type == NativeWidgetType.WATER) waterMetric(state, actions) else null,
    ).toImmutableList()
}

@Composable
private fun stepsMetric(state: NativeWidgetState, actions: NativeWidgetActions, openSheet: () -> Unit): Metric {
    val locale = Locale.getDefault()
    val steps = state.activity.steps
    val goal = state.activity.stepsGoal
    return Metric(
        kind = ClockExtraKind.STEPS,
        value = steps?.let { stepsText(it, locale) },
        label = stringResource(R.string.native_widget_steps),
        progress = steps?.let { (it.toFloat() / goal).coerceIn(0f, 1f) },
        detail = steps?.let { stringResource(R.string.native_widget_steps_goal_line, stepsText(goal, locale)) },
        description = steps?.let { pluralStringResource(R.plurals.accessory_steps_description, it, it) } ?: stringResource(R.string.native_widget_steps),
        onTap = if (steps != null) openSheet else null,
        onAccess = if (steps == null && state.access.stepsMissing) actions.onRequestActivityAccess else null,
    )
}

@Composable
internal fun durationText(minutes: Int): String =
    if (minutes >= 60) stringResource(R.string.accessory_duration_hours_minutes, minutes / 60, minutes % 60) else stringResource(R.string.accessory_duration_minutes, minutes)

@Composable
private fun screenTimeMetric(state: NativeWidgetState, actions: NativeWidgetActions, openScreenTime: () -> Unit): Metric {
    val minutes = state.activity.screenTimeMinutes
    val text = minutes?.let { durationText(it) }
    return Metric(
        kind = ClockExtraKind.SCREEN_TIME,
        value = text,
        label = stringResource(R.string.native_widget_screen_time),
        progress = null,
        detail = null,
        description = text?.let { stringResource(R.string.accessory_screen_time_description, it) } ?: stringResource(R.string.native_widget_screen_time),
        onTap = if (text != null) openScreenTime else null,
        onAccess = if (text == null && state.access.usageMissing) actions.onRequestUsageAccess else null,
    )
}

@Composable
private fun unlocksMetric(state: NativeWidgetState, actions: NativeWidgetActions, openSheet: () -> Unit): Metric {
    val unlocks = state.activity.unlocks
    return Metric(
        kind = ClockExtraKind.UNLOCKS,
        value = unlocks?.let { String.format(Locale.getDefault(), "%d", it) },
        label = stringResource(R.string.native_widget_unlocks),
        progress = null,
        detail = null,
        description = unlocks?.let { pluralStringResource(R.plurals.accessory_unlocks_description, it, it) } ?: stringResource(R.string.native_widget_unlocks),
        onTap = if (unlocks != null) openSheet else null,
        onAccess = if (unlocks == null && state.access.usageMissing) actions.onRequestUsageAccess else null,
    )
}

@Composable
private fun waterMetric(state: NativeWidgetState, actions: NativeWidgetActions): Metric {
    val water = state.activity.water
    return Metric(
        kind = ClockExtraKind.WATER,
        value = water?.let { stringResource(R.string.accessory_water_text, it.glasses, it.goal) },
        label = stringResource(R.string.native_widget_water),
        progress = water?.let { (it.glasses.toFloat() / it.goal).coerceIn(0f, 1f) },
        detail = water?.let { stringResource(R.string.native_widget_water_line) },
        description = water?.let { stringResource(R.string.accessory_water_description, it.glasses, it.goal) } ?: stringResource(R.string.native_widget_water),
        onTap = if (water != null) actions.onAddWater else null,
        onDoubleTap = if (water != null) actions.onRemoveWater else null,
    )
}

@Composable
private fun SingleMetric(metric: Metric, tier: WidgetTier, size: DpSize) {
    Box(
        modifier = Modifier.fillMaxSize().metricClick(metric),
        contentAlignment = Alignment.Center,
    ) {
        when {
            metric.onAccess != null -> AccessPrompt(stringResource(accessMessage(metric.kind)), metric.onAccess, "activity_${metric.kind.name}_prompt")
            tier == WidgetTier.SMALL -> SmallMetric(metric)
            tier == WidgetTier.MEDIUM -> MediumMetric(metric, size)
            else -> LargeMetric(metric, size)
        }
    }
}

private fun accessMessage(kind: ClockExtraKind): Int = when (kind) {
    ClockExtraKind.STEPS -> R.string.native_widget_steps_off
    else -> R.string.native_widget_usage_off
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.metricClick(metric: Metric): Modifier {
    val tap = metric.onTap
    val double = metric.onDoubleTap
    return semantics(mergeDescendants = true) {
        contentDescription = metric.description
        if (tap != null) role = Role.Button
    }.let {
        when {
            tap == null -> it
            double == null -> it.clickable(onClick = tap)
            else -> it.combinedClickable(onClick = tap, onDoubleClick = double)
        }
    }
}

@Composable
private fun SmallMetric(metric: Metric) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ExtraIcon(metric.kind, Accent, Modifier.size(22.dp).clearAndSetSemantics { })
        Text(metric.value ?: DASH, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

@Composable
private fun MediumMetric(metric: Metric, size: DpSize) {
    val ring = minOf(size.width, size.height) - 28.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
        MetricDial(metric, ring.coerceAtLeast(64.dp))
        Text(metric.label, style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1)
    }
}

@Composable
private fun LargeMetric(metric: Metric, size: DpSize) {
    val ring = minOf(size.height, 160.dp) - 8.dp
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
        if (metric.progress != null) {
            MetricDial(metric, ring.coerceAtLeast(64.dp))
        } else {
            ExtraIcon(metric.kind, Accent, Modifier.size(40.dp).clearAndSetSemantics { })
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(metric.label, style = MaterialTheme.typography.labelMedium, color = Muted, maxLines = 1)
            Text(metric.value ?: DASH, style = MaterialTheme.typography.headlineMedium, color = Ink, maxLines = 1)
            metric.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1) }
        }
    }
}

/** The icon over the value, inside a ring that fills as the goal is reached; a metric with no goal gets a faint ring. */
@Composable
private fun MetricDial(metric: Metric, diameter: Dp, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(diameter), contentAlignment = Alignment.Center) {
        val progress = metric.progress
        val track = Hairline
        val fill = Accent
        if (progress != null) Canvas(Modifier.fillMaxSize()) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
            if (progress > 0f) {
                drawArc(fill, -90f, 360f * progress, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ExtraIcon(metric.kind, Accent, Modifier.size(if (progress == null) 26.dp else 18.dp).clearAndSetSemantics { })
            Text(
                metric.value ?: DASH,
                style = if (progress == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                color = Ink, maxLines = 1, textAlign = TextAlign.Center,
            )
        }
    }
}

private const val DASH = "–"

/** The water widget: a glass that fills; the bigger it is, the more it adds (a plus, then one droplet per glass). */
@Composable
private fun WaterWidget(metric: Metric, water: WaterState?, tier: WidgetTier) {
    val fraction = metric.progress ?: 0f
    Box(Modifier.fillMaxSize().metricClick(metric), contentAlignment = Alignment.Center) {
        when (tier) {
            WidgetTier.SMALL -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                WaterGlass(fraction, Modifier.size(22.dp, 30.dp))
                Text(metric.value ?: DASH, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1)
            }
            WidgetTier.MEDIUM -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                WaterGlass(fraction, Modifier.size(46.dp, 62.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(metric.value ?: DASH, style = MaterialTheme.typography.headlineSmall, color = Ink, maxLines = 1)
                    PlusDot()
                }
            }
            WidgetTier.LARGE -> LargeWater(metric, water, fraction)
        }
    }
}

/** One droplet per glass, wrapped onto as many lines as the widget has room for; with too little room, the plus, as the medium layout has. */
@Composable
private fun LargeWater(metric: Metric, water: WaterState?, fraction: Float) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val room = maxWidth - WATER_MARGIN - WATER_GLASS_WIDTH - WATER_GAP
        val drops = water?.takeIf { (dropletBlockHeight(it.goal, WATER_DROP, room) ?: Dp.Infinity) + WATER_TEXT_HEIGHT <= maxHeight - WATER_MARGIN }
        Row(horizontalArrangement = Arrangement.spacedBy(WATER_GAP), verticalAlignment = Alignment.CenterVertically) {
            WaterGlass(fraction, Modifier.size(WATER_GLASS_WIDTH, 68.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (drops != null) stringResource(R.string.native_widget_legend_of, drops.glasses, drops.goal) else metric.value ?: DASH,
                    style = MaterialTheme.typography.headlineSmall, color = Ink, maxLines = 1,
                )
                if (drops != null) DropletRow(drops.glasses, drops.goal, dropSize = WATER_DROP, modifier = Modifier.widthIn(max = room)) else PlusDot()
            }
        }
    }
}

private val WATER_DROP = 16.dp
private val WATER_GLASS_WIDTH = 50.dp
private val WATER_GAP = 18.dp
private val WATER_MARGIN = 24.dp

/** The count line above the droplets and the gap under it. */
private val WATER_TEXT_HEIGHT = 38.dp

/** A round plus: the tap target's hint, drawn rather than clickable (the whole widget takes the tap). */
@Composable
private fun PlusDot() {
    Canvas(Modifier.size(30.dp).clearAndSetSemantics { }) {
        drawCircle(WaterColor)
        val arm = size.width * 0.22f
        val stroke = size.width * 0.09f
        drawLine(Color.White, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), stroke, StrokeCap.Round)
    }
}

/** The screen-time widget: today's total over its hour-by-hour strip. */
@Composable
private fun ScreenTimeWidget(metric: Metric, activity: ActivityWidgetState, tier: WidgetTier) {
    Box(Modifier.fillMaxSize().metricClick(metric), contentAlignment = Alignment.Center) {
        if (metric.onAccess != null) {
            AccessPrompt(stringResource(R.string.native_widget_usage_off), metric.onAccess, "activity_${metric.kind.name}_prompt")
            return@Box
        }
        val strip = activity.screenMinutesByHour
        val max = niceCeil(strip.maxOrNull() ?: 0, 15, 15)
        val small = tier == WidgetTier.SMALL
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            if (!small) Text(metric.label, style = MaterialTheme.typography.labelMedium, color = Muted, maxLines = 1)
            Text(metric.value ?: DASH, style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium, color = Ink, maxLines = 1)
            HourStrip(strip, max, Accent, metric.description, Modifier.fillMaxWidth().height(if (small) 18.dp else 40.dp))
            if (!small) HourLabels()
        }
    }
}

/** The Pulse widget: steps and water as two rings, then the day's other numbers; a tap opens the day's sheet. */
@Composable
private fun PulseWidget(metrics: ImmutableList<Metric>, activity: ActivityWidgetState, tier: WidgetTier, size: DpSize, onOpen: () -> Unit) {
    val description = metrics.joinToString(". ") { it.description }
    val outer = (activity.steps ?: 0) / activity.stepsGoal.toFloat()
    val inner = activity.water?.let { it.glasses / it.goal.toFloat() } ?: 0f
    Box(
        Modifier.fillMaxSize().semantics(mergeDescendants = true) { contentDescription = description; role = Role.Button }.clickable(onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        // The legend's longest line ("12,345 of 10,000") needs this much beside the rings; narrower than that, the counts go below them.
        if (tier == WidgetTier.LARGE && size.width >= PULSE_LEGEND_MIN_WIDTH) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                DualRings(outer, inner, StepsColor, WaterColor, (size.height - 24.dp).coerceIn(56.dp, 110.dp))
                PulseLegend(metrics, activity)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                DualRings(outer, inner, StepsColor, WaterColor, (minOf(size.width, size.height) * 0.46f).coerceAtLeast(48.dp))
                PulseCounts(metrics)
            }
        }
    }
}

private val PULSE_LEGEND_MIN_WIDTH = 280.dp

/** Icon and count pairs, two by two. */
@Composable
private fun PulseCounts(metrics: ImmutableList<Metric>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        metrics.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                pair.forEach { PulseCount(it, Modifier.widthIn(min = 52.dp)) }
            }
        }
    }
}

@Composable
private fun PulseCount(metric: Metric, modifier: Modifier = Modifier) {
    Row(modifier.testTag("pulse_${metric.kind.name}"), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        ExtraIcon(metric.kind, metric.kind.pulseColor(), Modifier.size(13.dp).clearAndSetSemantics { })
        Text(metric.value ?: DASH, style = MaterialTheme.typography.labelLarge, color = Ink, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

@Composable
private fun ClockExtraKind.pulseColor(): Color = when (this) {
    ClockExtraKind.STEPS -> StepsColor
    ClockExtraKind.WATER -> WaterColor
    else -> Accent
}

/** Steps, water, screen time and unlocks as lines beside the rings; one with no reading yet shows a dash. */
@Composable
private fun PulseLegend(metrics: ImmutableList<Metric>, activity: ActivityWidgetState) {
    val format = NumberFormat.getIntegerInstance()
    val steps = activity.steps?.let { stringResource(R.string.native_widget_legend_of, format.format(it), format.format(activity.stepsGoal)) }
    val water = activity.water?.let { stringResource(R.string.native_widget_legend_of, it.glasses, it.goal) }
    fun value(kind: ClockExtraKind) = metrics.firstOrNull { it.kind == kind }?.value
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("pulse_legend")) {
        LegendLine(ClockExtraKind.STEPS, steps ?: DASH)
        LegendLine(ClockExtraKind.WATER, water ?: DASH)
        LegendLine(ClockExtraKind.SCREEN_TIME, value(ClockExtraKind.SCREEN_TIME) ?: DASH)
        LegendLine(ClockExtraKind.UNLOCKS, value(ClockExtraKind.UNLOCKS) ?: DASH)
    }
}

@Composable
private fun LegendLine(kind: ClockExtraKind, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        ExtraIcon(kind, kind.pulseColor(), Modifier.size(14.dp).clearAndSetSemantics { })
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink, maxLines = 1)
    }
}

internal fun previewActivityState(): ActivityWidgetState = ActivityWidgetState(
    steps = 6204,
    screenTimeMinutes = 154,
    unlocks = 37,
    water = WaterState(glasses = 5, goal = 8),
    stepsByHour = persistentListOf(0, 0, 0, 0, 0, 0, 120, 640, 900, 310, 180, 420, 760, 350, 240, 410, 520, 680, 300, 180, 0, 0, 0, 0),
    unlocksByHour = persistentListOf(0, 0, 0, 0, 0, 0, 2, 4, 3, 2, 3, 2, 4, 2, 3, 2, 3, 3, 2, 1, 0, 0, 0, 0),
    screenMinutesByHour = persistentListOf(0, 0, 0, 0, 0, 0, 10, 14, 6, 8, 5, 12, 9, 7, 11, 8, 12, 18, 14, 10, 0, 0, 0, 0),
    firstUnlockMillis = 1_700_000_000_000L,
    lastUnlockMillis = 1_700_040_000_000L,
)
