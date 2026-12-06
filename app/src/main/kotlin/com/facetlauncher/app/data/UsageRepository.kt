package com.facetlauncher.app.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import com.facetlauncher.app.data.di.IoDispatcher

/** How long the screen was on today and how many times it was unlocked. */
data class UsageSummary(val screenOnMinutes: Int, val unlocks: Int)

/** One usage event reduced to what the summary reads: its [type] (a [UsageEvents.Event] constant) and [time] in epoch millis. */
data class UsageEvent(val type: Int, val time: Long)

/** The summary of [events] (oldest first) between [start] and [now]: screen-on time from the interactive events, unlocks from the keyguard-hidden ones. */
fun summarizeUsage(events: List<UsageEvent>, start: Long, now: Long): UsageSummary {
    val screenOnMillis = screenOnIntervals(events, start, now).sumOf { it.last - it.first }
    return UsageSummary((screenOnMillis / MILLIS_PER_MINUTE).toInt(), events.count { it.type == UsageEvents.Event.KEYGUARD_HIDDEN })
}

/** Today's usage hour by hour: index 0 is the hour from [start], and a day has 24. */
data class UsageDetail(
    val summary: UsageSummary,
    val unlocksByHour: List<Int>,
    val screenMinutesByHour: List<Int>,
    val firstUnlock: Long?,
    val lastUnlock: Long?,
)

/** [summarizeUsage] plus the hourly split, from the same [events]. */
fun summarizeUsageDetail(events: List<UsageEvent>, start: Long, now: Long): UsageDetail {
    val unlockTimes = events.filter { it.type == UsageEvents.Event.KEYGUARD_HIDDEN }.map { it.time }
    val unlocks = IntArray(HOURS_PER_DAY)
    unlockTimes.forEach { unlocks[hourOf(it, start)]++ }
    val screenMillis = LongArray(HOURS_PER_DAY)
    for (interval in screenOnIntervals(events, start, now)) {
        var from = interval.first
        while (from < interval.last) {
            val hour = hourOf(from, start)
            val hourEnd = if (hour == HOURS_PER_DAY - 1) interval.last else minOf(interval.last, start + (hour + 1) * MILLIS_PER_HOUR)
            screenMillis[hour] += hourEnd - from
            from = hourEnd
        }
    }
    return UsageDetail(
        summary = summarizeUsage(events, start, now),
        unlocksByHour = unlocks.toList(),
        screenMinutesByHour = screenMillis.map { (it / MILLIS_PER_MINUTE).toInt() },
        firstUnlock = unlockTimes.minOrNull(),
        lastUnlock = unlockTimes.maxOrNull(),
    )
}

private fun hourOf(time: Long, start: Long): Int = ((time - start) / MILLIS_PER_HOUR).toInt().coerceIn(0, HOURS_PER_DAY - 1)

/** The spans the screen was on, as `first..last` millis. */
private fun screenOnIntervals(events: List<UsageEvent>, start: Long, now: Long): List<LongRange> {
    val intervals = mutableListOf<LongRange>()
    var onSince: Long? = null
    var sawScreenEvent = false
    for (event in events) {
        when (event.type) {
            UsageEvents.Event.SCREEN_INTERACTIVE -> {
                sawScreenEvent = true
                if (onSince == null) onSince = event.time
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                // The first event being "off" means the screen was already on at the start of the day.
                val since = onSince ?: if (!sawScreenEvent) start else null
                if (since != null) intervals += since..event.time
                sawScreenEvent = true
                onSince = null
            }
        }
    }
    onSince?.let { intervals += it..now }
    return intervals
}

private const val HOURS_PER_DAY = 24
private const val MILLIS_PER_HOUR = 3_600_000L
private const val MILLIS_PER_MINUTE = 60_000L

/**
 * The clock's screen time and unlocks items, from the system's usage events — read on this phone only, once a minute while
 * something shows them. Needs "Usage access", a special access the user turns on in system Settings; [isGranted] is false until then.
 */
@Singleton
class UsageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    fun isGranted(): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }

    fun observeToday(): Flow<UsageSummary> = observeDetail().map { it.summary }.distinctUntilChanged()

    /** Today's usage with its hourly split, once a minute. */
    fun observeDetail(): Flow<UsageDetail> =
        minuteTicker().map { today() }.flowOn(ioDispatcher).distinctUntilChanged()

    private fun today(): UsageDetail {
        val now = System.currentTimeMillis()
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return summarizeUsageDetail(emptyList(), start, now)
        val events = buildList {
            val stream = manager.queryEvents(start, now)
            val event = UsageEvents.Event()
            while (stream.hasNextEvent()) {
                stream.getNextEvent(event)
                add(UsageEvent(event.eventType, event.timeStamp))
            }
        }
        return summarizeUsageDetail(events, start, now)
    }
}
