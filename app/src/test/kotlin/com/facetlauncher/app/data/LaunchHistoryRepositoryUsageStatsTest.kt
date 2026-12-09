package com.facetlauncher.app.data

import android.os.UserHandle
import com.facetlauncher.app.data.local.AppLaunchCount
import com.facetlauncher.app.data.local.AppLaunchEntity
import com.facetlauncher.app.data.local.LaunchHistoryDao
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.vaultKey
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/** Recents, Most used and search counts while Usage access is on: Android's statistics for the owner profile, Facet's own record otherwise. */
class LaunchHistoryRepositoryUsageStatsTest {

    private val now: Instant = Instant.parse("2026-11-15T10:00:00Z")
    private val owner: UserHandle = mock(UserHandle::class.java)
    private val work: UserHandle = mock(UserHandle::class.java)
    private val ownerId = owner.hashCode()

    private val dao: LaunchHistoryDao = mock(LaunchHistoryDao::class.java)
    private val appRepository: AppRepository = mock(AppRepository::class.java)
    private val usageStats: AppUsageStatsRepository = mock(AppUsageStatsRepository::class.java)

    private fun app(name: String, user: UserHandle = owner) =
        AppInfo(packageName = "com.example.$name", activityName = ".Main", label = name, icon = null, profile = AppProfile.PERSONAL, userHandle = user)

    private val chat = app("chat")
    private val maps = app("maps")
    private val notes = app("notes")
    private val workMail = app("mail", work)

    private fun snapshot(
        lastUsed: Map<String, Long> = emptyMap(),
        foreground: Map<String, Long> = emptyMap(),
        opens: Map<String, Int> = emptyMap(),
    ) = AppUsageSnapshot(ownerId, lastUsed, foreground, opens)

    private fun launch(app: AppInfo, at: Long) = AppLaunchEntity(app.packageName, app.activityName, app.userHandle.hashCode(), at)

    private fun TestScope.repository() =
        LaunchHistoryRepository(dao, appRepository, Clock.fixed(now, ZoneOffset.UTC), StandardTestDispatcher(testScheduler), appUsageStats = usageStats)

    private suspend fun givenInstalled(vararg apps: AppInfo) = `when`(appRepository.getInstalledApps()).thenReturn(apps.toList())

    @Test
    fun `recents follow the usage statistics when access is on, including apps opened outside Facet`() = runTest {
        // Given Facet only ever saw chat opened, but Android saw maps opened more recently by other means
        givenInstalled(chat, maps, notes)
        `when`(dao.lastLaunches()).thenReturn(listOf(launch(chat, 5)))
        `when`(usageStats.snapshot()).thenReturn(snapshot(lastUsed = mapOf(chat.packageName to 100L, maps.packageName to 300L, notes.packageName to 200L)))

        // When recents are read
        val recents = repository().getRecentApps(limit = 3)

        // Then they are in Android's order
        assertEquals(listOf(maps, notes, chat), recents)
    }

    @Test
    fun `recents use Facet's own record without access`() = runTest {
        // Given no statistics
        givenInstalled(chat, maps)
        `when`(dao.lastLaunches()).thenReturn(listOf(launch(maps, 20), launch(chat, 10)))
        `when`(usageStats.snapshot()).thenReturn(null)

        // Then the own order stands
        assertEquals(listOf(maps, chat), repository().getRecentApps(limit = 2))
    }

    @Test
    fun `recents fall back to Facet's record when the statistics name no installed app`() = runTest {
        // Given access on but statistics only for an app that is not installed
        givenInstalled(chat)
        `when`(dao.lastLaunches()).thenReturn(listOf(launch(chat, 10)))
        `when`(usageStats.snapshot()).thenReturn(snapshot(lastUsed = mapOf("com.example.gone" to 99L)))

        // Then the own record is used
        assertEquals(listOf(chat), repository().getRecentApps(limit = 3))
    }

    @Test
    fun `a Work Profile app keeps its own time and sorts among the statistics`() = runTest {
        // Given statistics for chat only, and Facet's record for the work mail
        givenInstalled(chat, workMail)
        `when`(dao.lastLaunches()).thenReturn(listOf(launch(workMail, 500)))
        `when`(usageStats.snapshot()).thenReturn(snapshot(lastUsed = mapOf(chat.packageName to 100L)))

        // Then the more recent own launch comes first
        assertEquals(listOf(workMail, chat), repository().getRecentApps(limit = 2))
    }

    @Test
    fun `excluded apps stay out of usage recents`() = runTest {
        givenInstalled(chat, maps)
        `when`(dao.lastLaunches()).thenReturn(emptyList())
        `when`(usageStats.snapshot()).thenReturn(snapshot(lastUsed = mapOf(chat.packageName to 100L, maps.packageName to 300L)))

        val recents = repository().getRecentApps(limit = 2, excluded = setOf(maps.vaultKey))

        assertEquals(listOf(chat), recents)
    }

    @Test
    fun `most used ranks by time in the foreground when access is on, with the work apps after`() = runTest {
        // Given maps used longest, then chat, and a work app only in Facet's record
        givenInstalled(chat, maps, workMail)
        `when`(dao.lastLaunches()).thenReturn(emptyList())
        `when`(dao.launchCountsSince(org.mockito.ArgumentMatchers.anyLong())).thenReturn(listOf(AppLaunchCount(workMail.packageName, workMail.activityName, workMail.userHandle.hashCode(), 9)))
        `when`(usageStats.snapshot()).thenReturn(snapshot(foreground = mapOf(chat.packageName to 1_000L, maps.packageName to 5_000L)))

        // When most used is read
        val mostUsed = repository().getMostUsedApps(limit = 5)

        // Then the statistics' apps come first by time, then the work app
        assertEquals(listOf(maps, chat, workMail), mostUsed)
    }

    @Test
    fun `last used timestamps take the later of Facet's launch and Android's time`() = runTest {
        `when`(dao.lastLaunches()).thenReturn(listOf(launch(chat, 400), launch(maps, 10)))
        `when`(usageStats.snapshot()).thenReturn(snapshot(lastUsed = mapOf(chat.packageName to 100L, maps.packageName to 90L, notes.packageName to 70L)))

        assertEquals(
            mapOf(chat.packageName to 400L, maps.packageName to 90L, notes.packageName to 70L),
            repository().getLastUsedTimestamps(),
        )
    }

    @Test
    fun `search open counts come from the usage events for the owner profile's apps`() = runTest {
        // Given Facet counted 4 chat opens, but Android saw 11 chat opens and 3 maps opens
        givenInstalled(chat, maps)
        `when`(dao.observeSearchPicks()).thenReturn(flowOf(emptyList()))
        `when`(dao.observeLaunchCountsSince(org.mockito.ArgumentMatchers.anyLong())).thenReturn(flowOf(listOf(AppLaunchCount(chat.packageName, chat.activityName, ownerId, 4))))
        `when`(usageStats.snapshot()).thenReturn(snapshot(opens = mapOf(chat.packageName to 11, maps.packageName to 3)))

        // When the signals are read
        val signals = repository().observeSearchSignals().first()

        // Then Android's counts win
        assertEquals(mapOf(chat.listKey to 11, maps.listKey to 3), signals.launchCounts)
    }
}
