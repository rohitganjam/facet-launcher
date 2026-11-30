package com.facetlauncher.app.domain

import android.os.UserHandle
import com.facetlauncher.app.data.AppRepository
import com.facetlauncher.app.data.HiddenAppRepository
import com.facetlauncher.app.data.model.AppProfile
import com.facetlauncher.app.data.model.BackupHiddenApp
import com.facetlauncher.app.data.model.vaultKey
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HiddenAppsBackupUseCaseTest {

    private val personal: UserHandle = mock(UserHandle::class.java)
    private val hidden: HiddenAppRepository = mock(HiddenAppRepository::class.java)
    private val apps: AppRepository = mock(AppRepository::class.java).also {
        `when`(it.handlesFor(AppProfile.PERSONAL)).thenReturn(listOf(personal))
    }
    private val useCase = HiddenAppsBackupUseCase(hidden, apps)

    @Test
    fun `export saves each hidden app by its profile, skipping a profile that is gone`() = runTest {
        // Given a facet hiding an app of this profile and one of a removed profile
        `when`(hidden.observe(1L)).thenReturn(flowOf(setOf(vaultKey("com.example.chat", personal.hashCode()), vaultKey("com.example.gone", -5))))

        // When exporting
        val entries = useCase.export(1L)

        // Then only the first is saved, under its profile
        assertEquals(listOf(BackupHiddenApp("com.example.chat", "PERSONAL")), entries)
    }

    @Test
    fun `restore hides the apps whose profile is on this device`() = runTest {
        // When restoring an entry for this device's profile and one for a Work Profile it does not have
        useCase.restore(2L, listOf(BackupHiddenApp("com.example.chat", "PERSONAL"), BackupHiddenApp("com.example.mail", "WORK")))

        // Then only the first is hidden
        verify(hidden).hide(2L, listOf(vaultKey("com.example.chat", personal.hashCode())))
    }
}
