package com.facetlauncher.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.facetlauncher.app.data.di.ActivityDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Today's steps from the running total of the phone's step counter, which counts since boot. [baseline] is the total at the
 * first reading of [day], [carry] the steps before the last restart, and [last] the latest total.
 */
data class StepsDay(val day: Long, val baseline: Long, val carry: Int, val last: Long) {
    val steps: Int get() = carry + (last - baseline).toInt()

    /** The day after a reading of [total] on [today]: a new day starts from it, and a total below the last one means the phone restarted. */
    fun advance(today: Long, total: Long): StepsDay = when {
        today != day -> StepsDay(today, total, 0, total)
        total < last -> StepsDay(day, total, steps, total)
        else -> copy(last = total)
    }
}

/**
 * The clock's steps item: the step counter sensor, read only while something asks for it. Needs the activity recognition
 * permission. The sensor reports only a running total, so each day's start is kept here. The first day starts at the first reading,
 * so steps taken before the item was switched on are not counted.
 */
@Singleton
class StepsRepository internal constructor(
    private val context: Context,
    private val store: DataStore<Preferences>,
    private val today: () -> LocalDate,
) {
    @Inject constructor(@ApplicationContext context: Context, @ActivityDataStore store: DataStore<Preferences>) :
        this(context, store, { LocalDate.now() })

    fun isGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** Whether the phone has a step counter at all. */
    fun isAvailable(): Boolean = sensorManager()?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    /** Today's steps, or nothing when there is no sensor or permission. */
    fun observeToday(): Flow<Int> {
        if (!isGranted() || !isAvailable()) return flowOf()
        val readings = sensorReadings().onEach { total -> record(total) }
        val stored = combine(store.data, minuteTicker()) { prefs, _ -> prefs }
        return combine(readings, stored) { _, prefs ->
            prefs.toDay()?.takeIf { it.day == today().toEpochDay() }?.steps ?: 0
        }.distinctUntilChanged()
    }

    private suspend fun record(total: Long) {
        val day = today().toEpochDay()
        store.edit { prefs -> prefs.toDay().let { (it?.advance(day, total) ?: StepsDay(day, total, 0, total)).writeTo(prefs) } }
    }

    private fun sensorReadings(): Flow<Long> = callbackFlow {
        val manager = sensorManager()
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (manager == null || sensor == null) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(event.values[0].toLong())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        awaitClose { manager.unregisterListener(listener) }
    }

    private fun sensorManager() = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private fun Preferences.toDay(): StepsDay? {
        val day = this[DAY]
        val baseline = this[BASELINE]
        val last = this[LAST]
        return if (day == null || baseline == null || last == null) null else StepsDay(day, baseline, this[CARRY] ?: 0, last)
    }

    private fun StepsDay.writeTo(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        prefs[DAY] = day
        prefs[BASELINE] = baseline
        prefs[CARRY] = carry
        prefs[LAST] = last
    }

    private companion object {
        val DAY = longPreferencesKey("steps_day")
        val BASELINE = longPreferencesKey("steps_baseline")
        val CARRY = intPreferencesKey("steps_carry")
        val LAST = longPreferencesKey("steps_last")
    }
}
