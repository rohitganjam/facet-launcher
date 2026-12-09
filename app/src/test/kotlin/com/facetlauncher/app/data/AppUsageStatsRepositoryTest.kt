package com.facetlauncher.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUsageStatsRepositoryTest {

    private fun resumed(pkg: String) = AppUsageEvent(pkg, resumed = true)

    @Test
    fun `an app is opened when it comes to the front from another app`() {
        // Given chat, then maps, then chat again
        val events = listOf(resumed("chat"), resumed("maps"), resumed("chat"))

        // Then chat was opened twice and maps once
        assertEquals(mapOf("chat" to 2, "maps" to 1), countOpens(events))
    }

    @Test
    fun `moving between an app's own screens is not another open`() {
        // Given three screens of chat in a row
        val events = listOf(resumed("chat"), resumed("chat"), resumed("chat"))

        // Then it counts once
        assertEquals(mapOf("chat" to 1), countOpens(events))
    }

    @Test
    fun `events that are not a resume are ignored and no events give no opens`() {
        assertEquals(mapOf("chat" to 1), countOpens(listOf(AppUsageEvent("maps", resumed = false), resumed("chat"))))
        assertEquals(emptyMap<String, Int>(), countOpens(emptyList()))
    }

    @Test
    fun `the last time an app came to the front is its latest resume, whatever order the events arrive in`() {
        // Given chat resumed at 30 and 10, maps at 20, and a pause that is not a resume
        val events = listOf(
            AppUsageEvent("chat", resumed = true, time = 10), AppUsageEvent("maps", resumed = true, time = 20),
            AppUsageEvent("chat", resumed = true, time = 30), AppUsageEvent("maps", resumed = false, time = 99),
        )

        // Then each package has its latest resume
        assertEquals(mapOf("chat" to 30L, "maps" to 20L), lastResumed(events))
    }
}
