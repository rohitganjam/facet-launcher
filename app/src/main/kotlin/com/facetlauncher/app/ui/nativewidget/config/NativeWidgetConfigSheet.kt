package com.facetlauncher.app.ui.nativewidget.config

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.facetlauncher.app.R
import com.facetlauncher.app.data.StepsRepository
import com.facetlauncher.app.data.WaterRepository
import com.facetlauncher.app.data.model.MediaPlayerChoice
import com.facetlauncher.app.data.model.NativeWidgetConfig
import com.facetlauncher.app.data.model.WidgetTextTheme
import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.data.model.NativeWidgetType
import com.facetlauncher.app.data.model.WeatherCity
import com.facetlauncher.app.data.model.selectsCalendar
import com.facetlauncher.app.ui.components.GlassBackgroundRow
import com.facetlauncher.app.ui.components.GoalStepperRow
import com.facetlauncher.app.ui.components.LabeledDropdownRow
import com.facetlauncher.app.ui.components.ThemedModalBottomSheet
import com.facetlauncher.app.ui.components.WeatherLocationPicker
import com.facetlauncher.app.ui.components.calendarSubtitle
import com.facetlauncher.app.ui.components.calendarTitle
import com.facetlauncher.app.ui.components.workCalendarPosition
import com.facetlauncher.app.ui.nativewidget.labelRes
import com.facetlauncher.app.ui.theme.Accent
import com.facetlauncher.app.ui.theme.AccentSwatch
import com.facetlauncher.app.ui.theme.Ink
import com.facetlauncher.app.ui.theme.Muted
import com.facetlauncher.app.ui.theme.Surface
import com.facetlauncher.app.ui.theme.SurfaceContainer
import com.facetlauncher.app.ui.theme.resolvedColor
import kotlinx.collections.immutable.ImmutableList

/** The settings of one native widget, on the Hub or on Home: its background, and for Weather and Agenda its own location or calendars, or the launcher's. */
@Composable
fun NativeWidgetConfigSheet(
    ref: NativeWidgetRef,
    onDismiss: () -> Unit,
    viewModel: NativeWidgetConfigViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(ref) { viewModel.reloadCalendars() }
    val settings by remember(ref) { viewModel.settings(ref) }.collectAsStateWithLifecycle(initialValue = null)
    settings?.let {
        NativeWidgetConfigContent(
            type = it.type,
            config = it.config,
            state = state,
            onDismiss = onDismiss,
            onConfigChange = { config -> viewModel.save(ref, config) },
            onStepsGoalChange = viewModel::setStepsGoal,
            onWaterGoalChange = viewModel::setWaterGoal,
        )
    }
}

@Composable
internal fun NativeWidgetConfigContent(
    type: NativeWidgetType,
    config: NativeWidgetConfig,
    state: NativeWidgetConfigUiState,
    onDismiss: () -> Unit,
    onConfigChange: (NativeWidgetConfig) -> Unit,
    onStepsGoalChange: (Int) -> Unit = {},
    onWaterGoalChange: (Int) -> Unit = {},
) {
    ThemedModalBottomSheet(onDismissRequest = onDismiss, skipPartiallyExpanded = true, containerColor = SurfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp)
                .testTag("hub_widget_config_sheet"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = stringResource(type.labelRes()), style = MaterialTheme.typography.titleMedium, color = Ink)
            when (type) {
                NativeWidgetType.COUNTDOWN -> CountdownConfig(config, onConfigChange)
                NativeWidgetType.WATER -> WaterHint(R.string.native_widget_water_hint)
                NativeWidgetType.PULSE -> WaterHint(R.string.native_widget_pulse_water_hint)
                NativeWidgetType.NOW_PLAYING -> DefaultPlayerRow(config, state.musicApps, onConfigChange)
                else -> Unit
            }
            GlassBackgroundRow(
                title = stringResource(R.string.native_widget_background),
                selected = config.glass ?: NativeWidgetConfig.DEFAULT_GLASS,
                onSelect = { onConfigChange(config.copy(glass = it)) },
                testTag = "hub_widget_config_glass",
                includeSolid = true,
            )
            LabeledDropdownRow(
                title = stringResource(R.string.native_widget_text),
                options = WidgetTextTheme.entries,
                selected = config.textTheme ?: WidgetTextTheme.AUTO,
                label = { stringResource(it.displayNameRes) },
                onSelect = { onConfigChange(config.copy(textTheme = it.takeUnless { choice -> choice == WidgetTextTheme.AUTO })) },
                testTag = "hub_widget_config_text",
            )
            when (type) {
                NativeWidgetType.AGENDA -> AgendaConfig(config, state, onConfigChange)
                NativeWidgetType.WEATHER -> WeatherConfig(config, state.savedCities, onConfigChange)
                NativeWidgetType.NOW_PLAYING, NativeWidgetType.SCREEN_TIME, NativeWidgetType.UNLOCKS, NativeWidgetType.COUNTDOWN, NativeWidgetType.NOTE -> Unit
                NativeWidgetType.STEPS -> StepsGoalRow(state.stepsGoal, onStepsGoalChange)
                NativeWidgetType.WATER -> WaterGoalRow(state.waterGoal, onWaterGoalChange)
                NativeWidgetType.PULSE -> {
                    StepsGoalRow(state.stepsGoal, onStepsGoalChange)
                    WaterGoalRow(state.waterGoal, onWaterGoalChange)
                }
            }
        }
    }
}

/** Now playing: the music app a tap opens while nothing is playing. */
@Composable
private fun DefaultPlayerRow(config: NativeWidgetConfig, apps: ImmutableList<MediaPlayerChoice>, onConfigChange: (NativeWidgetConfig) -> Unit) {
    val chosen = config.mediaPlayer
    // An app that was chosen and is gone still shows, so the row does not claim "None".
    val options = listOf<MediaPlayerChoice?>(null) + (apps + listOfNotNull(chosen)).distinctBy { it.packageName }
    val none = stringResource(R.string.native_widget_default_player_none)
    LabeledDropdownRow(
        title = stringResource(R.string.native_widget_default_player),
        subtitle = stringResource(R.string.native_widget_default_player_hint),
        options = options,
        selected = options.firstOrNull { it?.packageName == chosen?.packageName },
        label = { it?.label ?: none },
        onSelect = { onConfigChange(config.copy(mediaPlayer = it)) },
        testTag = "hub_widget_config_default_player",
    )
}

/** An Agenda's own calendar settings: all-day events on or off, and which calendars. A new Agenda shows every calendar, calendars added later included. */
@Composable
private fun AgendaConfig(config: NativeWidgetConfig, state: NativeWidgetConfigUiState, onConfigChange: (NativeWidgetConfig) -> Unit) {
    val showAllDay = config.showAllDayEvents ?: true
    // With nothing chosen an Agenda shows every calendar (the same rule the query uses).
    val chosen = state.calendars.filter { config.calendarIds.selectsCalendar(it.id) }.map { it.id }.toSet()
    fun change(allDay: Boolean = showAllDay, ids: Set<String> = chosen) = onConfigChange(config.copy(showAllDayEvents = allDay, calendarIds = ids))
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = stringResource(R.string.calendar_settings_show_all_day_events), style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
            Switch(
                checked = showAllDay,
                onCheckedChange = { change(allDay = it) },
                colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = Surface),
                modifier = Modifier.testTag("hub_widget_config_all_day"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = stringResource(R.string.hub_widget_config_calendars), style = MaterialTheme.typography.labelLarge, color = Muted)
            // Selects or deselects every calendar at once; indeterminate while only some are chosen.
            if (state.calendars.isNotEmpty()) {
                val allState = when (chosen.size) {
                    state.calendars.size -> ToggleableState.On
                    0 -> ToggleableState.Off
                    else -> ToggleableState.Indeterminate
                }
                TriStateCheckbox(
                    state = allState,
                    onClick = { change(ids = if (allState == ToggleableState.On) emptySet() else state.calendars.map { it.id }.toSet()) },
                    colors = CheckboxDefaults.colors(checkedColor = Accent),
                    modifier = Modifier.testTag("hub_widget_config_select_all_calendars"),
                )
            }
        }
        if (state.calendars.isEmpty()) Text(text = stringResource(R.string.hub_widget_config_no_calendars), style = MaterialTheme.typography.bodyMedium, color = Muted)
        state.calendars.forEach { calendar ->
            val selected = calendar.id in chosen
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { change(ids = if (selected) chosen - calendar.id else chosen + calendar.id) }
                    .padding(vertical = 4.dp)
                    .testTag("hub_widget_config_calendar_${calendar.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = selected, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Accent))
                val swatch = state.calendarColors[calendar.id]?.let { runCatching { AccentSwatch.valueOf(it) }.getOrNull() }
                Box(
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(swatch?.resolvedColor() ?: Accent)
                        .testTag("hub_widget_config_calendar_color_${calendar.id}"),
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(text = workCalendarPosition(calendar, state.calendars).let { (number, count) -> calendarTitle(calendar, number, count) }, style = MaterialTheme.typography.bodyLarge, color = Ink)
                    Text(text = calendarSubtitle(calendar), style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
    }
}

@Composable
private fun WeatherConfig(config: NativeWidgetConfig, savedCities: ImmutableList<WeatherCity>, onConfigChange: (NativeWidgetConfig) -> Unit) {
    WeatherLocationPicker(
        location = config.weatherLocation,
        savedCities = savedCities,
        onChange = { onConfigChange(config.copy(weatherLocation = it)) },
        tagPrefix = "hub_widget_config",
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun StepsGoalRow(goal: Int, onChange: (Int) -> Unit) = GoalStepperRow(
    title = stringResource(R.string.native_widget_steps_goal),
    value = String.format(java.util.Locale.getDefault(), "%,d", goal),
    onDecrease = { onChange(goal - StepsRepository.GOAL_STEP) },
    onIncrease = { onChange(goal + StepsRepository.GOAL_STEP) },
    canDecrease = goal > StepsRepository.MIN_GOAL,
    canIncrease = goal < StepsRepository.MAX_GOAL,
    testTag = "hub_widget_config_steps_goal",
)

/** How to log a glass, which the goal row alone doesn't say. */
@Composable
private fun WaterHint(textRes: Int) {
    Text(text = stringResource(textRes), style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(bottom = 8.dp).testTag("hub_widget_config_water_hint"))
}

@Composable
private fun WaterGoalRow(goal: Int, onChange: (Int) -> Unit) = GoalStepperRow(
    title = stringResource(R.string.native_widget_water_goal),
    value = goal.toString(),
    onDecrease = { onChange(goal - 1) },
    onIncrease = { onChange(goal + 1) },
    canDecrease = goal > WaterRepository.MIN_GOAL,
    canIncrease = goal < WaterRepository.MAX_GOAL,
    testTag = "hub_widget_config_water_goal",
)
