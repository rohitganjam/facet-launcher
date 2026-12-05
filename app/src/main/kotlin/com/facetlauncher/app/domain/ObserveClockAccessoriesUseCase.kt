package com.facetlauncher.app.domain

import com.facetlauncher.app.data.BatteryRepository
import com.facetlauncher.app.data.NextAlarmRepository
import com.facetlauncher.app.data.StepsRepository
import com.facetlauncher.app.data.UsageRepository
import com.facetlauncher.app.data.UsageSummary
import com.facetlauncher.app.data.WaterRepository
import com.facetlauncher.app.data.WaterState
import com.facetlauncher.app.data.model.BatteryStatus
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** The clock's next-alarm/battery accessory row state — see `ui/home/clock/ClockAccessoryRow.kt`. */
data class ClockAccessoryState(
    val nextAlarmMillis: Long?,
    /** `null` until the first battery reading arrives, so the clock shows no battery item rather than a 0% one. */
    val batteryPercent: Int?,
    val isCharging: Boolean,
    /** Each is `null` while no clock shows that item or the access it needs is missing, so it shows nothing rather than a 0. */
    val steps: Int? = null,
    val screenTimeMinutes: Int? = null,
    val unlocks: Int? = null,
    val water: WaterState? = null,
)

/** Which activity items some clock shows, so the sensor and the usage events are read only while they are wanted. */
data class ExtraAccessoryDemand(val steps: Boolean = false, val usage: Boolean = false, val water: Boolean = false)

/**
 * Combines [BatteryRepository] and [NextAlarmRepository] into the clock's accessory row state —
 * spans more than one repository, so it's a UseCase rather than being called directly from
 * [com.facetlauncher.app.ui.home.HomeViewModel].
 */
class ObserveClockAccessoriesUseCase @Inject constructor(
    private val batteryRepository: BatteryRepository,
    private val nextAlarmRepository: NextAlarmRepository,
    private val stepsRepository: StepsRepository,
    private val usageRepository: UsageRepository,
    private val waterRepository: WaterRepository,
) {
    /** [demand] re-emits when the access may have changed (on resume), so a grant takes effect without restarting Home. */
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(demand: Flow<ExtraAccessoryDemand> = flowOf(ExtraAccessoryDemand())): Flow<ClockAccessoryState> {
        val core = combine(batteryRepository.observeBatteryStatus().map<BatteryStatus, BatteryStatus?> { it }.onStart { emit(null) }, nextAlarmRepository.observeNextAlarmMillis()) { battery, alarmMillis ->
            ClockAccessoryState(
                nextAlarmMillis = alarmMillis,
                batteryPercent = battery?.percent,
                isCharging = battery?.isCharging ?: false,
            )
        }
        val extras = demand.flatMapLatest { wanted ->
            val steps = if (wanted.steps) stepsRepository.observeToday().map<Int, Int?> { it }.onStart { emit(null) } else flowOf(null)
            val usage = if (wanted.usage && usageRepository.isGranted()) usageRepository.observeToday().map<UsageSummary, UsageSummary?> { it }.onStart { emit(null) } else flowOf(null)
            val water = if (wanted.water) waterRepository.observe().map<WaterState, WaterState?> { it }.onStart { emit(null) } else flowOf(null)
            combine(steps, usage, water) { s, u, w -> Triple(s, u, w) }
        }
        return combine(core, extras) { state, (steps, usage, water) ->
            state.copy(steps = steps, screenTimeMinutes = usage?.screenOnMinutes, unlocks = usage?.unlocks, water = water)
        }
    }
}
