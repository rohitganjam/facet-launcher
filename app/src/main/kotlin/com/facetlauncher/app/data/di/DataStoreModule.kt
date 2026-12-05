package com.facetlauncher.app.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.facetlauncher.app.data.ThemeInvertedMigration
import com.facetlauncher.app.data.isSystemDark
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "facet_settings",
    produceMigrations = { context -> listOf(ThemeInvertedMigration { context.isSystemDark() }) },
)
private val Context.automationDataStore: DataStore<Preferences> by preferencesDataStore(name = "facet_automation")
private val Context.entitlementDataStore: DataStore<Preferences> by preferencesDataStore(name = "facet_entitlement")
private val Context.dailyWallpaperDataStore: DataStore<Preferences> by preferencesDataStore(name = "facet_daily_wallpaper")
private val Context.activityDataStore: DataStore<Preferences> by preferencesDataStore(name = "facet_activity")
private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(name = "facet_vault")

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.settingsDataStore

    @Provides
    @Singleton
    @AutomationDataStore
    fun provideAutomationDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.automationDataStore

    @Provides
    @Singleton
    @EntitlementDataStore
    fun provideEntitlementDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.entitlementDataStore

    @Provides
    @Singleton
    @DailyWallpaperDataStore
    fun provideDailyWallpaperDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.dailyWallpaperDataStore

    @Provides
    @Singleton
    @VaultDataStore
    fun provideVaultDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.vaultDataStore

    @Provides
    @Singleton
    @ActivityDataStore
    fun provideActivityDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.activityDataStore
}
