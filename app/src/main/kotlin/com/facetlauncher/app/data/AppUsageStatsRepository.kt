package com.facetlauncher.app.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.facetlauncher.app.data.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * What Android's usage statistics say about each app over the last [WINDOW_DAYS] days, by package. [ownerUserId] is the user the
 * statistics belong to: Android only reports the profile the launcher runs in, so a Work Profile app has no entry here.
 */
data class AppUsageSnapshot(
    val ownerUserId: Int,
    /** When each package was last in the foreground. */
    val lastUsed: Map<String, Long>,
    /** How long each package was in the foreground. */
    val foregroundMs: Map<String, Long>,
    /** How many times each package was brought to the front, over the part of the window Android still keeps events for. */
    val opens: Map<String, Int>,
) {
    val isEmpty: Boolean get() = lastUsed.isEmpty() && foregroundMs.isEmpty() && opens.isEmpty()
}

/** One usage event reduced to what the opens count needs. */
internal data class AppUsageEvent(val packageName: String, val resumed: Boolean, val time: Long = 0L)

/** An app is opened when it comes to the front from another one; going back and forth between its own screens is not an open. */
internal fun countOpens(events: List<AppUsageEvent>): Map<String, Int> {
    val opens = mutableMapOf<String, Int>()
    var front: String? = null
    for (event in events) {
        if (!event.resumed || event.packageName == front) continue
        front = event.packageName
        opens[event.packageName] = (opens[event.packageName] ?: 0) + 1
    }
    return opens
}

/** When each package last came to the front. Android's own "last time used" in the aggregate comes from whichever time bucket it merged last, so the order of apps cannot rely on it. */
internal fun lastResumed(events: List<AppUsageEvent>): Map<String, Long> {
    val last = mutableMapOf<String, Long>()
    for (event in events) if (event.resumed && event.time > (last[event.packageName] ?: 0L)) last[event.packageName] = event.time
    return last
}

/**
 * Per-app usage from Android's usage statistics, for Recents, Most used and search ranking while Usage access is on. Without
 * the access [snapshot] is `null` and the callers use Facet's own record ([LaunchHistoryRepository]). Reads only this device
 * and stores nothing.
 */
@Singleton
class AppUsageStatsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val usageRepository: UsageRepository,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun snapshot(): AppUsageSnapshot? {
        if (!usageRepository.isGranted()) return null
        return withContext(ioDispatcher) { runCatching { read() }.getOrNull() }
    }

    private fun read(): AppUsageSnapshot? {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val end = clock.millis()
        val begin = end - TimeUnit.DAYS.toMillis(WINDOW_DAYS)
        val stats = manager.queryAndAggregateUsageStats(begin, end)
        val events = buildList {
            val stream = manager.queryEvents(begin, end)
            val event = UsageEvents.Event()
            while (stream.hasNextEvent()) {
                stream.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) add(AppUsageEvent(event.packageName, resumed = true, time = event.timeStamp))
            }
        }
        return AppUsageSnapshot(
            ownerUserId = Process.myUserHandle().hashCode(),
            // Events are exact but only kept for a few days; an app with none there falls back to the aggregate's rougher time.
            lastUsed = stats.mapValues { it.value.lastTimeUsed }.filterValues { it > 0L } + lastResumed(events),
            foregroundMs = stats.mapValues { it.value.totalTimeInForeground }.filterValues { it > 0L },
            opens = countOpens(events),
        ).takeUnless { it.isEmpty }
    }

    companion object {
        /** The same window as Most used. */
        const val WINDOW_DAYS = LaunchHistoryRepository.MOST_USED_WINDOW_DAYS
    }
}
