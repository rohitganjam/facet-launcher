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
    var onSince: Long? = null
    var screenOnMillis = 0L
    var sawScreenEvent = false
    var unlocks = 0
    for (event in events) {
        when (event.type) {
            UsageEvents.Event.SCREEN_INTERACTIVE -> {
                sawScreenEvent = true
                if (onSince == null) onSince = event.time
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                // The first event being "off" means the screen was already on at the start of the day.
                val since = onSince ?: if (!sawScreenEvent) start else null
                if (since != null) screenOnMillis += event.time - since
                sawScreenEvent = true
                onSince = null
            }
            UsageEvents.Event.KEYGUARD_HIDDEN -> unlocks++
        }
    }
    onSince?.let { screenOnMillis += now - it }
    return UsageSummary((screenOnMillis / MILLIS_PER_MINUTE).toInt(), unlocks)
}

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

    fun observeToday(): Flow<UsageSummary> =
        minuteTicker().map { today() }.flowOn(ioDispatcher).distinctUntilChanged()

    private fun today(): UsageSummary {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return UsageSummary(0, 0)
        val now = System.currentTimeMillis()
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val events = buildList {
            val stream = manager.queryEvents(start, now)
            val event = UsageEvents.Event()
            while (stream.hasNextEvent()) {
                stream.getNextEvent(event)
                add(UsageEvent(event.eventType, event.timeStamp))
            }
        }
        return summarizeUsage(events, start, now)
    }
}
