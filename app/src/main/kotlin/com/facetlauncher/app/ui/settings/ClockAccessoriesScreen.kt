package com.facetlauncher.app.ui.settings

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facetlauncher.app.R
import com.facetlauncher.app.data.StepsRepository
import com.facetlauncher.app.data.WaterRepository
import com.facetlauncher.app.ui.components.GoalStepperRow
import java.util.Locale
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.WeatherIconStyle
import com.facetlauncher.app.data.model.WidgetWeatherLocation
import com.facetlauncher.app.ui.components.StickyHeaderScrollColumn
import com.facetlauncher.app.ui.components.CardDivider
import com.facetlauncher.app.ui.components.LabeledDropdownRow
import com.facetlauncher.app.ui.components.LocalSettingsRowInset
import com.facetlauncher.app.ui.components.SettingsCard
import com.facetlauncher.app.ui.components.SettingsSectionHeader
import com.facetlauncher.app.ui.components.SettingsToggleRow
import com.facetlauncher.app.ui.components.WeatherLocationPicker
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.Ink

/** What this screen does beyond editing: go back, and open the Weather settings screen. */
data class ClockAccessoriesNavigation(
    val onBack: () -> Unit,
    val onOpenWeatherSettings: () -> Unit = {},
)

/**
 * "Clock accessories": the next alarm, the battery percentage and the weather next to the clock. Cards: the alarm and
 * battery switches, the weather switch, Icons (while weather is on), then a link to Units and location (launcher-wide, so the same
 * screen for the default and for every facet, shown while weather is on somewhere). Scoped to a facet the switches and Icons
 * apply while that facet overrides the clock.
 */
@Composable
fun ClockAccessoriesScreen(
    navigation: ClockAccessoriesNavigation,
    modifier: Modifier = Modifier,
    viewModel: ClockAccessoriesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermission() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refreshPermission() }
    val requestActivity = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refreshPermission() }
    val context = LocalContext.current
    val openUsageAccess = { context.openUsageAccessSettings() }
    ClockAccessoriesContent(
        uiState = uiState,
        navigation = navigation,
        actions = ClockAccessoriesActions(
            onShowAlarm = viewModel::setShowAlarm,
            onShowBattery = viewModel::setShowBattery,
            onShowWeather = { enabled ->
                viewModel.setShowWeather(enabled)
                // "Use current location" needs the permission; ask as the switch goes on, so the weather can appear straight away.
                val needsPermission = enabled && uiState.weatherNeedsPosition && !uiState.locationPermissionGranted
                if (needsPermission) requestLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
            onShowSteps = { enabled ->
                viewModel.setShowSteps(enabled)
                if (enabled && !uiState.activityPermissionGranted && uiState.stepCounterAvailable) requestActivity.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            },
            onShowScreenTime = { enabled ->
                viewModel.setShowScreenTime(enabled)
                if (enabled && !uiState.usageAccessGranted) openUsageAccess()
            },
            onShowUnlocks = { enabled ->
                viewModel.setShowUnlocks(enabled)
                if (enabled && !uiState.usageAccessGranted) openUsageAccess()
            },
            onShowWater = viewModel::setShowWater,
            onStepsGoal = viewModel::setStepsGoal,
            onWaterGoal = viewModel::setWaterGoal,
            onAllowActivity = { requestActivity.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
            onAllowUsage = openUsageAccess,
            onIconStyle = viewModel::setWeatherIconStyle,
            onWeatherLocation = { location ->
                viewModel.setWeatherLocation(location)
                // "Current location" needs the permission; ask as it is chosen, so the weather can appear straight away.
                if (location == WidgetWeatherLocation.Current && !uiState.locationPermissionGranted) requestLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
        ),
        modifier = modifier,
    )
}

data class ClockAccessoriesActions(
    val onShowAlarm: (Boolean) -> Unit = {},
    val onShowBattery: (Boolean) -> Unit = {},
    val onShowWeather: (Boolean) -> Unit = {},
    val onShowSteps: (Boolean) -> Unit = {},
    val onShowScreenTime: (Boolean) -> Unit = {},
    val onShowUnlocks: (Boolean) -> Unit = {},
    val onShowWater: (Boolean) -> Unit = {},
    val onStepsGoal: (Int) -> Unit = {},
    val onWaterGoal: (Int) -> Unit = {},
    val onAllowActivity: () -> Unit = {},
    val onAllowUsage: () -> Unit = {},
    val onIconStyle: (WeatherIconStyle) -> Unit = {},
    val onWeatherLocation: (WidgetWeatherLocation?) -> Unit = {},
)

@Composable
internal fun ClockAccessoriesContent(
    uiState: ClockAccessoriesUiState,
    navigation: ClockAccessoriesNavigation,
    actions: ClockAccessoriesActions,
    modifier: Modifier = Modifier,
) {
    StickyHeaderScrollColumn(
        title = stringResource(R.string.clock_accessories_title),
        onBack = navigation.onBack,
        testTag = "clock_accessories_screen",
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ClockAccessoriesPreview(uiState)
        SwitchesCards(uiState, actions)
        WeatherCard(uiState, actions, navigation.onOpenWeatherSettings)
        ActivityCard(uiState, actions)
    }
}

/** The alarm and battery switches. */
@Composable
private fun SwitchesCards(uiState: ClockAccessoriesUiState, actions: ClockAccessoriesActions) {
    SettingsCard {
        SettingsToggleRow(stringResource(R.string.clock_accessories_show_alarm), uiState.showAlarm, actions.onShowAlarm, "accessory_alarm_toggle")
        CardDivider()
        SettingsToggleRow(stringResource(R.string.clock_accessories_show_battery), uiState.showBattery, actions.onShowBattery, "accessory_battery_toggle")
    }
}

/** Steps, screen time, unlocks and water: each switch in a card of its own, with the goal or the access it needs under it while it is on. */
@Composable
private fun ActivityCard(uiState: ClockAccessoriesUiState, actions: ClockAccessoriesActions) {
    SettingsSectionHeader(stringResource(R.string.clock_accessories_activity))
    if (uiState.stepCounterAvailable) StepsCard(uiState, actions)
    UsageItemCard(R.string.clock_accessories_show_screen_time, uiState.showScreenTime, actions.onShowScreenTime, "accessory_screen_time_toggle", uiState, actions)
    UsageItemCard(R.string.clock_accessories_show_unlocks, uiState.showUnlocks, actions.onShowUnlocks, "accessory_unlocks_toggle", uiState, actions)
    WaterCard(uiState, actions)
}

/** The steps switch, with its goal and, while the permission is missing, the way to allow it. */
@Composable
private fun StepsCard(uiState: ClockAccessoriesUiState, actions: ClockAccessoriesActions) {
    SettingsCard(fullBleedRows = true) {
        Box(Modifier.padding(horizontal = LocalSettingsRowInset.current)) {
            SettingsToggleRow(stringResource(R.string.clock_accessories_show_steps), uiState.showSteps, actions.onShowSteps, "accessory_steps_toggle")
        }
        if (uiState.showSteps) {
            CardDivider()
            Box(Modifier.padding(horizontal = LocalSettingsRowInset.current)) {
                GoalStepperRow(
                    title = stringResource(R.string.native_widget_steps_goal),
                    value = String.format(Locale.getDefault(), "%,d", uiState.stepsGoal),
                    onDecrease = { actions.onStepsGoal(uiState.stepsGoal - StepsRepository.GOAL_STEP) },
                    onIncrease = { actions.onStepsGoal(uiState.stepsGoal + StepsRepository.GOAL_STEP) },
                    canDecrease = uiState.stepsGoal > StepsRepository.MIN_GOAL,
                    canIncrease = uiState.stepsGoal < StepsRepository.MAX_GOAL,
                    testTag = "accessory_steps_goal",
                )
            }
            if (!uiState.activityPermissionGranted) {
                CardDivider()
                ClickableRow(title = stringResource(R.string.clock_accessories_allow_activity), subtitle = stringResource(R.string.clock_accessories_allow_activity_subtitle), onClick = actions.onAllowActivity, testTag = "accessory_allow_activity_row", trailing = { NavigationChevron() })
            }
        }
    }
}

/** A screen time or unlocks switch, with the Usage access row under it while that access is missing. */
@Composable
private fun UsageItemCard(titleRes: Int, checked: Boolean, onChange: (Boolean) -> Unit, tag: String, uiState: ClockAccessoriesUiState, actions: ClockAccessoriesActions) {
    SettingsCard(fullBleedRows = true) {
        Box(Modifier.padding(horizontal = LocalSettingsRowInset.current)) {
            SettingsToggleRow(stringResource(titleRes), checked, onChange, tag)
        }
        if (checked && !uiState.usageAccessGranted) {
            CardDivider()
            ClickableRow(title = stringResource(R.string.clock_accessories_allow_usage), subtitle = stringResource(R.string.clock_accessories_allow_usage_subtitle), onClick = actions.onAllowUsage, testTag = "accessory_allow_usage_row", trailing = { NavigationChevron() })
        }
    }
}

/** The water switch, with its daily goal under it while it is on. */
@Composable
private fun WaterCard(uiState: ClockAccessoriesUiState, actions: ClockAccessoriesActions) {
    SettingsCard {
        SettingsToggleRow(stringResource(R.string.clock_accessories_show_water), uiState.showWater, actions.onShowWater, "accessory_water_toggle")
        if (uiState.showWater) {
            CardDivider()
            GoalStepperRow(
                title = stringResource(R.string.native_widget_water_goal),
                value = uiState.waterGoal.toString(),
                onDecrease = { actions.onWaterGoal(uiState.waterGoal - 1) },
                onIncrease = { actions.onWaterGoal(uiState.waterGoal + 1) },
                canDecrease = uiState.waterGoal > WaterRepository.MIN_GOAL,
                canIncrease = uiState.waterGoal < WaterRepository.MAX_GOAL,
                testTag = "accessory_water_goal",
            )
        }
    }
}

/** Opens this app's Usage access page, or the list of apps when the phone has no page per app. */
internal fun android.content.Context.openUsageAccessSettings() {
    val perApp = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(perApp) }.onFailure {
        runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** The weather switch, with while it is on how the weather looks (icon style), where it is for, and the way to the launcher-wide Weather settings, all in the one card. */
@Composable
private fun WeatherCard(uiState: ClockAccessoriesUiState, actions: ClockAccessoriesActions, onOpenWeatherSettings: () -> Unit) {
    SettingsCard(fullBleedRows = true) {
        Box(Modifier.padding(horizontal = LocalSettingsRowInset.current)) {
            SettingsToggleRow(stringResource(R.string.clock_accessories_show_weather), uiState.showWeather, actions.onShowWeather, "accessory_weather_toggle")
        }
        if (uiState.showWeather) {
            CardDivider()
            // The dropdown row pads itself with the card's row inset.
            LabeledDropdownRow(
                title = stringResource(R.string.weather_icon_style),
                options = WeatherIconStyle.entries,
                selected = uiState.weatherIconStyle,
                label = { stringResource(weatherIconStyleLabel(it)) },
                onSelect = actions.onIconStyle,
                testTag = "icon_style_row",
            )
            CardDivider()
            Box(Modifier.padding(horizontal = LocalSettingsRowInset.current)) { WeatherIconsPreviewRow(style = uiState.weatherIconStyle) }
            CardDivider()
            Text(
                text = stringResource(R.string.weather_location_title),
                style = MaterialTheme.typography.bodyLarge,
                color = Ink,
                modifier = Modifier.padding(horizontal = LocalSettingsRowInset.current).padding(top = 13.dp),
            )
            WeatherLocationPicker(
                location = uiState.weatherLocation,
                savedCities = uiState.savedCities,
                onChange = actions.onWeatherLocation,
                tagPrefix = "accessory_location",
                modifier = Modifier.padding(horizontal = LocalSettingsRowInset.current).padding(bottom = 12.dp),
            )
            CardDivider()
            ClickableRow(
                title = stringResource(R.string.clock_accessories_common_weather_settings),
                subtitle = stringResource(R.string.settings_weather_subtitle),
                onClick = onOpenWeatherSettings,
                testTag = "accessory_weather_settings_row",
                trailing = { NavigationChevron() },
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 900)
@Preview(name = "Dark", showBackground = true, widthDp = 390, heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ClockAccessoriesScreenPreview() {
    FacetLauncherTheme {
        ClockAccessoriesContent(
            uiState = ClockAccessoriesUiState(settings = LauncherSettings(showWeather = true), locationPermissionGranted = true),
            navigation = ClockAccessoriesNavigation(onBack = {}),
            actions = ClockAccessoriesActions(),
        )
    }
}
