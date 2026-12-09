package com.facetlauncher.app.ui.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.FacetRepository
import com.facetlauncher.app.data.LocationRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.StepsRepository
import com.facetlauncher.app.data.UsageRepository
import com.facetlauncher.app.data.WaterRepository
import com.facetlauncher.app.data.model.ClockWidgetConfig
import com.facetlauncher.app.data.model.Facet
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.NO_ACTIVE_FACET_ID
import com.facetlauncher.app.data.model.WeatherCity
import com.facetlauncher.app.data.model.WeatherIconStyle
import com.facetlauncher.app.data.model.WeatherLocationMode
import com.facetlauncher.app.data.model.WidgetWeatherLocation
import com.facetlauncher.app.domain.UpdateClockConfigUseCase
import com.facetlauncher.app.domain.effectiveClockConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The Clock accessories screen: alarm, battery and weather switches, the weather icon style and the clock's own weather place, for one facet's clock. */
data class ClockAccessoriesUiState(
    val facet: Facet? = null,
    val settings: LauncherSettings = LauncherSettings(),
    val locationPermissionGranted: Boolean = false,
    val activityPermissionGranted: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val stepCounterAvailable: Boolean = true,
    val stepsGoal: Int = StepsRepository.DEFAULT_GOAL,
    val waterGoal: Int = WaterRepository.DEFAULT_GOAL,
) {
    val clockStyle: ClockWidgetConfig get() = effectiveClockConfig(facet, settings)
    val showAlarm: Boolean get() = clockStyle.showAlarm
    val showBattery: Boolean get() = clockStyle.showBattery
    val showWeather: Boolean get() = clockStyle.showWeather
    val showSteps: Boolean get() = clockStyle.showSteps
    val showScreenTime: Boolean get() = clockStyle.showScreenTime
    val showUnlocks: Boolean get() = clockStyle.showUnlocks
    val showWater: Boolean get() = clockStyle.showWater
    val weatherIconStyle: WeatherIconStyle get() = clockStyle.weatherIconStyle

    /** This clock's own weather place, `null` (same as Weather settings) while it follows them. */
    val weatherLocation: WidgetWeatherLocation? get() = clockStyle.weatherLocation
    val savedCities: ImmutableList<WeatherCity> get() = settings.savedWeatherCities.toImmutableList()

    /** Whether the weather this clock shows is for the phone's position, which needs the location permission. */
    val weatherNeedsPosition: Boolean
        get() = when (val own = weatherLocation) {
            WidgetWeatherLocation.Current -> true
            is WidgetWeatherLocation.City -> false
            null -> settings.weatherLocationMode == WeatherLocationMode.CURRENT
        }

    /** The Location and Icons cards exist while the clock shows weather. */
    val showLocationCard: Boolean get() = showWeather
    val showIconStyleCard: Boolean get() = showWeather
}

@HiltViewModel
class ClockAccessoriesViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val settingsRepository: SettingsRepository,
    private val facetRepository: FacetRepository,
    private val locationRepository: LocationRepository,
    private val updateClockConfig: UpdateClockConfigUseCase,
    private val stepsRepository: StepsRepository,
    private val usageRepository: UsageRepository,
    private val waterRepository: WaterRepository,
) : ViewModel() {

    private val facetId: Long = savedStateHandle.get<Long>("facetId") ?: NO_ACTIVE_FACET_ID
    private val permissionGranted = MutableStateFlow(readGrants())

    val uiState: StateFlow<ClockAccessoriesUiState> = combine(
        settingsRepository.settings,
        facetRepository.observeFacets(),
        permissionGranted,
        combine(stepsRepository.observeGoal(), waterRepository.observeGoal()) { steps, water -> steps to water },
    ) { settings, facets, grants, goals ->
        ClockAccessoriesUiState(
            stepsGoal = goals.first, waterGoal = goals.second,
            facet = facets.find { it.id == facetId }, settings = settings, locationPermissionGranted = grants.location,
            activityPermissionGranted = grants.activity, usageAccessGranted = grants.usage, stepCounterAvailable = grants.stepCounter,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), ClockAccessoriesUiState())

    /** Called when the screen resumes and after the permission dialog: the grant can change outside the app. */
    fun refreshPermission() {
        permissionGranted.value = readGrants()
    }

    private fun readGrants() = Grants(
        location = locationRepository.isPermissionGranted(),
        activity = stepsRepository.isGranted(),
        usage = usageRepository.isGranted(),
        stepCounter = stepsRepository.isAvailable(),
    )

    fun setShowAlarm(enabled: Boolean) = change { it.copy(showAlarm = enabled) }

    fun setShowBattery(enabled: Boolean) = change { it.copy(showBattery = enabled) }

    fun setShowWeather(enabled: Boolean) = change { it.copy(showWeather = enabled) }

    fun setShowSteps(enabled: Boolean) = change { it.copy(showSteps = enabled) }

    fun setShowScreenTime(enabled: Boolean) = change { it.copy(showScreenTime = enabled) }

    fun setShowUnlocks(enabled: Boolean) = change { it.copy(showUnlocks = enabled) }

    fun setShowWater(enabled: Boolean) = change { it.copy(showWater = enabled) }

    fun setStepsGoal(goal: Int) {
        viewModelScope.launch { stepsRepository.setGoal(goal) }
    }

    fun setWaterGoal(goal: Int) {
        viewModelScope.launch { waterRepository.setGoal(goal) }
    }

    fun setWeatherIconStyle(style: WeatherIconStyle) = change { it.copy(weatherIconStyle = style) }

    /** This clock's own place for its weather; `null` follows Weather settings. */
    fun setWeatherLocation(location: WidgetWeatherLocation?) = change { it.copy(weatherLocation = location) }

    private fun change(edit: (ClockWidgetConfig) -> ClockWidgetConfig) {
        if (facetId == NO_ACTIVE_FACET_ID) return
        viewModelScope.launch { updateClockConfig(facetId, edit) }
    }

    /** What the phone has granted, read together so one refresh updates every row. */
    private data class Grants(val location: Boolean, val activity: Boolean, val usage: Boolean, val stepCounter: Boolean)

    private companion object {
        const val SUBSCRIPTION_TIMEOUT_MS = 5_000L
    }
}
