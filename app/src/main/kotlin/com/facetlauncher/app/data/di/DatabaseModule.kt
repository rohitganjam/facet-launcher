package com.facetlauncher.app.data.di

import android.content.Context
import androidx.room.Room
import com.facetlauncher.app.data.local.AppPlacementDao
import com.facetlauncher.app.data.local.AutomationRuleDao
import com.facetlauncher.app.data.local.ClockStackItemDao
import com.facetlauncher.app.data.local.FolderPlacementDao
import com.facetlauncher.app.data.local.FacetDatabase
import com.facetlauncher.app.data.local.Migrations
import com.facetlauncher.app.data.local.FacetDao
import com.facetlauncher.app.data.local.FolderDao
import com.facetlauncher.app.data.local.CategoryOverrideDao
import com.facetlauncher.app.data.local.HiddenAppDao
import com.facetlauncher.app.data.local.IconOverrideDao
import com.facetlauncher.app.data.local.LaunchHistoryDao
import com.facetlauncher.app.data.local.WeatherDao
import com.facetlauncher.app.data.local.WidgetPlacementDao
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.facetlauncher.app.data.local.legacyAllowLandscape
import com.facetlauncher.app.data.local.legacyLauncherClock
import com.facetlauncher.app.data.SettingsRepository
import com.facetlauncher.app.data.model.ClockWidgetConfig
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.isLauncherDark
import com.facetlauncher.app.data.isSystemDark
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideFacetDatabase(@ApplicationContext context: Context, settingsDataStore: Lazy<DataStore<Preferences>>): FacetDatabase {
        // The launcher's theme right now, for the migrations that retire the "Theme inverted" choices.
        val isDark = {
            val themeMode = runCatching { runBlocking { SettingsRepository(settingsDataStore.get()).settings.first().themeMode.name } }.getOrNull()
            isLauncherDark(themeMode, context.isSystemDark())
        }
        return Room.databaseBuilder(context, FacetDatabase::class.java, "facet.db")
            .addMigrations(*Migrations.ALL)
            // Read only when 42→43 runs, off the main thread (Room opens the database on its own executor).
            .addMigrations(
                Migrations.migration42To43(isDark) {
                    runCatching { runBlocking { settingsDataStore.get().data.first().legacyLauncherClock() } }.getOrDefault(ClockWidgetConfig())
                },
            )
            .addMigrations(Migrations.migration56To57(isDark))
            // Read only when 44→45 runs; a facet that inherited the launcher's dock or look is given today's values.
            .addMigrations(
                Migrations.migration44To45 {
                    runCatching { runBlocking { SettingsRepository(settingsDataStore.get()).settings.first() } }.getOrDefault(LauncherSettings())
                },
            )
            // Read only when 48→49 runs; every facet takes the launcher-wide landscape switch's value.
            .addMigrations(
                Migrations.migration48To49 {
                    runCatching { runBlocking { settingsDataStore.get().data.first().legacyAllowLandscape() } }.getOrDefault(true)
                },
            )
            // Real installs now hold real user data (facets, dock/favorite layout, widget
            // placements) — a destructive fallback on *upgrade* would silently wipe all of it the
            // next time the schema version bumps and nobody remembered to add a Migration. Letting
            // Room throw IllegalStateException instead (its default when a required migration is
            // missing) is deliberate: a loud crash caught in dev/QA beats a silent data loss in the
            // field. See Migrations.kt for the process every future version bump must follow.
            // Downgrades (an old build replacing a newer one, e.g. reinstalling a debug build) have
            // no general safe resolution and are dev-only in practice, so those alone still fall
            // back destructively.
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
    }

    @Provides
    fun provideHiddenAppDao(database: FacetDatabase): HiddenAppDao = database.hiddenAppDao()

    @Provides
    fun provideCategoryOverrideDao(database: FacetDatabase): CategoryOverrideDao = database.categoryOverrideDao()

    @Provides
    fun provideLaunchHistoryDao(database: FacetDatabase): LaunchHistoryDao = database.launchHistoryDao()

    @Provides
    fun provideIconOverrideDao(database: FacetDatabase): IconOverrideDao = database.iconOverrideDao()

    @Provides
    fun provideFacetDao(database: FacetDatabase): FacetDao = database.facetDao()

    @Provides
    fun provideAppPlacementDao(database: FacetDatabase): AppPlacementDao = database.appPlacementDao()

    @Provides
    fun provideFolderPlacementDao(database: FacetDatabase): FolderPlacementDao = database.folderPlacementDao()

    @Provides
    fun provideWidgetPlacementDao(database: FacetDatabase): WidgetPlacementDao = database.widgetPlacementDao()

    @Provides
    fun provideFolderDao(database: FacetDatabase): FolderDao = database.folderDao()

    @Provides
    fun provideAutomationRuleDao(database: FacetDatabase): AutomationRuleDao = database.automationRuleDao()

    @Provides
    fun provideWeatherDao(database: FacetDatabase): WeatherDao = database.weatherDao()

    @Provides
    fun provideClockStackItemDao(database: FacetDatabase): ClockStackItemDao = database.clockStackItemDao()
}
