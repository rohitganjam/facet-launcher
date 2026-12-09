package com.facetlauncher.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WaterRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var day = LocalDate.of(2026, 12, 5)
    private val repository by lazy {
        WaterRepository(PreferenceDataStoreFactory.create(produceFile = { tempFolder.newFile("water.preferences_pb") }), { day })
    }

    @Test
    fun `starts with no glasses and the default goal`() = runTest {
        assertEquals(WaterState(0, WaterRepository.DEFAULT_GOAL), repository.observe().first())
    }

    @Test
    fun `adding glasses counts up and removing never goes below zero`() = runTest {
        // Given two glasses added
        repository.addGlass()
        repository.addGlass()
        assertEquals(2, repository.observe().first().glasses)

        // When removing more than there are
        repeat(3) { repository.removeGlass() }

        // Then the count stops at zero
        assertEquals(0, repository.observe().first().glasses)
    }

    @Test
    fun `the tally starts again the next day and keeps the goal`() = runTest {
        // Given a goal of 10 and three glasses today
        repository.setGoal(10)
        repeat(3) { repository.addGlass() }

        // When the day changes
        day = day.plusDays(1)

        // Then no glasses are counted but the goal stays
        assertEquals(WaterState(0, 10), repository.observe().first())
    }

    @Test
    fun `the goal is kept within sensible limits`() = runTest {
        repository.setGoal(500)
        assertEquals(WaterRepository.MAX_GOAL, repository.observe().first().goal)
    }

    @Test
    fun `the goal can be observed on its own`() = runTest {
        // Given a changed goal
        repository.setGoal(12)

        // Then it is what the goal flow reports
        assertEquals(12, repository.observeGoal().first())
    }
}
