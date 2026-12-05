package com.facetlauncher.app.domain

import com.facetlauncher.app.data.BatteryRepository
import com.facetlauncher.app.data.NextAlarmRepository
import com.facetlauncher.app.data.StepsRepository
import com.facetlauncher.app.data.UsageRepository
import com.facetlauncher.app.data.WaterRepository
import com.facetlauncher.app.data.WaterState
import com.facetlauncher.app.data.model.BatteryStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class ObserveClockAccessoriesUseCaseTest {

    private val batteryFlow = MutableStateFlow(BatteryStatus(percent = 64, isCharging = false))
    private val batteryRepository = mock(BatteryRepository::class.java)
        .also { `when`(it.observeBatteryStatus()).thenReturn(batteryFlow) }
    private val nextAlarmFlow = MutableStateFlow<Long?>(null)
    private val nextAlarmRepository = mock(NextAlarmRepository::class.java)
        .also { `when`(it.observeNextAlarmMillis()).thenReturn(nextAlarmFlow) }

    private val useCase = ObserveClockAccessoriesUseCase(batteryRepository, nextAlarmRepository, mock(StepsRepository::class.java), mock(UsageRepository::class.java), mock(WaterRepository::class.java))

    @Test
    fun `combines the current battery and next-alarm readings`() = runTest {
        // Given a battery reading and no alarm set
        // When observing accessories
        val result = useCase().first { it.batteryPercent != null }

        // Then the combined state reflects both, unmodified
        assertEquals(ClockAccessoryState(nextAlarmMillis = null, batteryPercent = 64, isCharging = false), result)
    }

    @Test
    fun `reports no battery percent until a reading arrives`() = runTest {
        // Given a battery source that has not emitted a reading yet
        val silent = MutableSharedFlow<BatteryStatus>()
        `when`(batteryRepository.observeBatteryStatus()).thenReturn(silent)

        // When observing accessories
        val first = useCase().first()

        // Then the battery is unknown, not 0%
        assertEquals(null, first.batteryPercent)
    }

    @Test
    fun `reflects a set next alarm`() = runTest {
        // Given a next alarm is set
        nextAlarmFlow.value = 999_000L

        // When observing accessories
        val result = useCase().first { it.batteryPercent != null }

        // Then it's carried through into the combined state
        assertEquals(999_000L, result.nextAlarmMillis)
    }

    @Test
    fun `reflects charging state`() = runTest {
        // Given the device is charging at a low level
        batteryFlow.value = BatteryStatus(percent = 15, isCharging = true)

        // When observing accessories
        val result = useCase().first { it.batteryPercent != null }

        // Then both the percent and charging flag are carried through
        assertEquals(15, result.batteryPercent)
        assertEquals(true, result.isCharging)
    }

    @Test
    fun `activity items are empty until a clock asks for them`() = runTest {
        // Given nothing is demanded
        val result = useCase(flowOf(ExtraAccessoryDemand())).first { it.batteryPercent != null }

        // Then no item has a value
        assertEquals(null, result.steps)
        assertEquals(null, result.water)
        assertEquals(null, result.screenTimeMinutes)
    }

    @Test
    fun `water is read once a clock shows it`() = runTest {
        // Given a water tally and a clock that shows water
        val water = mock(WaterRepository::class.java).also { `when`(it.observe()).thenReturn(flowOf(WaterState(3, 8))) }
        val withWater = ObserveClockAccessoriesUseCase(batteryRepository, nextAlarmRepository, mock(StepsRepository::class.java), mock(UsageRepository::class.java), water)

        // When observing with water demanded
        val result = withWater(flowOf(ExtraAccessoryDemand(water = true))).first { it.water != null }

        // Then the tally is carried through
        assertEquals(WaterState(3, 8), result.water)
    }
}
