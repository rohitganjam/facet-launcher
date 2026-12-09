package com.facetlauncher.app.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito

class StepsHoursTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var day = LocalDate.of(2026, 10, 22)
    private var hour = 8

    private fun repository() = StepsRepository(
        Mockito.mock(Context::class.java),
        PreferenceDataStoreFactory.create(produceFile = { tempFolder.newFile("steps.preferences_pb") }),
        { day },
        { hour },
    )

    @Test
    fun `steps taken between readings land in the hour they were read`() = runTest {
        // Given readings in two different hours
        val steps = repository()
        steps.record(1_000)
        steps.record(1_300)
        hour = 9
        steps.record(1_450)

        // Then each hour holds its own gain, and the first reading counts for nothing
        val hours = steps.observeHours().first()
        assertEquals(300, hours[8])
        assertEquals(150, hours[9])
        assertEquals(24, hours.size)
    }

    @Test
    fun `a new day starts the hours again`() = runTest {
        // Given steps on one day and a reading on the next
        val steps = repository()
        steps.record(1_000)
        steps.record(1_500)
        day = day.plusDays(1)
        steps.record(1_600)

        // Then yesterday's hours are gone
        assertEquals(List(24) { 0 }, steps.observeHours().first())
    }

    @Test
    fun `no readings gives 24 empty hours`() = runTest {
        assertEquals(List(24) { 0 }, repository().observeHours().first())
    }
}
