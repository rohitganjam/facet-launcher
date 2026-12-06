package com.facetlauncher.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.facetlauncher.app.data.di.ActivityDataStore
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Glasses of water drunk today against the daily [goal]. */
data class WaterState(val glasses: Int, val goal: Int)

/**
 * The water tally behind the clock's water item: one number a day that starts again at midnight, and a goal. Kept on the phone
 * only. A tap on the item adds a glass; [removeGlass] takes one back.
 */
@Singleton
class WaterRepository internal constructor(
    private val store: DataStore<Preferences>,
    private val today: () -> LocalDate,
) {
    @Inject constructor(@ActivityDataStore store: DataStore<Preferences>) : this(store, { LocalDate.now() })

    fun observe(): Flow<WaterState> =
        combine(store.data, minuteTicker()) { prefs, _ -> prefs.toState(today().toEpochDay()) }.distinctUntilChanged()

    fun observeGoal(): Flow<Int> = store.data.map { it[GOAL] ?: DEFAULT_GOAL }.distinctUntilChanged()

    suspend fun addGlass() = change(+1)

    suspend fun removeGlass() = change(-1)

    suspend fun setGoal(goal: Int) {
        store.edit { it[GOAL] = goal.coerceIn(MIN_GOAL, MAX_GOAL) }
    }

    private suspend fun change(delta: Int) {
        val day = today().toEpochDay()
        store.edit { prefs ->
            val current = prefs.toState(day).glasses
            prefs[DAY] = day
            prefs[GLASSES] = (current + delta).coerceAtLeast(0)
        }
    }

    private fun Preferences.toState(day: Long) =
        WaterState(glasses = if (this[DAY] == day) this[GLASSES] ?: 0 else 0, goal = this[GOAL] ?: DEFAULT_GOAL)

    companion object {
        const val DEFAULT_GOAL = 8
        const val MIN_GOAL = 1
        const val MAX_GOAL = 30
        private val DAY = longPreferencesKey("water_day")
        private val GLASSES = intPreferencesKey("water_glasses")
        private val GOAL = intPreferencesKey("water_goal")
    }
}
