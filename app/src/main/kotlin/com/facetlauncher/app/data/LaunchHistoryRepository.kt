package com.facetlauncher.app.data

import com.facetlauncher.app.data.di.DefaultDispatcher
import com.facetlauncher.app.data.local.AppLaunchCount
import com.facetlauncher.app.data.local.LaunchHistoryDao
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.FACET_LAUNCHER_PACKAGE_NAME
import com.facetlauncher.app.data.model.SearchSignals
import com.facetlauncher.app.data.model.vaultKey
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Facet's own record of which apps are opened from it, the source of Recents, Most used, the pickers' Last used sort and search
 * ranking. It never leaves the device and needs no permission. Private Space launches are not recorded.
 *
 * While Usage access is on the reads below use Android's usage statistics instead ([AppUsageStatsRepository]), which also see
 * apps opened any other way, for the apps of the profile the launcher runs in. A Work Profile app has no statistics, so it
 * stays on Facet's own record. Without the access, or with no statistics yet, everything is as it was.
 */
@Singleton
class LaunchHistoryRepository @Inject constructor(
    private val dao: LaunchHistoryDao,
    private val appRepository: AppRepository,
    private val clock: Clock,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    // Defaulted so tests that don't cover the vault needn't build one; Hilt always supplies it.
    private val appVaultRepository: AppVaultRepository? = null,
    private val appUsageStats: AppUsageStatsRepository? = null,
) {
    suspend fun recordLaunch(app: AppInfo) {
        if (!isRecorded(app) || isVaulted(app)) return
        val today = today()
        dao.recordLaunch(
            packageName = app.packageName,
            activityName = app.activityName,
            userId = app.userHandle.hashCode(),
            at = clock.millis(),
            epochDay = today,
            keepDaysFrom = today - MOST_USED_WINDOW_DAYS + 1,
        )
    }

    /** [normalizedQuery] is the query as search matches it, so "Maps " and "maps" count as one. */
    suspend fun recordSearchPick(normalizedQuery: String, app: AppInfo) {
        if (normalizedQuery.isBlank() || !isRecorded(app) || isVaulted(app)) return
        dao.recordPick(normalizedQuery, app.packageName, app.activityName, app.userHandle.hashCode(), clock.millis(), MAX_SEARCH_PICKS)
    }

    /** [excluded] `vaultKey`s are left out before [limit] is applied, so the next apps fill their places. */
    suspend fun getRecentApps(limit: Int, excluded: Set<String> = emptySet()): List<AppInfo> = withContext(defaultDispatcher) {
        val installed = installedByKey().filterValues { it.vaultKey !in excluded }
        val launches = dao.lastLaunches()
        val ownRecents = launches.mapNotNull { installed[key(it.packageName, it.activityName, it.userId)] }
        val usage = appUsageStats?.snapshot() ?: return@withContext ownRecents.take(limit)
        // Statistics give a time for the owner profile's apps, Facet's record for the others, so one sort covers both.
        val ownTimes = launches.associate { key(it.packageName, it.activityName, it.userId) to it.lastLaunchedAt }
        installed.values
            .map { app -> app to (if (app.isOwnedBy(usage)) usage.lastUsed[app.packageName] else ownTimes[app.listKey]) }
            .filter { (_, time) -> (time ?: 0L) > 0L }
            .sortedByDescending { (_, time) -> time }
            .map { (app, _) -> app }
            .distinctBy { it.packageName to it.userHandle.hashCode() }
            .ifEmpty { ownRecents }
            .take(limit)
    }

    /**
     * Most launches in the last [MOST_USED_WINDOW_DAYS] days first; ties go to the most recently opened. With Usage access on, the
     * apps with statistics come first by time in the foreground over the same days, then the others in that order.
     */
    suspend fun getMostUsedApps(limit: Int, excluded: Set<String> = emptySet()): List<AppInfo> = withContext(defaultDispatcher) {
        val installed = installedByKey().filterValues { it.vaultKey !in excluded }
        val lastLaunched = dao.lastLaunches().associate { key(it.packageName, it.activityName, it.userId) to it.lastLaunchedAt }
        val ownRanking = dao.launchCountsSince(windowStart())
            .map { it.key() to it.total }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenByDescending { lastLaunched[it.first] ?: 0L })
            .mapNotNull { (key, _) -> installed[key] }
        val usage = appUsageStats?.snapshot() ?: return@withContext ownRanking.take(limit)
        val byUsage = installed.values
            .filter { it.isOwnedBy(usage) && (usage.foregroundMs[it.packageName] ?: 0L) > 0L }
            .sortedWith(compareByDescending<AppInfo> { usage.foregroundMs[it.packageName] }.thenByDescending { usage.lastUsed[it.packageName] ?: 0L })
            .distinctBy { it.packageName to it.userHandle.hashCode() }
        if (byUsage.isEmpty()) ownRanking.take(limit) else (byUsage + ownRanking.filterNot { it.isOwnedBy(usage) }).take(limit)
    }

    /** When each package was last opened, across its activities and profiles; a package never opened is absent. With Usage access on, Android's time counts too, so an app opened some other way shows its real time. */
    suspend fun getLastUsedTimestamps(): Map<String, Long> {
        val own = dao.lastLaunches().groupBy { it.packageName }.mapValues { (_, launches) -> launches.maxOf { it.lastLaunchedAt } }
        val usage = appUsageStats?.snapshot() ?: return own
        return (own.keys + usage.lastUsed.keys).associateWith { maxOf(own[it] ?: 0L, usage.lastUsed[it] ?: 0L) }
    }

    /** Emits now and after every change to Facet's record of launches. Android's usage statistics have no such signal. */
    fun observeLaunches(): Flow<Unit> = dao.observeLaunchCountsSince(windowStart()).map { }

    /** With Usage access on, the open counts of the owner profile's apps come from Android's usage events in place of Facet's own. */
    fun observeSearchSignals(): Flow<SearchSignals> = combine(dao.observeSearchPicks(), dao.observeLaunchCountsSince(windowStart())) { picks, counts ->
        val ownCounts = counts.associate { it.key() to it.total }
        val usage = appUsageStats?.snapshot()
        val usageCounts = usage?.let { snapshot ->
            installedByKey().values.filter { it.isOwnedBy(snapshot) }.mapNotNull { app -> snapshot.opens[app.packageName]?.let { app.listKey to it } }.toMap()
        }.orEmpty()
        SearchSignals(
            picks = picks.groupBy { it.query }.mapValues { (_, rows) -> rows.associate { key(it.packageName, it.activityName, it.userId) to it.count } },
            launchCounts = ownCounts + usageCounts,
        )
    }

    suspend fun removeByPackage(packageName: String, userId: Int) = dao.removeByPackage(packageName, userId)

    suspend fun removeByUserId(userId: Int) = dao.removeByUserId(userId)

    /** Opening an app from the App Vault leaves no trace in Recents, Most used or search ranking. */
    private suspend fun isVaulted(app: AppInfo) = appVaultRepository?.vaultedKeys?.first()?.contains(app.vaultKey) == true

    private fun AppInfo.isOwnedBy(usage: AppUsageSnapshot) = userHandle.hashCode() == usage.ownerUserId

    private fun isRecorded(app: AppInfo) = app.profile != AppProfile.PRIVATE && app.packageName != FACET_LAUNCHER_PACKAGE_NAME

    private suspend fun installedByKey(): Map<String, AppInfo> =
        appRepository.getInstalledApps().filter { isRecorded(it) }.associateBy { it.listKey }

    private fun today(): Long = LocalDate.now(clock).toEpochDay()

    private fun windowStart(): Long = today() - MOST_USED_WINDOW_DAYS + 1

    private fun AppLaunchCount.key() = key(packageName, activityName, userId)

    private fun key(packageName: String, activityName: String, userId: Int) = "$packageName/$activityName/$userId"

    companion object {
        /** Most used counts launches over this many days, today included. */
        const val MOST_USED_WINDOW_DAYS = 30L
        const val MAX_SEARCH_PICKS = 500
    }
}
