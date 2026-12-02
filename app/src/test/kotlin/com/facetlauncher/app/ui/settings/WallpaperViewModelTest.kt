package com.facetlauncher.app.ui.settings

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.WallpaperCopyRepository
import com.facetlauncher.app.data.WallpaperRepository
import com.facetlauncher.app.data.model.HomeWallpaper
import com.facetlauncher.app.data.model.OtherScreenPromptKind
import com.facetlauncher.app.data.model.ScreenCopy
import com.facetlauncher.app.data.model.ScreenSize
import com.facetlauncher.app.data.model.promptKey
import com.facetlauncher.app.domain.FakeDailyWallpaperRepository
import com.facetlauncher.app.domain.NoteManualWallpaperUseCase
import com.facetlauncher.app.domain.ObserveWallpaperScreensUseCase
import com.facetlauncher.app.domain.RemoveWallpaperCopyUseCase
import com.facetlauncher.app.domain.dailyTestClock
import com.facetlauncher.app.domain.SetWallpaperFromPhotoUseCase
import com.facetlauncher.app.domain.UseScreenshotAsWallpaperCopyUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import com.facetlauncher.app.data.dailyphotos.DailyPhotoRepository
import com.facetlauncher.app.data.model.UnsplashCredit
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WallpaperViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    /** A real (not Mockito) stub of the copy store: a copy the test controls, a system id that can change, and a decode that can fail. */
    private class FakeCopies : WallpaperCopyRepository(RuntimeEnvironment.getApplication(), mock(WallpaperManager::class.java)) {
        val stored = MutableStateFlow<Bitmap?>(null)
        val screenList = MutableStateFlow(listOf(ScreenCopy(ScreenSize(50, 100), hasCopy = false)))
        val said = MutableStateFlow(emptySet<String>())
        override val screens: Flow<List<ScreenCopy>> get() = screenList
        override val dismissedPrompts: Flow<Set<String>> get() = said
        override suspend fun dismissPrompt(key: String) { said.value += key }
        override fun maybeFoldable() = false
        var systemId = 1
        var decoded: Bitmap? = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        var setSucceeds = true
        var live = false
        var keepsOriginal = true

        override val copy: Flow<Bitmap?> get() = stored
        override fun currentSystemWallpaperId() = systemId
        override fun screenSize() = 50 to 100
        override fun isLiveWallpaper() = live
        override suspend fun saveOriginal(uri: Uri, framing: android.graphics.RectF, systemId: Int) = keepsOriginal
        override suspend fun saveOriginal(bytes: ByteArray, framing: android.graphics.RectF, systemId: Int) = keepsOriginal
        override suspend fun decodePicked(uri: Uri, maxSide: Int) = decoded
        override suspend fun setSystemWallpaper(bitmap: Bitmap, includeLock: Boolean) = if (setSucceeds) systemId else NO_WALLPAPER_ID
        override suspend fun save(bitmap: Bitmap): Boolean {
            stored.value = bitmap
            return true
        }
        override suspend fun save(bitmap: Bitmap, size: ScreenSize): Boolean = save(bitmap)
        override suspend fun remove() { stored.value = null }
    }

    private fun settings(): SettingsRepository {
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(produceFile = { tempFolder.newFile("t-${System.nanoTime()}.preferences_pb") })
        return SettingsRepository(dataStore)
    }

    private var dailyRepository: FakeDailyWallpaperRepository? = null

    private val dailyPhotos = mock(DailyPhotoRepository::class.java)
    private val credit = UnsplashCredit("Alex Doe", "https://unsplash.com/@alex", "https://api.unsplash.com/photos/1/download")

    @Test
    fun `setting an unsplash photo reports its use`() = runTest {
        // Given an Unsplash photo being framed
        val viewModel = viewModel(FakeCopies(), settings())
        viewModel.observe(this)
        viewModel.onPickedBitmap(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), "Alex Doe", byteArrayOf(1), credit)
        assertEquals(credit, viewModel.uiState.first { it.picked != null }.unsplash)

        // When it is set
        viewModel.confirmFit(RectF(0f, 0f, 50f, 100f), includeLock = false)
        viewModel.uiState.first { it.picked == null && !it.isWorking }

        // Then Unsplash is told once
        verify(dailyPhotos).trackDownload(credit.downloadLocation)
    }

    @Test
    fun `previewing or failing to set an unsplash photo reports nothing`() = runTest {
        // Given the system refuses to set it
        val viewModel = viewModel(FakeCopies().apply { setSucceeds = false }, settings())
        viewModel.observe(this)
        viewModel.onPickedBitmap(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), "Alex Doe", byteArrayOf(1), credit)
        viewModel.uiState.first { it.picked != null }

        // When setting fails and the user backs out
        viewModel.confirmFit(RectF(0f, 0f, 50f, 100f), includeLock = false)
        viewModel.uiState.first { it.failed }
        viewModel.cancelFit()

        // Then nothing is reported
        verify(dailyPhotos, never()).trackDownload(credit.downloadLocation)
    }

    @Test
    fun `a daily photo is previewed before framing and keeps its photo and credit through the step`() = runTest {
        // Given a daily photo has been picked
        val viewModel = viewModel(FakeCopies(), settings())
        viewModel.observe(this)
        viewModel.onPickedBitmap(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), "© Someone", byteArrayOf(1))

        // Then it is previewing, with the photo and credit
        val preview = viewModel.uiState.first { it.picked != null }
        assertTrue(preview.previewing)
        assertEquals("© Someone", preview.credit)

        // When the user goes on
        viewModel.startPositioning()

        // Then the same photo is there to frame
        val framing = viewModel.uiState.first { !it.previewing }
        assertNotNull(framing.picked)
        assertEquals("© Someone", framing.credit)
    }

    @Test
    fun `cancelling the preview drops the photo`() = runTest {
        // Given a daily photo being previewed
        val viewModel = viewModel(FakeCopies(), settings())
        viewModel.observe(this)
        viewModel.onPickedBitmap(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), "© Someone", byteArrayOf(1))
        viewModel.uiState.first { it.previewing }

        // When it is cancelled
        viewModel.cancelFit()

        // Then there is no photo and no preview
        val state = viewModel.uiState.first { it.picked == null }
        assertFalse(state.previewing)
    }

    @Test
    fun `your own image goes straight to framing with no preview`() = runTest {
        // Given an image chosen from the gallery
        val viewModel = viewModel(FakeCopies(), settings())
        viewModel.observe(this)

        // When it has been picked
        viewModel.onPicked(Uri.parse("content://photo/1"))

        // Then it is being framed, not previewed
        val state = viewModel.uiState.first { it.picked != null }
        assertFalse(state.previewing)
    }

    private fun viewModel(copies: FakeCopies, settings: SettingsRepository): WallpaperViewModel {
        val wallpaper = object : WallpaperRepository(mock(WallpaperManager::class.java)) {
            override suspend fun currentHomeWallpaper(): HomeWallpaper = HomeWallpaper.Tones(listOf(1, 2))
        }
        val daily = dailyRepository ?: FakeDailyWallpaperRepository(tempFolder.newFolder()).also { dailyRepository = it }
        return WallpaperViewModel(
            copies, wallpaper, settings, SetWallpaperFromPhotoUseCase(copies, settings, dispatcher), RemoveWallpaperCopyUseCase(copies, settings),
            UseScreenshotAsWallpaperCopyUseCase(copies, settings, dispatcher), daily, NoteManualWallpaperUseCase(daily, copies, dailyTestClock),
            ObserveWallpaperScreensUseCase(copies), dailyPhotos,
        )
    }

    /** Subscribes straight away, so the state flow is live (it only runs while collected). */
    private fun WallpaperViewModel.observe(scope: kotlinx.coroutines.test.TestScope) =
        scope.backgroundScope.launch(UnconfinedTestDispatcher(scope.testScheduler)) { uiState.collect { } }

    @Test
    fun `with no copy there is nothing stale and the system wallpaper is previewed`() = runTest {
        // Given no copy
        val viewModel = viewModel(FakeCopies(), settings())
        viewModel.observe(this)

        // When the preview of the system wallpaper has loaded
        val state = viewModel.uiState.first { it.systemWallpaper != HomeWallpaper.Unavailable }

        // Then it is not stale and the tones show
        assertNull(state.copy)
        assertFalse(state.stale)
        assertEquals(HomeWallpaper.Tones(listOf(1, 2)), state.systemWallpaper)
    }

    @Test
    fun `the fit step is told every screen known, the largest first`() = runTest {
        // Given a foldable: the inner screen and the outer one are known
        val inner = ScreenSize(2208, 1840)
        val outer = ScreenSize(1080, 2092)
        val copies = FakeCopies().apply { screenList.value = listOf(ScreenCopy(inner, false), ScreenCopy(outer, true)) }
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)

        // When the state is read
        val state = viewModel.uiState.first { it.fitScreens.size == 2 }

        // Then both are listed, the largest first
        assertEquals(listOf(inner, outer), state.fitScreens)
    }

    @Test
    fun `saying not now to the other screen suggestion remembers it for each screen mentioned`() = runTest {
        // Given a foldable where the inner screen has no copy
        val inner = ScreenSize(2208, 1840)
        val copies = FakeCopies().apply { screenList.value = listOf(ScreenCopy(inner, false), ScreenCopy(ScreenSize(1080, 2092), true)) }
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)
        viewModel.uiState.first { it.otherScreenPrompt.kind == OtherScreenPromptKind.MissingCopy }

        // When the user says not now
        viewModel.dismissOtherScreenPrompt()

        // Then the suggestion is remembered and gone
        assertEquals(setOf(inner.promptKey), copies.said.value)
        assertEquals(OtherScreenPromptKind.None, viewModel.uiState.first { it.otherScreenPrompt.kind == OtherScreenPromptKind.None }.otherScreenPrompt.kind)
    }

    @Test
    fun `a copy whose recorded id differs from the system's is stale`() = runTest {
        // Given a copy stored when the system id was 1, and the system now at 2
        val copies = FakeCopies().apply { stored.value = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888) }
        val settings = settings().also { it.setWallpaperCopySystemId(1) }
        copies.systemId = 2
        val viewModel = viewModel(copies, settings)
        viewModel.observe(this)

        // When the screen checks again
        viewModel.refresh()

        // Then the copy is stale
        assertTrue(viewModel.uiState.first { it.copy != null && it.stale }.stale)
    }

    @Test
    fun `a copy whose id still matches is not stale`() = runTest {
        // Given a copy recorded at the system's current id
        val copies = FakeCopies().apply { stored.value = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888) }
        val settings = settings().also { it.setWallpaperCopySystemId(1) }
        val viewModel = viewModel(copies, settings)
        viewModel.observe(this)

        // Then, once it has loaded, it is not stale
        assertFalse(viewModel.uiState.first { it.copy != null }.stale)
    }

    @Test
    fun `picking a photo shows it for framing, and an unreadable one is a failure`() = runTest {
        // Given a readable photo
        val copies = FakeCopies()
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)

        // When one is picked
        viewModel.onPicked(Uri.parse("content://photo/1"))

        // Then it is there to frame
        val framing = viewModel.uiState.first { it.picked != null }
        assertFalse(framing.failed)

        // And when the next one cannot be read, it fails and nothing is kept for framing
        viewModel.cancelFit()
        viewModel.uiState.first { it.picked == null }
        copies.decoded = null
        viewModel.onPicked(Uri.parse("content://photo/2"))
        val failed = viewModel.uiState.first { it.failed }
        assertNull(failed.picked)
    }

    @Test
    fun `confirming the fit stores the copy, clears the framing and records the id`() = runTest {
        // Given a photo being framed
        val copies = FakeCopies().apply { systemId = 4 }
        val settings = settings()
        val viewModel = viewModel(copies, settings)
        viewModel.observe(this)
        viewModel.onPicked(Uri.parse("content://photo/1"))
        viewModel.uiState.first { it.picked != null }

        // When confirmed
        viewModel.confirmFit(RectF(0f, 0f, 50f, 100f), includeLock = false)

        // Then the copy is stored and framing is over, the id recorded, and it is not stale
        val state = viewModel.uiState.first { it.copy != null && it.picked == null && !it.isWorking }
        assertFalse(state.failed)
        assertFalse(state.stale)
        assertEquals(4, settings.settings.first { it.wallpaperCopySystemId == 4 }.wallpaperCopySystemId)
    }

    @Test
    fun `a refused wallpaper keeps the photo for another try and reports failure`() = runTest {
        // Given the system refuses to set it
        val copies = FakeCopies().apply { setSucceeds = false }
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)
        viewModel.onPicked(Uri.parse("content://photo/1"))
        viewModel.uiState.first { it.picked != null }

        // When confirmed
        viewModel.confirmFit(RectF(0f, 0f, 50f, 100f), includeLock = true)

        // Then it failed, no copy exists, and the photo is still there to frame again
        val state = viewModel.uiState.first { it.failed }
        assertNull(state.copy)
        assertNotNull(state.picked)
    }

    @Test
    fun `removing the copy clears it and its id`() = runTest {
        // Given a stored copy
        val copies = FakeCopies().apply { stored.value = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888) }
        val settings = settings().also { it.setWallpaperCopySystemId(1) }
        val viewModel = viewModel(copies, settings)
        viewModel.observe(this)
        viewModel.uiState.first { it.copy != null }

        // When removed
        viewModel.removeCopy()

        // Then there is no copy and no id
        viewModel.uiState.first { it.copy == null }
        assertEquals(-1, settings.settings.first { it.wallpaperCopySystemId == -1 }.wallpaperCopySystemId)
    }

    @Test
    fun `a wallpaper changed in the system picker with no matching copy offers to add one`() = runTest {
        // Given no copy and the picker opened at id 1
        val copies = FakeCopies()
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)
        viewModel.onSystemPickerOpened()

        // When the wallpaper changes and the screen comes back
        copies.systemId = 2
        viewModel.refresh()

        // Then the offer shows
        assertTrue(viewModel.uiState.first { it.offerCopy }.offerCopy)
    }

    @Test
    fun `the offer goes once a matching copy exists however it was made`() = runTest {
        // Given the offer showing after a wallpaper change
        val copies = FakeCopies()
        val settings = settings()
        val viewModel = viewModel(copies, settings)
        viewModel.observe(this)
        viewModel.onSystemPickerOpened()
        copies.systemId = 2
        viewModel.refresh()
        viewModel.uiState.first { it.offerCopy }

        // When a copy of the new wallpaper is captured elsewhere, not through the offer's button
        settings.setWallpaperCopySystemId(2)
        copies.stored.value = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888)

        // Then the offer is gone
        assertFalse(viewModel.uiState.first { it.copy != null && !it.offerCopy }.offerCopy)
    }

    @Test
    fun `an unchanged wallpaper or a matching copy offers nothing`() = runTest {
        // Given the picker opened and closed without a change
        val copies = FakeCopies()
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)
        viewModel.onSystemPickerOpened()
        viewModel.refresh()
        viewModel.uiState.first { it.systemWallpaper != HomeWallpaper.Unavailable }

        // Then there is no offer
        assertFalse(viewModel.uiState.value.offerCopy)
    }

    @Test
    fun `declining the offer is remembered and a later change is not offered`() = runTest {
        // Given an offer showing
        val copies = FakeCopies()
        val settings = settings()
        val viewModel = viewModel(copies, settings)
        viewModel.observe(this)
        viewModel.onSystemPickerOpened()
        copies.systemId = 2
        viewModel.refresh()
        viewModel.uiState.first { it.offerCopy }

        // When declined
        viewModel.declineOffer()

        // Then it is gone and remembered, so another change does not bring it back
        viewModel.uiState.first { !it.offerCopy }
        assertTrue(settings.settings.first { it.wallpaperPromptDismissed }.wallpaperPromptDismissed)
        viewModel.onSystemPickerOpened()
        copies.systemId = 3
        viewModel.refresh()
        viewModel.uiState.first { it.systemWallpaper != HomeWallpaper.Unavailable }
        assertFalse(viewModel.uiState.value.offerCopy)
    }

    @Test
    fun `a screenshot is stored as the copy without setting the wallpaper`() = runTest {
        // Given the system wallpaper at id 7, which must not be set again, and a screenshot being framed
        val copies = FakeCopies().apply { systemId = 7; setSucceeds = false }
        val settings = settings()
        val viewModel = viewModel(copies, settings)
        viewModel.observe(this)
        viewModel.onPickStarted(copyOnly = true)
        viewModel.onPicked(Uri.parse("content://shot/1"))
        assertTrue(viewModel.uiState.first { it.picked != null }.copyOnly)

        // When confirmed
        viewModel.confirmFit(RectF(0f, 0f, 50f, 100f), includeLock = true)

        // Then the copy is stored for the current wallpaper, even though setting a wallpaper would have failed
        val state = viewModel.uiState.first { it.copy != null && it.picked == null && !it.isWorking }
        assertFalse(state.failed)
        assertFalse(state.stale)
        assertEquals(7, settings.settings.first { it.wallpaperCopySystemId == 7 }.wallpaperCopySystemId)
    }

    @Test
    fun `a daily photo is framed with its credit, which goes when framing ends`() = runTest {
        // Given a view model on the wallpaper screen
        val viewModel = viewModel(FakeCopies(), settings())
        viewModel.observe(this)

        // When a daily photo comes in
        viewModel.onPickedBitmap(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), "© Someone/Getty Image")

        // Then it is being framed with the credit exactly as given, and is not a screenshot
        val framing = viewModel.uiState.first { it.picked != null }
        assertEquals("© Someone/Getty Image", framing.credit)
        assertFalse(framing.copyOnly)

        // And cancelling clears both
        viewModel.cancelFit()
        val cleared = viewModel.uiState.first { it.picked == null }
        assertNull(cleared.credit)
    }

    @Test
    fun `a blank credit is not shown and confirming the fit clears the credit`() = runTest {
        // Given a daily photo with no credit
        val viewModel = viewModel(FakeCopies().apply { systemId = 4 }, settings())
        viewModel.observe(this)
        viewModel.onPickedBitmap(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), "  ")
        assertNull(viewModel.uiState.first { it.picked != null }.credit)

        // When a daily photo with a credit is confirmed
        viewModel.onPickedBitmap(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), "© X")
        viewModel.confirmFit(RectF(0f, 0f, 50f, 100f), includeLock = false)

        // Then the credit is gone with the framing
        val done = viewModel.uiState.first { it.picked == null && !it.isWorking && it.copy != null }
        assertNull(done.credit)
    }

    @Test
    fun `framing your own image with the daily wallpaper on warns that it turns it off`() = runTest {
        // Given the daily wallpaper on
        val copies = FakeCopies()
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)
        dailyRepository!!.update { it.copy(enabled = true) }

        // When an image of the user's own is picked
        viewModel.onPicked(android.net.Uri.parse("content://photo/1"))

        // Then the fit step says so, and setting it turns the daily change off
        assertTrue(viewModel.uiState.first { it.picked != null }.turnsOffDailyWallpaper)
        viewModel.confirmFit(android.graphics.RectF(0f, 0f, 100f, 100f), includeLock = false)
        assertFalse(dailyRepository!!.state.first { !it.enabled }.enabled)
    }

    @Test
    fun `framing a daily photo keeps the daily wallpaper on`() = runTest {
        // Given the daily wallpaper on
        val copies = FakeCopies()
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)
        dailyRepository!!.update { it.copy(enabled = true) }

        // When a daily photo is picked and set
        viewModel.onPickedBitmap(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), "© someone")
        assertFalse(viewModel.uiState.first { it.picked != null }.turnsOffDailyWallpaper)
        viewModel.confirmFit(android.graphics.RectF(0f, 0f, 100f, 100f), includeLock = false)
        viewModel.uiState.first { it.picked == null && !it.isWorking }

        // Then it stays on, with today counted as done
        val daily = dailyRepository!!.state.first { it.checkedDay != null }
        assertTrue(daily.enabled)
    }

    @Test
    fun `a live wallpaper is noted so the page can say a copy is a still frame`() = runTest {
        // Given a live wallpaper
        val copies = FakeCopies().apply { live = true }
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)

        // Then the state says so once the wallpaper has been read
        assertTrue(viewModel.uiState.first { it.systemWallpaper != HomeWallpaper.Unavailable }.liveWallpaper)
    }

    @Test
    fun `a still wallpaper is not noted as live`() = runTest {
        // Given a normal wallpaper
        val viewModel = viewModel(FakeCopies(), settings())
        viewModel.observe(this)

        // Then there is no live note
        assertFalse(viewModel.uiState.first { it.systemWallpaper != HomeWallpaper.Unavailable }.liveWallpaper)
    }

    @Test
    fun `a wallpaper whose original could not be kept says so until the next pick or removal`() = runTest {
        // Given storage that cannot keep the original, and a photo picked from a uri
        val copies = FakeCopies().apply { keepsOriginal = false }
        val viewModel = viewModel(copies, settings())
        viewModel.observe(this)
        viewModel.onPicked(Uri.parse("content://media/1"))

        // When it is set
        viewModel.confirmFit(android.graphics.RectF(0f, 0f, 50f, 100f), includeLock = false)

        // Then it is set, and the note shows
        val state = viewModel.uiState.first { it.originalNotKept }
        assertFalse(state.failed)

        // And picking again clears it
        viewModel.onPicked(Uri.parse("content://media/2"))
        assertFalse(viewModel.uiState.value.originalNotKept)
    }

    @Test
    fun `a wallpaper whose original was kept shows no note`() = runTest {
        // Given storage that keeps it
        val viewModel = viewModel(FakeCopies(), settings())
        viewModel.observe(this)
        viewModel.onPicked(Uri.parse("content://media/1"))

        // When it is set
        viewModel.confirmFit(android.graphics.RectF(0f, 0f, 50f, 100f), includeLock = false)

        // Then there is no note
        assertFalse(viewModel.uiState.value.originalNotKept)
    }
}
