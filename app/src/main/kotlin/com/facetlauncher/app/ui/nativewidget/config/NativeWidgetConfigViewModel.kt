package com.facetlauncher.app.ui.nativewidget.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.facetlauncher.app.data.CalendarPermissionRepository
import com.facetlauncher.app.data.CalendarRepository
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.MusicAppRepository
import com.facetlauncher.app.data.StepsRepository
import com.facetlauncher.app.data.WaterRepository
import com.facetlauncher.app.data.model.CalendarInfo
import com.facetlauncher.app.data.model.MediaPlayerChoice
import com.facetlauncher.app.data.model.NativeWidgetConfig
import com.facetlauncher.app.data.model.NativeWidgetRef
import com.facetlauncher.app.data.model.WeatherCity
import com.facetlauncher.app.domain.EnsureCalendarColorsUseCase
import com.facetlauncher.app.domain.NativeWidgetSettings
import com.facetlauncher.app.domain.ObserveNativeWidgetSettingsUseCase
import com.facetlauncher.app.domain.SetNativeWidgetConfigUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NativeWidgetConfigUiState(
    val calendars: ImmutableList<CalendarInfo> = persistentListOf(),
    /** The cities saved in the launcher-wide weather settings. */
    val savedCities: ImmutableList<WeatherCity> = persistentListOf(),
    /** What the launcher's Calendar settings are now: an Agenda's choices start from these. `null` ids means every calendar. */
    /** A calendar id -> [com.facetlauncher.app.ui.theme.AccentSwatch] name: the colour of its event bars in the Agenda. */
    val calendarColors: ImmutableMap<String, String> = persistentMapOf(),
    /** The daily goals the Steps and Water widgets measure against; launcher-wide, like the clock's own water item. */
    val stepsGoal: Int = StepsRepository.DEFAULT_GOAL,
    val waterGoal: Int = WaterRepository.DEFAULT_GOAL,
    /** The installed music apps a Now playing widget can be set to open while nothing plays. */
    val musicApps: ImmutableList<MediaPlayerChoice> = persistentListOf(),
)

/** What a widget's settings sheet lists (calendars, saved cities) and writes back, for a widget on the Hub or on Home alike. */
@HiltViewModel
class NativeWidgetConfigViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    private val calendarRepository: CalendarRepository,
    private val calendarPermissionRepository: CalendarPermissionRepository,
    private val observeSettings: ObserveNativeWidgetSettingsUseCase,
    private val setConfig: SetNativeWidgetConfigUseCase,
    private val ensureCalendarColors: EnsureCalendarColorsUseCase,
    private val stepsRepository: StepsRepository,
    private val waterRepository: WaterRepository,
    private val musicAppRepository: MusicAppRepository,
) : ViewModel() {

    private val calendars = MutableStateFlow<List<CalendarInfo>>(emptyList())
    private val musicApps = MutableStateFlow<List<MediaPlayerChoice>>(emptyList())

    val uiState: StateFlow<NativeWidgetConfigUiState> = combine(
        calendars, settingsRepository.settings, stepsRepository.observeGoal(), waterRepository.observeGoal(), musicApps,
    ) { calendarList, settings, stepsGoal, waterGoal, music ->
        NativeWidgetConfigUiState(
            calendars = calendarList.toImmutableList(),
            savedCities = settings.savedWeatherCities.toImmutableList(),
            calendarColors = settings.calendarColors.toImmutableMap(),
            stepsGoal = stepsGoal,
            waterGoal = waterGoal,
            musicApps = music.toImmutableList(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NativeWidgetConfigUiState())

    init {
        reloadCalendars()
        viewModelScope.launch { musicApps.value = musicAppRepository.musicApps() }
    }

    /** Re-reads the calendar list: the permission may have been granted since this ViewModel was created. */
    fun reloadCalendars() {
        viewModelScope.launch {
            val list = if (calendarPermissionRepository.isGranted()) calendarRepository.getSelectableCalendars() else emptyList()
            calendars.value = list
            ensureCalendarColors(list)
        }
    }

    /** What the widget is, and what it is set to now; `null` once it is gone. */
    fun settings(ref: NativeWidgetRef): Flow<NativeWidgetSettings?> = observeSettings(ref)

    fun setStepsGoal(goal: Int) {
        viewModelScope.launch { stepsRepository.setGoal(goal) }
    }

    fun setWaterGoal(goal: Int) {
        viewModelScope.launch { waterRepository.setGoal(goal) }
    }

    fun save(ref: NativeWidgetRef, config: NativeWidgetConfig) {
        viewModelScope.launch { setConfig(ref, config) }
    }
}
