package com.facetlauncher.app

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.IntentFilter
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.facetlauncher.app.data.EntitlementRepository
import com.facetlauncher.app.data.WallpaperCopyRepository
import com.facetlauncher.app.data.icon.StyledIconCache
import com.facetlauncher.app.data.model.AppInfo
import com.facetlauncher.app.ui.components.HomeSwipeGate
import com.facetlauncher.app.ui.components.LocalHomeSwipeGate
import com.facetlauncher.app.ui.home.LocalAllowLandscape
import com.facetlauncher.app.ui.home.homeRequestedOrientation
import com.facetlauncher.app.ui.launcher.LauncherViewModel
import com.facetlauncher.app.ui.launcher.WallpaperBackdropViewModel
import com.facetlauncher.app.ui.launcher.LocalHomePressedEvent
import com.facetlauncher.app.ui.components.WallpaperBackdropHost
import com.facetlauncher.app.ui.components.WarmStyledIcons
import com.facetlauncher.app.ui.navigation.FacetNavHost
import com.facetlauncher.app.ui.onboarding.OnboardingScreen
import com.facetlauncher.app.ui.settings.DebugSettingsEntry
import com.facetlauncher.app.ui.settings.LocalDebugSettingsEntry
import com.facetlauncher.app.ui.theme.AccentSwatch
import com.facetlauncher.app.ui.home.ClockWidgetHostController
import com.facetlauncher.app.ui.home.LocalClockWidgetHost
import com.facetlauncher.app.ui.theme.FacetLauncherTheme
import com.facetlauncher.app.ui.theme.LocalStyledIconCache
import com.facetlauncher.app.ui.theme.LocalSystemWallpaperDark
import com.facetlauncher.app.ui.theme.ProvideSystemBars
import com.facetlauncher.app.ui.theme.SystemBarsState
import dagger.hilt.android.AndroidEntryPoint
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class LauncherActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private val wallpaperBackdropViewModel: WallpaperBackdropViewModel by viewModels()

    @Inject lateinit var launcherApps: LauncherApps

    @Inject lateinit var entitlementRepository: EntitlementRepository

    @Inject lateinit var wallpaperCopyRepository: WallpaperCopyRepository

    @Inject lateinit var clockWidgetHost: ClockWidgetHostController

    @Inject lateinit var styledIconCache: StyledIconCache

    /** Only a debug build provides one (see `EntitlementModule`): the extra Settings rows it adds. */
    @Inject lateinit var debugSettingsEntry: Optional<DebugSettingsEntry>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWindow()

        handleFacetDeepLink(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val wallpaperCopy by wallpaperBackdropViewModel.copy.collectAsStateWithLifecycle()
            val homeSwipeGate = remember { HomeSwipeGate() }
            val systemBarsState = remember { SystemBarsState() }
            // Locked to portrait when landscape is off, free otherwise. Applied once settings have loaded, so a
            // device already on its side doesn't flip on every start before the saved choice is known.
            LaunchedEffect(uiState.isLoading, uiState.allowLandscape) {
                if (!uiState.isLoading) {
                    requestedOrientation = homeRequestedOrientation(uiState.allowLandscape)
                }
            }

            CompositionLocalProvider(
                LocalHomePressedEvent provides viewModel.homePressedEvent,
                LocalHomeSwipeGate provides homeSwipeGate,
                LocalDebugSettingsEntry provides debugSettingsEntry.orElse(null),
                LocalAllowLandscape provides uiState.allowLandscape,
                LocalClockWidgetHost provides clockWidgetHost,
                LocalStyledIconCache provides styledIconCache,
                LocalSystemWallpaperDark provides wallpaperBackdropViewModel.systemWallpaperDark.collectAsStateWithLifecycle().value,
            ) {
                FacetLauncherTheme(
                    themeMode = uiState.themeMode,
                    accentFromSystem = uiState.accentFromSystem,
                    customAccentSwatch = uiState.customAccentSwatch?.let { runCatching { AccentSwatch.valueOf(it) }.getOrNull() },
                    wallpaperAccentRole = uiState.wallpaperAccentRole,
                    wallpaperPalette = wallpaperBackdropViewModel.palette.collectAsStateWithLifecycle().value,
                    iconRenderMode = uiState.iconRenderMode,
                    iconShape = uiState.iconShape,
                    forceIconShape = uiState.forceIconShape,
                    iconScale = uiState.iconScale,
                    launcherFontOption = uiState.launcherFontOption,
                    homeAppsFontWeight = uiState.homeAppsFontWeight,
                    fontScaleOption = uiState.fontScaleOption,
                ) {
                    WarmStyledIcons(uiState.apps, uiState.iconRenderMode)
                    ProvideSystemBars(uiState.systemBarIconStyle, systemBarsState, uiState.hideStatusBar) {
                        when {
                            uiState.isLoading || uiState.onboardingCompleted == null -> {
                                // Real settings/apps haven't loaded yet — render nothing rather than a
                                // frame styled with defaults that don't match the user's actual choices
                                // (see chat history). The window already shows the wallpaper through it
                                // (windowShowWallpaper + a transparent windowBackground in themes.xml), so
                                // an empty Box is a blank Home, not a black/white flash.
                                Box(modifier = Modifier.fillMaxSize())
                            }
                            uiState.onboardingCompleted == false -> {
                                // A top-level branch, outside FacetNavHost entirely — never lands on the
                                // back stack, same isolation HomeDrawerRoute gets. See ONBOARDING_FLOW.md.
                                OnboardingScreen(onFinish = viewModel::completeOnboarding)
                            }
                            else -> {
                                WallpaperBackdropHost(wallpaperCopy) {
                                    FacetNavHost(
                                        apps = uiState.apps,
                                        onAppClick = { app -> launchApp(app) },
                                        launcherViewModel = viewModel,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // A Home press on bare Home only pauses the activity before onNewIntent, same as returning from an app, so the
    // lifecycle state can't tell them apart; only coming back from another app stops it first.
    private var stoppedSinceResume = false

    override fun onStop() {
        WallpaperManager.getInstance(this).removeOnColorsChangedListener(wallpaperChanged)
        runCatching { unregisterReceiver(wallpaperChangedReceiver) }
        stoppedSinceResume = true
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        stoppedSinceResume = false
        // Home doesn't scroll, so ask the system to centre a wallpaper wider than the screen (it otherwise shows its left edge).
        centreWallpaper()
        // A refund, a purchase on another device or a redeemed code shows up here without a restart.
        lifecycleScope.launch { entitlementRepository.refresh() }
        viewModel.onResumed()
        wallpaperBackdropViewModel.onResumed()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // The offset worked out for the orientation a wallpaper was framed in applies in that one only.
        centreWallpaperAfterChange()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) centreWallpaper()
    }

    override fun onStart() {
        super.onStart()
        // A new wallpaper starts again from the left edge, so centre it again as soon as the system has loaded it.
        val handler = Handler(Looper.getMainLooper())
        WallpaperManager.getInstance(this).addOnColorsChangedListener(wallpaperChanged, handler)
        ContextCompat.registerReceiver(this, wallpaperChangedReceiver, IntentFilter(Intent.ACTION_WALLPAPER_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private val wallpaperChanged = WallpaperManager.OnColorsChangedListener { _, _ -> onSystemWallpaperChanged() }

    private val wallpaperChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = onSystemWallpaperChanged()
    }

    private fun onSystemWallpaperChanged() {
        wallpaperBackdropViewModel.onWallpaperChanged()
        centreWallpaperAfterChange()
    }

    /** The system finishes loading a new wallpaper a moment after announcing it, and a load resets the offset, so it is set again a few times. */
    private fun centreWallpaperAfterChange() {
        val handler = Handler(Looper.getMainLooper())
        CENTRE_RETRY_DELAYS_MS.forEach { handler.postDelayed({ if (!isDestroyed) centreWallpaper() }, it) }
    }

    private fun centreWallpaper() {
        val token = window.decorView.windowToken ?: return
        WallpaperManager.getInstance(this).apply {
            setWallpaperOffsetSteps(1f, 1f)
            setWallpaperOffsets(token, wallpaperCopyRepository.wallpaperOffsetX(), 0.5f)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.onHomePressed(whileResumed = !stoppedSinceResume)
        }
        handleFacetDeepLink(intent)
    }

    private fun configureWindow() {
        // Android 15+ enforces edge-to-edge; below that the window would resize when the status bar hides or shows.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Rotating or folding blends the old screen into the new one instead of spinning a snapshot over a grey background.
        window.attributes = window.attributes.also { it.rotationAnimation = WindowManager.LayoutParams.ROTATION_ANIMATION_CROSSFADE }
    }

    /** Warm (`onNewIntent`) and cold (`onCreate`) start both funnel a facet deep link/shortcut launch here. */
    private fun handleFacetDeepLink(intent: Intent) {
        val uri = intent.data ?: return
        viewModel.activateFacetFromDeepLink(uri)
    }

    private fun launchApp(app: AppInfo) {
        val component = ComponentName(app.packageName, app.activityName)
        if (app.userHandle != Process.myUserHandle()) {
            // A plain launch Intent doesn't resolve correctly for a Work Profile/Private
            // Space/clone-profile activity — LauncherApps.startMainActivity is the API a launcher
            // must use to cross into another profile. Uses app.userHandle directly — the exact
            // handle this AppInfo was enumerated from — rather than re-deriving one from its
            // display AppProfile category, since two distinct real profiles can share that
            // category (see AppProfile's own doc) and a re-derived handle could resolve to the
            // wrong one.
            runCatching { launcherApps.startMainActivity(component, app.userHandle, null, null) }.onSuccess { viewModel.onAppLaunched(app) }
            return
        }
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            this.component = component
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(intent) }.onSuccess { viewModel.onAppLaunched(app) }
    }

    private companion object {
        val CENTRE_RETRY_DELAYS_MS = longArrayOf(0L, 300L, 1_000L, 2_500L)
    }
}
