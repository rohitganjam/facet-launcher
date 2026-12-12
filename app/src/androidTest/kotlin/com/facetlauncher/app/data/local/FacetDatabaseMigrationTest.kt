package com.facetlauncher.app.data.local

import androidx.room.migration.AutoMigrationSpec
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.facetlauncher.app.data.model.AppListColumnAlignment
import com.facetlauncher.app.data.model.AppListGridColumns
import com.facetlauncher.app.data.model.AppListGridDisplayMode
import com.facetlauncher.app.data.model.AppListLayout
import com.facetlauncher.app.data.model.AppListShrinkToFit
import com.facetlauncher.app.data.model.AppListVerticalAlignment
import com.facetlauncher.app.data.model.AppRowPosition
import com.facetlauncher.app.data.model.AppRowPresentation
import com.facetlauncher.app.data.model.ClockCalendarConfig
import com.facetlauncher.app.data.model.DockDisplayMode
import com.facetlauncher.app.data.model.LandscapeOverrides
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.ListContentMode
import com.facetlauncher.app.data.model.ClockTemplateId
import com.facetlauncher.app.data.model.ClockWidgetConfig
import com.facetlauncher.app.data.model.NativeWidgetConfig
import com.facetlauncher.app.data.model.WeatherCity
import com.facetlauncher.app.data.model.WidgetWeatherLocation
import com.facetlauncher.app.data.model.decodeNativeWidgetConfig
import com.facetlauncher.app.data.model.decodeWeatherLocation
import com.facetlauncher.app.data.model.encode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Regression test for the fix in `DatabaseModule.kt`: [FacetDatabase] used to fall back to a
 * destructive migration on *every* version bump, silently wiping a real user's facets/dock/
 * favorites/widget placements the moment the schema changed and nobody had added a real
 * [androidx.room.migration.Migration] — see [Migrations] and chat history. This asserts the
 * opposite now holds: opening an old, already-exported schema version with no migration
 * registered for the gap fails loudly (`IllegalStateException`) instead of quietly recreating the
 * tables.
 *
 * `app/build.gradle.kts` adds `schemas/` as the `androidTest` sourceSet's assets dir — the same
 * folder Room's own KSP `room.schemaLocation` arg already exports every version's schema JSON
 * into (`schemas/com.facetlauncher.app.data.local.FacetDatabase/<version>.json`), matching
 * [MigrationTestHelper]'s own lookup path exactly, so no file copying is needed.
 */
class FacetDatabaseMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FacetDatabase::class.java,
        listOf<AutoMigrationSpec>(DropFacetClockColumns(), DropFacetOverrideFlags()),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migratingAnOldSchemaVersionWithNoRegisteredMigrationThrowsInsteadOfSilentlySucceeding() {
        // Given a database created at an already-shipped, older schema version
        helper.createDatabase(TEST_DB, 9).close()

        // When opening it at the current version with no migration covering that gap (mirroring
        // DatabaseModule's real builder, which registers no destructive-upgrade fallback anymore)
        // Then Room refuses outright rather than dropping and recreating the tables
        assertThrows(IllegalStateException::class.java) {
            helper.runMigrationsAndValidate(TEST_DB, FacetDatabase.VERSION, true)
        }
    }

    @Test
    fun migration10To11AddsSelectedCalendarIdsCsvColumnWithoutLosingExistingRows() {
        // Given a v10 database with a real profile row (every column NOT NULL at that version)
        val dbV10 = helper.createDatabase(TEST_DB, 10)
        dbV10.execSQL(
            """
            INSERT INTO profiles (
                id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption,
                use24HourTime, clockShowMeridiem, overrideApps, appRowPosition, appRowPresentation,
                listContentMode, appsToShowCount, overridingFavorites, overrideCalendar, showAllDayEvents,
                calendarFontOption, calendarColorOption
            ) VALUES (
                1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME',
                0, 0, 0, 'LEFT', 'ICON_AND_TEXT',
                'FAVORITES', 6, 0, 0, 1,
                'LAUNCHER_DEFAULT', 'THEME'
            )
            """.trimIndent(),
        )
        dbV10.close()

        // When migrating to v11
        val dbV11 = helper.runMigrationsAndValidate(TEST_DB, 11, true, Migrations.MIGRATION_10_11)

        // Then the existing row survived, and the new nullable column defaults to NULL ("every
        // calendar selected") rather than an empty string or some other placeholder.
        val cursor = dbV11.query("SELECT name, selectedCalendarIdsCsv FROM profiles WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("selectedCalendarIdsCsv")))
        cursor.close()
    }

    @Test
    fun migration11To12AddsCalendarFontWeightColumnWithoutLosingExistingRows() {
        // Given a v11 database with a real profile row (every column NOT NULL at that version)
        val dbV11 = helper.createDatabase(TEST_DB, 11)
        dbV11.execSQL(
            """
            INSERT INTO profiles (
                id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption,
                use24HourTime, clockShowMeridiem, overrideApps, appRowPosition, appRowPresentation,
                listContentMode, appsToShowCount, overridingFavorites, overrideCalendar, showAllDayEvents,
                calendarFontOption, calendarColorOption, selectedCalendarIdsCsv
            ) VALUES (
                1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME',
                0, 0, 0, 'LEFT', 'ICON_AND_TEXT',
                'FAVORITES', 6, 0, 0, 1,
                'LAUNCHER_DEFAULT', 'THEME', NULL
            )
            """.trimIndent(),
        )
        dbV11.close()

        // When migrating to v12
        val dbV12 = helper.runMigrationsAndValidate(TEST_DB, 12, true, Migrations.MIGRATION_11_12)

        // Then the existing row survived, and the new NOT NULL column defaults to 'REGULAR' —
        // matching Converters.kt's own never-return-null discipline for this enum.
        val cursor = dbV12.query("SELECT name, calendarFontWeight FROM profiles WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        assertEquals("REGULAR", cursor.getString(cursor.getColumnIndexOrThrow("calendarFontWeight")))
        cursor.close()
    }

    @Test
    fun migration12To13AddsAppListVerticalAlignmentColumnWithoutLosingExistingRows() {
        // Given a v12 database with a real profile row (every column NOT NULL at that version)
        val dbV12 = helper.createDatabase(TEST_DB, 12)
        dbV12.execSQL(
            """
            INSERT INTO profiles (
                id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption,
                use24HourTime, clockShowMeridiem, overrideApps, appRowPosition, appRowPresentation,
                listContentMode, appsToShowCount, overridingFavorites, overrideCalendar, showAllDayEvents,
                calendarFontOption, calendarColorOption, selectedCalendarIdsCsv, calendarFontWeight
            ) VALUES (
                1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME',
                0, 0, 0, 'LEFT', 'ICON_AND_TEXT',
                'FAVORITES', 6, 0, 0, 1,
                'LAUNCHER_DEFAULT', 'THEME', NULL, 'REGULAR'
            )
            """.trimIndent(),
        )
        dbV12.close()

        // When migrating to v13
        val dbV13 = helper.runMigrationsAndValidate(TEST_DB, 13, true, Migrations.MIGRATION_12_13)

        // Then the existing row survived, and the new NOT NULL column defaults to 'BOTTOM' — today's
        // unchanged app-list anchoring behavior.
        val cursor = dbV13.query("SELECT name, appListVerticalAlignment FROM profiles WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        assertEquals("BOTTOM", cursor.getString(cursor.getColumnIndexOrThrow("appListVerticalAlignment")))
        cursor.close()
    }

    @Test
    fun migration13To14AddsClockAlignmentCalendarAlignmentAndClockZoneHeightColumnsWithoutLosingExistingRows() {
        // Given a v13 database with a real profile row (every column NOT NULL at that version)
        val dbV13 = helper.createDatabase(TEST_DB, 13)
        dbV13.execSQL(
            """
            INSERT INTO profiles (
                id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption,
                use24HourTime, clockShowMeridiem, overrideApps, appRowPosition, appRowPresentation,
                listContentMode, appsToShowCount, overridingFavorites, overrideCalendar, showAllDayEvents,
                calendarFontOption, calendarColorOption, selectedCalendarIdsCsv, calendarFontWeight,
                appListVerticalAlignment
            ) VALUES (
                1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME',
                0, 0, 0, 'LEFT', 'ICON_AND_TEXT',
                'FAVORITES', 6, 0, 0, 1,
                'LAUNCHER_DEFAULT', 'THEME', NULL, 'REGULAR',
                'BOTTOM'
            )
            """.trimIndent(),
        )
        dbV13.close()

        // When migrating to v14
        val dbV14 = helper.runMigrationsAndValidate(TEST_DB, 14, true, Migrations.MIGRATION_13_14)

        // Then the existing row survived: the two new NOT NULL enum columns default to 'LEFT'
        // (today's unchanged position), and the new nullable REAL column defaults to NULL ("never
        // dragged"), not some placeholder height.
        val cursor = dbV14.query("SELECT name, clockAlignment, calendarAlignment, clockZoneHeightDp FROM profiles WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        assertEquals("LEFT", cursor.getString(cursor.getColumnIndexOrThrow("clockAlignment")))
        assertEquals("LEFT", cursor.getString(cursor.getColumnIndexOrThrow("calendarAlignment")))
        assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("clockZoneHeightDp")))
        cursor.close()
    }

    @Test
    fun migration14To15AddsClockAccentColorOptionClockDateStyleAndClockScaleColumnsWithoutLosingExistingRows() {
        // Given a v14 database with a real profile row (every column NOT NULL at that version)
        val dbV14 = helper.createDatabase(TEST_DB, 14)
        dbV14.execSQL(
            """
            INSERT INTO profiles (
                id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption,
                use24HourTime, clockShowMeridiem, overrideApps, appRowPosition, appRowPresentation,
                listContentMode, appsToShowCount, overridingFavorites, overrideCalendar, showAllDayEvents,
                calendarFontOption, calendarColorOption, selectedCalendarIdsCsv, calendarFontWeight,
                appListVerticalAlignment, clockAlignment, calendarAlignment, clockZoneHeightDp
            ) VALUES (
                1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME',
                0, 0, 0, 'LEFT', 'ICON_AND_TEXT',
                'FAVORITES', 6, 0, 0, 1,
                'LAUNCHER_DEFAULT', 'THEME', NULL, 'REGULAR',
                'BOTTOM', 'LEFT', 'LEFT', NULL
            )
            """.trimIndent(),
        )
        dbV14.close()

        // When migrating to v15
        val dbV15 = helper.runMigrationsAndValidate(TEST_DB, 15, true, Migrations.MIGRATION_14_15)

        // Then the existing row survived, and all three new NOT NULL columns default to their
        // documented values — today's unchanged look for a no-accent template, every template's
        // date line, and the shipped 0.8 clock scale.
        val cursor = dbV15.query("SELECT name, clockAccentColorOption, clockDateStyle, clockScale FROM profiles WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        assertEquals("ACCENT_PRIMARY", cursor.getString(cursor.getColumnIndexOrThrow("clockAccentColorOption")))
        assertEquals("FULL", cursor.getString(cursor.getColumnIndexOrThrow("clockDateStyle")))
        assertEquals(0.8f, cursor.getFloat(cursor.getColumnIndexOrThrow("clockScale")), 0.0001f)
        cursor.close()
    }

    @Test
    fun migration15To16AddsProfileDockOverrideColumnsAndTheProfileDockAppsTableWithoutLosingExistingRows() {
        // Given a v15 database with a real profile row (every column NOT NULL at that version)
        val dbV15 = helper.createDatabase(TEST_DB, 15)
        dbV15.execSQL(
            """
            INSERT INTO profiles (
                id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption,
                use24HourTime, clockShowMeridiem, overrideApps, appRowPosition, appRowPresentation,
                listContentMode, appsToShowCount, overridingFavorites, overrideCalendar, showAllDayEvents,
                calendarFontOption, calendarColorOption, selectedCalendarIdsCsv, calendarFontWeight,
                appListVerticalAlignment, clockAlignment, calendarAlignment, clockZoneHeightDp,
                clockAccentColorOption, clockDateStyle, clockScale
            ) VALUES (
                1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME',
                0, 0, 0, 'LEFT', 'ICON_AND_TEXT',
                'FAVORITES', 6, 0, 0, 1,
                'LAUNCHER_DEFAULT', 'THEME', NULL, 'REGULAR',
                'BOTTOM', 'LEFT', 'LEFT', NULL,
                'ACCENT_PRIMARY', 'FULL', 0.8
            )
            """.trimIndent(),
        )
        dbV15.close()

        // When migrating to v16
        val dbV16 = helper.runMigrationsAndValidate(TEST_DB, 16, true, Migrations.MIGRATION_15_16)

        // Then the existing row survived: the two new columns default to today's unchanged
        // behavior (not overriding, Icons style)...
        val cursor = dbV16.query("SELECT name, overrideDock, dockDisplayMode FROM profiles WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        assertEquals(0, cursor.getInt(cursor.getColumnIndexOrThrow("overrideDock")))
        assertEquals("ICONS", cursor.getString(cursor.getColumnIndexOrThrow("dockDisplayMode")))
        cursor.close()

        // ...and the new per-profile dock table exists, cascades on the FK, and enforces its
        // unique (profileId, packageName, activityName) index.
        dbV16.execSQL(
            "INSERT INTO profile_dock_apps (profileId, packageName, activityName, position) " +
                "VALUES (1, 'com.example.a', '.Main', 0)",
        )
        val dockCursor = dbV16.query("SELECT packageName FROM profile_dock_apps WHERE profileId = 1")
        assertTrue(dockCursor.moveToFirst())
        assertEquals("com.example.a", dockCursor.getString(dockCursor.getColumnIndexOrThrow("packageName")))
        dockCursor.close()
    }

    @Test
    fun migration16To17RenamesProfilesToFacetsAndProfileIdToFacetIdWithoutLosingExistingRows() {
        // Given a v16 database with a real profile row, a profile_dock_apps row, and a favorite_apps
        // row scoped to it (every column NOT NULL at that version, per FacetEntity's defaults)
        val dbV16 = helper.createDatabase(TEST_DB, 16)
        dbV16.execSQL(
            """
            INSERT INTO profiles (
                id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption,
                clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle,
                calendarFontOption, calendarColorOption, calendarFontWeight, clockAlignment,
                calendarAlignment, clockZoneHeightDp, clockScale, overrideApps, appRowPosition,
                appRowPresentation, listContentMode, appsToShowCount, appListVerticalAlignment,
                overridingFavorites, overrideDock, dockDisplayMode, overrideCalendar,
                showAllDayEvents, selectedCalendarIdsCsv
            ) VALUES (
                1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME',
                'ACCENT_PRIMARY', 0, 0, 'FULL',
                'LAUNCHER_DEFAULT', 'THEME', 'REGULAR', 'LEFT',
                'LEFT', NULL, 0.8, 0, 'LEFT',
                'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM',
                0, 0, 'ICONS', 0,
                1, NULL
            )
            """.trimIndent(),
        )
        dbV16.execSQL(
            "INSERT INTO profile_dock_apps (profileId, packageName, activityName, position) " +
                "VALUES (1, 'com.example.a', '.Main', 0)",
        )
        dbV16.execSQL(
            "INSERT INTO favorite_apps (profileId, packageName, activityName, position) " +
                "VALUES (1, 'com.example.b', '.Main', 0)",
        )
        dbV16.close()

        // When migrating to v17
        val dbV17 = helper.runMigrationsAndValidate(TEST_DB, 17, true, Migrations.MIGRATION_16_17)

        // Then the profile row survived under the renamed `facets` table
        val facetCursor = dbV17.query("SELECT name FROM facets WHERE id = 1")
        assertTrue(facetCursor.moveToFirst())
        assertEquals("Work", facetCursor.getString(facetCursor.getColumnIndexOrThrow("name")))
        facetCursor.close()

        // ...the dock row survived under `facet_dock_apps.facetId`, with its unique index intact
        val dockCursor = dbV17.query("SELECT packageName FROM facet_dock_apps WHERE facetId = 1")
        assertTrue(dockCursor.moveToFirst())
        assertEquals("com.example.a", dockCursor.getString(dockCursor.getColumnIndexOrThrow("packageName")))
        dockCursor.close()

        // ...and the favorite row survived under `favorite_apps.facetId`
        val favoriteCursor = dbV17.query("SELECT packageName FROM favorite_apps WHERE facetId = 1")
        assertTrue(favoriteCursor.moveToFirst())
        assertEquals("com.example.b", favoriteCursor.getString(favoriteCursor.getColumnIndexOrThrow("packageName")))
        favoriteCursor.close()
    }

    @Test
    fun migration18To19AddsProfileColumnAndWidensUniqueIndicesWithoutLosingExistingRows() {
        // Given a v18 database with one real row in each of favorite_apps (facetId-scoped, has a
        // unique index), dock_apps (global, has a unique index), and widget_placements (keyed on
        // appWidgetId, no index to widen) — every row predates Work Profile support.
        val dbV18 = helper.createDatabase(TEST_DB, 18)
        dbV18.execSQL(
            "INSERT INTO facets (id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption, " +
                "clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle, calendarFontOption, calendarColorOption, " +
                "calendarFontWeight, clockAlignment, calendarAlignment, clockZoneHeightDp, clockScale, overrideApps, appRowPosition, " +
                "appRowPresentation, listContentMode, appsToShowCount, appListVerticalAlignment, overridingFavorites, overrideDock, " +
                "dockDisplayMode, overrideCalendar, showAllDayEvents, selectedCalendarIdsCsv) VALUES " +
                "(1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME', 'ACCENT_PRIMARY', 0, 0, 'FULL', 'LAUNCHER_DEFAULT', " +
                "'THEME', 'REGULAR', 'LEFT', 'LEFT', NULL, 0.8, 0, 'LEFT', 'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', 0, 0, 'ICONS', 0, 1, NULL)",
        )
        dbV18.execSQL("INSERT INTO favorite_apps (facetId, packageName, activityName, position) VALUES (1, 'com.example.a', '.Main', 0)")
        dbV18.execSQL("INSERT INTO dock_apps (packageName, activityName, position) VALUES ('com.example.b', '.Main', 0)")
        dbV18.execSQL("INSERT INTO widget_placements (appWidgetId, providerPackageName, providerClassName, row, col, colSpan, rowSpan) VALUES (1, 'com.example.widget', '.WidgetProvider', 0, 0, 2, 2)")
        dbV18.close()

        // When migrating to v19
        val dbV19 = helper.runMigrationsAndValidate(TEST_DB, 19, true, Migrations.MIGRATION_18_19)

        // Then every existing row survived, defaulted to profile = 'PERSONAL' — nothing that
        // predates Work Profile support should retroactively look like a Work Profile app.
        val favoriteCursor = dbV19.query("SELECT profile FROM favorite_apps WHERE facetId = 1 AND packageName = 'com.example.a'")
        assertTrue(favoriteCursor.moveToFirst())
        assertEquals("PERSONAL", favoriteCursor.getString(favoriteCursor.getColumnIndexOrThrow("profile")))
        favoriteCursor.close()

        val dockCursor = dbV19.query("SELECT profile FROM dock_apps WHERE packageName = 'com.example.b'")
        assertTrue(dockCursor.moveToFirst())
        assertEquals("PERSONAL", dockCursor.getString(dockCursor.getColumnIndexOrThrow("profile")))
        dockCursor.close()

        val widgetCursor = dbV19.query("SELECT profile FROM widget_placements WHERE appWidgetId = 1")
        assertTrue(widgetCursor.moveToFirst())
        assertEquals("PERSONAL", widgetCursor.getString(widgetCursor.getColumnIndexOrThrow("profile")))
        widgetCursor.close()

        // ...and the widened unique index now allows a WORK-profile row sharing the exact same
        // (facetId, packageName, activityName) as the existing PERSONAL row — the whole point of
        // this migration: a personal and Work Profile copy of the same app must coexist as
        // distinct favorite/dock rows instead of colliding on the old, profile-blind index.
        dbV19.execSQL("INSERT INTO favorite_apps (facetId, packageName, activityName, position, profile) VALUES (1, 'com.example.a', '.Main', 1, 'WORK')")
        val bothCursor = dbV19.query("SELECT profile FROM favorite_apps WHERE facetId = 1 AND packageName = 'com.example.a' ORDER BY profile")
        assertEquals(2, bothCursor.count)
        bothCursor.close()
    }

    @Test
    fun migration20To21AddsClockWidgetAppWidgetIdColumnDefaultingToNullWithoutLosingExistingRows() {
        // Given a v20 database with one real facet row, predating PRD F15's clock widget substitution
        val dbV20 = helper.createDatabase(TEST_DB, 20)
        dbV20.execSQL(
            "INSERT INTO facets (id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption, " +
                "clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle, calendarFontOption, calendarColorOption, " +
                "calendarFontWeight, clockAlignment, calendarAlignment, clockZoneHeightDp, clockScale, overrideApps, appRowPosition, " +
                "appRowPresentation, listContentMode, appsToShowCount, appListVerticalAlignment, overridingFavorites, overrideDock, " +
                "dockDisplayMode, overrideCalendar, showAllDayEvents, selectedCalendarIdsCsv) VALUES " +
                "(1, 'Work', 0, 0, 'LIGHT_STACK', 'LAUNCHER_DEFAULT', 'THEME', 'ACCENT_PRIMARY', 0, 0, 'FULL', 'LAUNCHER_DEFAULT', " +
                "'THEME', 'REGULAR', 'LEFT', 'LEFT', NULL, 0.8, 0, 'LEFT', 'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', 0, 0, 'ICONS', 0, 1, NULL)",
        )
        dbV20.close()

        // When migrating to v21
        val dbV21 = helper.runMigrationsAndValidate(TEST_DB, 21, true, Migrations.MIGRATION_20_21)

        // Then the existing row survived, with the new column defaulting to NULL — this facet
        // keeps using its own native clock until the user explicitly picks a custom widget.
        val cursor = dbV21.query("SELECT clockWidgetAppWidgetId FROM facets WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("clockWidgetAppWidgetId")))
        cursor.close()

        // ...and the column accepts a real AppWidgetHost id once one is bound.
        dbV21.execSQL("UPDATE facets SET clockWidgetAppWidgetId = 42 WHERE id = 1")
        val updatedCursor = dbV21.query("SELECT clockWidgetAppWidgetId FROM facets WHERE id = 1")
        assertTrue(updatedCursor.moveToFirst())
        assertEquals(42, updatedCursor.getInt(updatedCursor.getColumnIndexOrThrow("clockWidgetAppWidgetId")))
        updatedCursor.close()
    }

    @Test
    fun migration22To23DropsCalendarStyleColumnsWithoutLosingExistingRowsOrOtherColumns() {
        // Given a v22 database with one real facet row, its calendar-style columns still populated
        // (before calendar/appearance styling consolidation — see chat history)
        val dbV22 = helper.createDatabase(TEST_DB, 22)
        dbV22.execSQL(
            "INSERT INTO facets (id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption, " +
                "clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle, calendarFontOption, calendarColorOption, " +
                "calendarFontWeight, clockAlignment, calendarAlignment, clockZoneHeightDp, clockScale, clockWidgetAppWidgetId, " +
                "clockWidgetWidthDp, clockWidgetHeightDp, overrideApps, appRowPosition, appRowPresentation, listContentMode, " +
                "appsToShowCount, appListVerticalAlignment, overridingFavorites, overrideDock, dockDisplayMode, overrideCalendar, " +
                "showAllDayEvents, selectedCalendarIdsCsv) VALUES " +
                "(1, 'Work', 0, 1, 'VERTICAL_STACK_BOLD_HOUR', 'POPPINS', 'THEME_INVERTED', 'ACCENT_PRIMARY', 1, 1, 'FULL', " +
                "'MANROPE', 'ACCENT_SECONDARY', 'SEMI_BOLD', 'RIGHT', 'CENTER', 180.0, 1.2, NULL, NULL, NULL, 0, 'LEFT', " +
                "'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', 0, 0, 'ICONS', 0, 1, NULL)",
        )
        dbV22.close()

        // When migrating to v23
        val dbV23 = helper.runMigrationsAndValidate(TEST_DB, 23, true, Migrations.MIGRATION_22_23)

        // Then the row survived, every surviving column intact (including the clock's own
        // font/color/alignment, untouched — only the calendar-specific columns were dropped)
        val cursor = dbV23.query("SELECT name, clockFontOption, clockAlignment, clockScale FROM facets WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        assertEquals("POPPINS", cursor.getString(cursor.getColumnIndexOrThrow("clockFontOption")))
        assertEquals("RIGHT", cursor.getString(cursor.getColumnIndexOrThrow("clockAlignment")))
        assertEquals(1.2f, cursor.getFloat(cursor.getColumnIndexOrThrow("clockScale")), 0.0001f)
        cursor.close()

        // ...and the four calendar-style columns are actually gone from the table, not just unread
        assertThrows(android.database.sqlite.SQLiteException::class.java) {
            dbV23.query("SELECT calendarFontOption FROM facets WHERE id = 1").close()
        }
        assertThrows(android.database.sqlite.SQLiteException::class.java) {
            dbV23.query("SELECT calendarColorOption FROM facets WHERE id = 1").close()
        }
        assertThrows(android.database.sqlite.SQLiteException::class.java) {
            dbV23.query("SELECT calendarFontWeight FROM facets WHERE id = 1").close()
        }
        assertThrows(android.database.sqlite.SQLiteException::class.java) {
            dbV23.query("SELECT calendarAlignment FROM facets WHERE id = 1").close()
        }
    }

    @Test
    fun migration23To24ResetsLookFieldsToLauncherDefaultOnlyForFacetsNotOverridingThatSection() {
        // Given a v23 database with two facet rows: one NOT overriding apps/dock (its own
        // appRowPosition/appRowPresentation/appListVerticalAlignment/dockDisplayMode columns are
        // stale — never read while those flags were false) and one that IS overriding both, with
        // real explicitly-chosen values that must survive untouched.
        val dbV23 = helper.createDatabase(TEST_DB, 23)
        dbV23.execSQL(
            "INSERT INTO facets (id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption, " +
                "clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle, clockAlignment, clockZoneHeightDp, " +
                "clockScale, clockWidgetAppWidgetId, clockWidgetWidthDp, clockWidgetHeightDp, overrideApps, appRowPosition, " +
                "appRowPresentation, listContentMode, appsToShowCount, appListVerticalAlignment, overridingFavorites, " +
                "overrideDock, dockDisplayMode, overrideCalendar, showAllDayEvents, selectedCalendarIdsCsv) VALUES " +
                "(1, 'Inheriting', 0, 0, 'LIGHT_STACK', 'SYSTEM', 'THEME', 'ACCENT_PRIMARY', 0, 0, 'FULL', 'LEFT', NULL, " +
                "0.8, NULL, NULL, NULL, 0, 'RIGHT', 'TEXT_ONLY', 'FAVORITES', 6, 'TOP', 0, 0, 'TEXT', 0, 1, NULL), " +
                "(2, 'Overriding', 1, 0, 'LIGHT_STACK', 'SYSTEM', 'THEME', 'ACCENT_PRIMARY', 0, 0, 'FULL', 'LEFT', NULL, " +
                "0.8, NULL, NULL, NULL, 1, 'CENTER', 'ICON_ONLY', 'FAVORITES', 6, 'TOP', 0, 1, 'TEXT', 0, 1, NULL)",
        )
        dbV23.close()

        // When migrating to v24
        val dbV24 = helper.runMigrationsAndValidate(TEST_DB, 24, true, Migrations.MIGRATION_23_24)

        // Then the non-overriding facet's stale look values reset to LAUNCHER_DEFAULT — it keeps
        // inheriting the global default, not the last value that happened to be sitting there
        val inheriting = dbV24.query(
            "SELECT appRowPosition, appRowPresentation, appListVerticalAlignment, dockDisplayMode FROM facets WHERE id = 1",
        )
        assertTrue(inheriting.moveToFirst())
        assertEquals("LAUNCHER_DEFAULT", inheriting.getString(inheriting.getColumnIndexOrThrow("appRowPosition")))
        assertEquals("LAUNCHER_DEFAULT", inheriting.getString(inheriting.getColumnIndexOrThrow("appRowPresentation")))
        assertEquals("LAUNCHER_DEFAULT", inheriting.getString(inheriting.getColumnIndexOrThrow("appListVerticalAlignment")))
        assertEquals("LAUNCHER_DEFAULT", inheriting.getString(inheriting.getColumnIndexOrThrow("dockDisplayMode")))
        inheriting.close()

        // ...and the overriding facet's real, explicitly-chosen values are untouched
        val overriding = dbV24.query(
            "SELECT appRowPosition, appRowPresentation, appListVerticalAlignment, dockDisplayMode FROM facets WHERE id = 2",
        )
        assertTrue(overriding.moveToFirst())
        assertEquals("CENTER", overriding.getString(overriding.getColumnIndexOrThrow("appRowPosition")))
        assertEquals("ICON_ONLY", overriding.getString(overriding.getColumnIndexOrThrow("appRowPresentation")))
        assertEquals("TOP", overriding.getString(overriding.getColumnIndexOrThrow("appListVerticalAlignment")))
        assertEquals("TEXT", overriding.getString(overriding.getColumnIndexOrThrow("dockDisplayMode")))
        overriding.close()
    }

    @Test
    fun migration24To25AddsAppListLayoutColumnsDefaultingToLauncherDefault() {
        // Given a v24 database with one real facet row (every column NOT NULL at that version)
        val dbV24 = helper.createDatabase(TEST_DB, 24)
        dbV24.execSQL(
            "INSERT INTO facets (id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption, " +
                "clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle, clockAlignment, clockZoneHeightDp, " +
                "clockScale, clockWidgetAppWidgetId, clockWidgetWidthDp, clockWidgetHeightDp, overrideApps, appRowPosition, " +
                "appRowPresentation, listContentMode, appsToShowCount, appListVerticalAlignment, overridingFavorites, " +
                "overrideDock, dockDisplayMode, overrideCalendar, showAllDayEvents, selectedCalendarIdsCsv) VALUES " +
                "(1, 'Work', 0, 0, 'LIGHT_STACK', 'SYSTEM', 'THEME', 'ACCENT_PRIMARY', 0, 0, 'FULL', 'LEFT', NULL, " +
                "0.8, NULL, NULL, NULL, 0, 'RIGHT', 'TEXT_ONLY', 'FAVORITES', 6, 'TOP', 0, 0, 'TEXT', 0, 1, NULL)",
        )
        dbV24.close()

        // When migrating to v25
        val dbV25 = helper.runMigrationsAndValidate(TEST_DB, 25, true, Migrations.MIGRATION_24_25)

        // Then the existing row survived (unrelated columns untouched), and the 4 new columns
        // default to LAUNCHER_DEFAULT — every pre-existing facet keeps inheriting the global
        // layout/column-alignment/grid settings rather than landing on some arbitrary real value.
        val cursor = dbV25.query(
            "SELECT name, appRowPosition, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode FROM facets WHERE id = 1",
        )
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        assertEquals("RIGHT", cursor.getString(cursor.getColumnIndexOrThrow("appRowPosition")))
        assertEquals("LAUNCHER_DEFAULT", cursor.getString(cursor.getColumnIndexOrThrow("appListLayout")))
        assertEquals("LAUNCHER_DEFAULT", cursor.getString(cursor.getColumnIndexOrThrow("appListColumnAlignment")))
        assertEquals("LAUNCHER_DEFAULT", cursor.getString(cursor.getColumnIndexOrThrow("appListGridColumns")))
        assertEquals("LAUNCHER_DEFAULT", cursor.getString(cursor.getColumnIndexOrThrow("appListGridDisplayMode")))
        cursor.close()
    }

    @Test
    fun migration25To26CreatesAutomationRulesTableWithItsForeignKeys() {
        // Given a v25 database with two facets
        val dbV25 = helper.createDatabase(TEST_DB, 25)
        insertFacetV25(dbV25, id = 1, name = "Work")
        insertFacetV25(dbV25, id = 2, name = "Home")
        dbV25.close()

        // When migrating to v26 (Room also validates the result against the exported v26 schema)
        val dbV26 = helper.runMigrationsAndValidate(TEST_DB, 26, true, Migrations.MIGRATION_25_26)

        // Then the existing facets survived and the new table accepts a rule that references them
        val facets = dbV26.query("SELECT COUNT(*) FROM facets")
        assertTrue(facets.moveToFirst())
        assertEquals(2, facets.getInt(0))
        facets.close()
        dbV26.execSQL(
            "INSERT INTO automation_rules (id, position, enabled, targetFacetId, endBehavior, endFacetId, triggerType, " +
                "negated, scheduleDays, scheduleStartMinute, scheduleEndMinute, deviceAddress, deviceName, wifiSsid, batteryThreshold, " +
                "batteryDirection) " +
                "VALUES (1, 0, 1, 1, 'SWITCH_TO', 2, 'SCHEDULE', 0, 31, 540, 1080, NULL, NULL, NULL, NULL, NULL)",
        )

        // And deleting the end facet clears it, while deleting the target facet removes the rule
        // (MigrationTestHelper's database leaves foreign keys off, unlike the Room-built one)
        dbV26.execSQL("PRAGMA foreign_keys = ON")
        dbV26.execSQL("DELETE FROM facets WHERE id = 2")
        val afterEndFacetDelete = dbV26.query("SELECT endFacetId FROM automation_rules WHERE id = 1")
        assertTrue(afterEndFacetDelete.moveToFirst())
        assertTrue(afterEndFacetDelete.isNull(0))
        afterEndFacetDelete.close()
        dbV26.execSQL("DELETE FROM facets WHERE id = 1")
        val remaining = dbV26.query("SELECT COUNT(*) FROM automation_rules")
        assertTrue(remaining.moveToFirst())
        assertEquals(0, remaining.getInt(0))
        remaining.close()
    }

    @Test
    fun migration26To27AddsCalendarDisplayColumnsDefaultingToIndicatorOnAndThreeItems() {
        // Given a v26 database with an existing facet (v26 only added a table, so the v25 row shape is valid)
        val dbV26 = helper.createDatabase(TEST_DB, 26)
        insertFacetV25(dbV26, id = 1, name = "Work")
        dbV26.close()

        // When migrating to v27 (Room also validates the result against the exported v27 schema)
        val dbV27 = helper.runMigrationsAndValidate(TEST_DB, 27, true, Migrations.MIGRATION_26_27)

        // Then the existing facet keeps its data and gets the old behaviour: indicator on, 3 items
        val cursor = dbV27.query("SELECT name, showCalendarIndicator, calendarItemsToShow FROM facets WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("Work", cursor.getString(0))
        assertEquals(1, cursor.getInt(1))
        assertEquals(3, cursor.getInt(2))
        cursor.close()
    }

    @Test
    fun migration27To28FoldsTheEightPlacementTablesIntoTwoWithoutLosingOrMisfilingAnyRow() {
        // Given a v27 database with facets 1 and 2, folders 10 and 11, and rows in all eight old tables
        val dbV27 = helper.createDatabase(TEST_DB, 27)
        insertFacetV27(dbV27, id = 1, name = "Work")
        insertFacetV27(dbV27, id = 2, name = "Home")
        dbV27.execSQL("INSERT INTO folders (id, name) VALUES (10, 'Social'), (11, 'Tools')")
        // (id, pkg, activity, position, profile, userId) — a work-profile row (userId 10) is included on purpose
        dbV27.execSQL("INSERT INTO dock_apps (packageName, activityName, position, profile, userId) VALUES ('d.one', '.A', 0, 'PERSONAL', 0), ('d.work', '.A', 1, 'WORK', 10)")
        dbV27.execSQL("INSERT INTO facet_dock_apps (facetId, packageName, activityName, position, profile, userId) VALUES (1, 'fd.one', '.A', 0, 'PERSONAL', 0), (2, 'fd.two', '.A', 0, 'PERSONAL', -1)")
        dbV27.execSQL("INSERT INTO favorite_apps (facetId, packageName, activityName, position, profile, userId) VALUES (1, 'f.one', '.A', 0, 'PERSONAL', 0), (1, 'f.two', '.A', 1, 'WORK', 10)")
        dbV27.execSQL("INSERT INTO default_favorite_apps (packageName, activityName, position, profile, userId) VALUES ('df.one', '.A', 0, 'PERSONAL', 0), ('df.two', '.A', 1, 'PERSONAL', 0)")
        dbV27.execSQL("INSERT INTO dock_folder_placements (folderId, position) VALUES (10, 2)")
        dbV27.execSQL("INSERT INTO facet_dock_folder_placements (facetId, folderId, position) VALUES (1, 10, 1)")
        dbV27.execSQL("INSERT INTO favorite_folder_placements (facetId, folderId, position) VALUES (1, 11, 2), (2, 10, 0)")
        dbV27.execSQL("INSERT INTO default_favorite_folder_placements (folderId, position) VALUES (11, 2)")
        dbV27.close()

        // When migrating to v28 (Room also validates the result against the exported v28 schema)
        val dbV28 = helper.runMigrationsAndValidate(TEST_DB, 28, true, Migrations.MIGRATION_27_28)

        // Then every app row is in the right list and owner, with its fields and order intact
        fun apps(): List<String> {
            val cursor = dbV28.query("SELECT list, facetId, ownerKey, packageName, activityName, position, profile, userId FROM app_placements ORDER BY list, ownerKey, position")
            val rows = mutableListOf<String>()
            while (cursor.moveToNext()) {
                val facet = if (cursor.isNull(1)) "null" else cursor.getLong(1).toString()
                rows += "${cursor.getString(0)}|$facet|${cursor.getLong(2)}|${cursor.getString(3)}|${cursor.getString(4)}|${cursor.getInt(5)}|${cursor.getString(6)}|${cursor.getInt(7)}"
            }
            cursor.close()
            return rows
        }
        assertEquals(
            listOf(
                "DOCK|null|0|d.one|.A|0|PERSONAL|0",
                "DOCK|null|0|d.work|.A|1|WORK|10",
                "DOCK|1|1|fd.one|.A|0|PERSONAL|0",
                "DOCK|2|2|fd.two|.A|0|PERSONAL|-1",
                "FAVORITES|null|0|df.one|.A|0|PERSONAL|0",
                "FAVORITES|null|0|df.two|.A|1|PERSONAL|0",
                "FAVORITES|1|1|f.one|.A|0|PERSONAL|0",
                "FAVORITES|1|1|f.two|.A|1|WORK|10",
            ),
            apps(),
        )

        // And every folder placement is in the right list and owner
        val folderCursor = dbV28.query("SELECT list, facetId, ownerKey, folderId, position FROM folder_placements ORDER BY list, ownerKey, folderId")
        val folderRows = mutableListOf<String>()
        while (folderCursor.moveToNext()) {
            val facet = if (folderCursor.isNull(1)) "null" else folderCursor.getLong(1).toString()
            folderRows += "${folderCursor.getString(0)}|$facet|${folderCursor.getLong(2)}|${folderCursor.getLong(3)}|${folderCursor.getInt(4)}"
        }
        folderCursor.close()
        assertEquals(
            listOf("DOCK|null|0|10|2", "DOCK|1|1|10|1", "FAVORITES|null|0|11|2", "FAVORITES|1|1|11|2", "FAVORITES|2|2|10|0"),
            folderRows,
        )

        // And the eight old tables are gone
        val tables = dbV28.query("SELECT name FROM sqlite_master WHERE type = 'table'")
        val names = mutableSetOf<String>()
        while (tables.moveToNext()) names += tables.getString(0)
        tables.close()
        assertTrue(names.intersect(OLD_PLACEMENT_TABLES).isEmpty())

        // And deleting a facet still cascades to its rows, leaving the launcher-wide ones alone
        dbV28.execSQL("PRAGMA foreign_keys = ON")
        dbV28.execSQL("DELETE FROM facets WHERE id = 1")
        assertEquals(listOf("DOCK|null|0|d.one|.A|0|PERSONAL|0", "DOCK|null|0|d.work|.A|1|WORK|10", "DOCK|2|2|fd.two|.A|0|PERSONAL|-1", "FAVORITES|null|0|df.one|.A|0|PERSONAL|0", "FAVORITES|null|0|df.two|.A|1|PERSONAL|0"), apps())
    }

    @Test
    fun migration28To29AddsAnEmptyLandscapeOrderToEveryWidgetWithoutChangingThem() {
        // Given a v28 database with two placed widgets (one a work-profile widget)
        val dbV28 = helper.createDatabase(TEST_DB, 28)
        dbV28.execSQL(
            "INSERT INTO widget_placements (appWidgetId, providerPackageName, providerClassName, row, col, colSpan, rowSpan, profile, userId) " +
                "VALUES (1, 'com.example.a', '.A', 0, 0, 2, 2, 'PERSONAL', 0), (2, 'com.example.b', '.B', 2, 1, 3, 1, 'WORK', 10)",
        )
        dbV28.close()

        // When migrating to v29 (Room also validates the result against the exported v29 schema)
        val dbV29 = helper.runMigrationsAndValidate(TEST_DB, 29, true, Migrations.MIGRATION_28_29)

        // Then both widgets are unchanged and neither has a landscape order yet
        val cursor = dbV29.query("SELECT appWidgetId, row, col, colSpan, rowSpan, profile, userId, landscapeOrder FROM widget_placements ORDER BY appWidgetId")
        val rows = mutableListOf<String>()
        while (cursor.moveToNext()) {
            rows += "${cursor.getInt(0)}|${cursor.getInt(1)}|${cursor.getInt(2)}|${cursor.getInt(3)}|${cursor.getInt(4)}|${cursor.getString(5)}|${cursor.getInt(6)}|${cursor.isNull(7)}"
        }
        cursor.close()
        assertEquals(listOf("1|0|0|2|2|PERSONAL|0|true", "2|2|1|3|1|WORK|10|true"), rows)

        // And an order can be written afterwards
        dbV29.execSQL("UPDATE widget_placements SET landscapeOrder = 4 WHERE appWidgetId = 2")
        val ordered = dbV29.query("SELECT landscapeOrder FROM widget_placements WHERE appWidgetId = 2")
        ordered.moveToFirst()
        assertEquals(4, ordered.getInt(0))
        ordered.close()
    }

    @Test
    fun migration29To30AddsEmptyLandscapeClockWidgetSizesToEveryFacetWithoutChangingThem() {
        // Given a v29 database with a facet that has a portrait clock widget size
        val dbV29 = helper.createDatabase(TEST_DB, 29)
        insertFacetV27(dbV29, id = 1, name = "Work")
        dbV29.execSQL("UPDATE facets SET clockWidgetAppWidgetId = 7, clockWidgetWidthDp = 180, clockWidgetHeightDp = 90 WHERE id = 1")
        dbV29.close()

        // When migrating to v30 (Room also validates the result against the exported v30 schema)
        val dbV30 = helper.runMigrationsAndValidate(TEST_DB, 30, true, Migrations.MIGRATION_29_30)

        // Then the portrait size is kept and there is no landscape size yet
        val cursor = dbV30.query("SELECT clockWidgetWidthDp, clockWidgetHeightDp, landscapeClockWidgetWidthDp, landscapeClockWidgetHeightDp FROM facets WHERE id = 1")
        cursor.moveToFirst()
        assertEquals(180, cursor.getInt(0))
        assertEquals(90, cursor.getInt(1))
        assertTrue(cursor.isNull(2) && cursor.isNull(3))
        cursor.close()
    }

    @Test
    fun migration30To31AddsEmptyLandscapeClockPlacementToEveryFacetWithoutChangingIt() {
        // Given a v30 database with a facet that has a portrait clock placement
        val dbV30 = helper.createDatabase(TEST_DB, 30)
        insertFacetV27(dbV30, id = 1, name = "Work")
        dbV30.execSQL("UPDATE facets SET clockAlignment = 'RIGHT', clockZoneHeightDp = 240.0, clockScale = 1.3 WHERE id = 1")
        dbV30.close()

        // When migrating to v31 (Room also validates the result against the exported v31 schema)
        val dbV31 = helper.runMigrationsAndValidate(TEST_DB, 31, true, Migrations.MIGRATION_30_31)

        // Then the portrait placement is kept and the landscape one is empty
        val cursor = dbV31.query("SELECT clockAlignment, clockZoneHeightDp, clockScale, landscapeClockAlignment, landscapeClockZoneHeightDp, landscapeClockScale FROM facets WHERE id = 1")
        cursor.moveToFirst()
        assertEquals("RIGHT", cursor.getString(0))
        assertEquals(240.0, cursor.getDouble(1), 0.001)
        assertEquals(1.3, cursor.getDouble(2), 0.001)
        assertTrue(cursor.isNull(3) && cursor.isNull(4) && cursor.isNull(5))
        cursor.close()
    }

    @Test
    fun migration31To32AddsEmptyLandscapeListAlignmentToEveryFacetWithoutChangingIt() {
        // Given a v31 database with a facet that has a portrait list alignment
        val dbV31 = helper.createDatabase(TEST_DB, 31)
        insertFacetV27(dbV31, id = 1, name = "Work")
        dbV31.execSQL("UPDATE facets SET appRowPosition = 'RIGHT', appListVerticalAlignment = 'TOP' WHERE id = 1")
        dbV31.close()

        // When migrating to v32 (Room also validates the result against the exported v32 schema)
        val dbV32 = helper.runMigrationsAndValidate(TEST_DB, 32, true, Migrations.MIGRATION_31_32)

        // Then the portrait alignment is kept and the landscape one is empty
        val cursor = dbV32.query("SELECT appRowPosition, appListVerticalAlignment, landscapeAppRowPosition, landscapeAppListVerticalAlignment, landscapeAppListColumnAlignment FROM facets WHERE id = 1")
        cursor.moveToFirst()
        assertEquals("RIGHT", cursor.getString(0))
        assertEquals("TOP", cursor.getString(1))
        assertTrue(cursor.isNull(2) && cursor.isNull(3) && cursor.isNull(4))
        cursor.close()
    }

    @Test
    fun migration32To33KeepsFacetsLookingTheSameAndAddsEmptyWeatherTables() {
        // Given a v32 database with a facet
        val dbV32 = helper.createDatabase(TEST_DB, 32)
        insertFacetV27(dbV32, id = 1, name = "Work")
        dbV32.close()

        // When migrating to v33 (Room also validates the result against the exported v33 schema)
        val dbV33 = helper.runMigrationsAndValidate(TEST_DB, 33, true, Migrations.MIGRATION_32_33)

        // Then the facet shows the alarm and battery and not weather, as before
        val facet = dbV33.query("SELECT clockShowAlarm, clockShowBattery, clockShowWeather FROM facets WHERE id = 1")
        facet.moveToFirst()
        assertEquals(1, facet.getInt(0))
        assertEquals(1, facet.getInt(1))
        assertEquals(0, facet.getInt(2))
        facet.close()

        // And both weather tables exist and are empty
        for (table in listOf("weather_hours", "weather_meta")) {
            val rows = dbV33.query("SELECT COUNT(*) FROM $table")
            rows.moveToFirst()
            assertEquals(0, rows.getInt(0))
            rows.close()
        }
    }

    @Test
    fun migration33To34GivesExistingFacetsTheColouredWeatherIconStyle() {
        // Given a v32 database with a facet (a v33 row needs the accessory columns, which the 32 to 33 step adds)
        val dbV32 = helper.createDatabase(TEST_DB, 32)
        insertFacetV27(dbV32, id = 1, name = "Work")
        dbV32.close()

        // When migrating through v33 to v34 (Room also validates the result against the exported v34 schema)
        val dbV34 = helper.runMigrationsAndValidate(TEST_DB, 34, true, Migrations.MIGRATION_32_33, Migrations.MIGRATION_33_34)

        // Then the facet carries the coloured default
        val facet = dbV34.query("SELECT clockWeatherIconStyle FROM facets WHERE id = 1")
        facet.moveToFirst()
        assertEquals("COLORED", facet.getString(0))
        facet.close()
    }

    @Test
    fun migration34To35MovesEachHostedClockWidgetIntoAOneItemStackAndGivesOtherFacetsTheNativeClock() {
        // Given a v32 database with one facet that hosts a clock widget (sized, with landscape values) and one on the native clock
        val dbV32 = helper.createDatabase(TEST_DB, 32)
        insertFacetV27(dbV32, id = 1, name = "Work")
        insertFacetV27(dbV32, id = 2, name = "Home")
        dbV32.execSQL(
            "UPDATE facets SET clockWidgetAppWidgetId = 77, clockWidgetWidthDp = 300, clockWidgetHeightDp = 150, " +
                "clockAlignment = 'CENTER', landscapeClockWidgetWidthDp = 400, landscapeClockWidgetHeightDp = 120, " +
                "landscapeClockAlignment = 'RIGHT' WHERE id = 1",
        )
        dbV32.close()

        // When migrating through v33 and v34 to v35 (Room also validates the result against the exported v35 schema)
        val dbV35 = helper.runMigrationsAndValidate(
            TEST_DB, 35, true, Migrations.MIGRATION_32_33, Migrations.MIGRATION_33_34, Migrations.MIGRATION_34_35,
        )

        // Then the widget facet has one WIDGET item at position 0 carrying its size and alignment
        val items = dbV35.query(
            "SELECT facetId, position, kind, appWidgetId, widthDp, heightDp, alignment, landscapeWidthDp, landscapeHeightDp, landscapeAlignment " +
                "FROM clock_stack_items WHERE facetId = 1",
        )
        assertEquals(1, items.count)
        items.moveToFirst()
        assertEquals(1, items.getInt(0))
        assertEquals(0, items.getInt(1))
        assertEquals("WIDGET", items.getString(2))
        assertEquals(77, items.getInt(3))
        assertEquals(300, items.getInt(4))
        assertEquals(150, items.getInt(5))
        assertEquals("CENTER", items.getString(6))
        assertEquals(400, items.getInt(7))
        assertEquals(120, items.getInt(8))
        assertEquals("RIGHT", items.getString(9))
        items.close()

        // And the facet that was on its native clock gets one CLOCK page at position 0, so it keeps its look
        val clockOnly = dbV35.query("SELECT position, kind, appWidgetId FROM clock_stack_items WHERE facetId = 2")
        assertEquals(1, clockOnly.count)
        clockOnly.moveToFirst()
        assertEquals(0, clockOnly.getInt(0))
        assertEquals("CLOCK", clockOnly.getString(1))
        assertEquals(true, clockOnly.isNull(2))
        clockOnly.close()

        // And no facet is left without a page
        val total = dbV35.query("SELECT COUNT(*) FROM clock_stack_items")
        total.moveToFirst()
        assertEquals(2, total.getInt(0))
        total.close()
    }

    @Test
    fun migration35To36LetsAFacetThatOverrodeTheClockKeepOwningItsPlacement() {
        // Given a v32 database with a facet that overrides the clock and one that does not
        val dbV32 = helper.createDatabase(TEST_DB, 32)
        insertFacetV27(dbV32, id = 1, name = "Work")
        insertFacetV27(dbV32, id = 2, name = "Home")
        dbV32.execSQL("UPDATE facets SET overrideClock = 1 WHERE id = 1")
        dbV32.close()

        // When migrating through to v36 (Room also validates the result against the exported v36 schema)
        val dbV36 = helper.runMigrationsAndValidate(
            TEST_DB, 36, true,
            Migrations.MIGRATION_32_33, Migrations.MIGRATION_33_34, Migrations.MIGRATION_34_35, Migrations.MIGRATION_35_36,
        )

        // Then the overriding facet owns its placement, and the other keeps showing the launcher's fallback
        val owns = dbV36.query("SELECT id, clockPlacementOwn FROM facets ORDER BY id")
        owns.moveToFirst()
        assertEquals(1, owns.getInt(1))
        owns.moveToNext()
        assertEquals(0, owns.getInt(1))
        owns.close()
    }

    @Test
    fun migration36To37GivesExistingFacetsTheLauncherShrinkToFit() {
        // Given a v32 database with a facet
        val dbV32 = helper.createDatabase(TEST_DB, 32)
        insertFacetV27(dbV32, id = 1, name = "Work")
        dbV32.close()

        // When migrating through to v37 (Room also validates the result against the exported v37 schema)
        val dbV37 = helper.runMigrationsAndValidate(
            TEST_DB, 37, true,
            Migrations.MIGRATION_32_33, Migrations.MIGRATION_33_34, Migrations.MIGRATION_34_35, Migrations.MIGRATION_35_36,
            Migrations.MIGRATION_36_37,
        )

        // Then the facet follows the launcher-wide Shrink list to fit
        val shrink = dbV37.query("SELECT appListShrinkToFit FROM facets")
        shrink.moveToFirst()
        assertEquals("LAUNCHER_DEFAULT", shrink.getString(0))
        shrink.close()
    }

    @Test
    fun migration37To38KeepsPlacementsAndLeavesTheNativeTypeEmpty() {
        // Given a v37 database with a hosted widget placement
        val dbV37 = helper.createDatabase(TEST_DB, 37)
        dbV37.execSQL(
            "INSERT INTO widget_placements (appWidgetId, providerPackageName, providerClassName, row, col, colSpan, rowSpan, profile, userId) " +
                "VALUES (5, 'com.example.widget', '.WidgetProvider', 1, 2, 2, 2, 'PERSONAL', -1)",
        )
        dbV37.close()

        // When migrating to v38 (Room also validates the result against the exported v38 schema)
        val dbV38 = helper.runMigrationsAndValidate(TEST_DB, 38, true, Migrations.MIGRATION_37_38)

        // Then the placement is intact and is not a native widget
        val cursor = dbV38.query("SELECT appWidgetId, row, col, nativeWidgetType FROM widget_placements")
        cursor.moveToFirst()
        assertEquals(5, cursor.getInt(0))
        assertEquals(1, cursor.getInt(1))
        assertEquals(2, cursor.getInt(2))
        assertTrue(cursor.isNull(3))
        cursor.close()
    }

    @Test
    fun migration38To39KeepsPlacementsAndLeavesTheWidgetConfigEmpty() {
        // Given a v38 database with a native widget placement
        val dbV38 = helper.createDatabase(TEST_DB, 38)
        dbV38.execSQL(
            "INSERT INTO widget_placements (appWidgetId, providerPackageName, providerClassName, row, col, colSpan, rowSpan, profile, userId, nativeWidgetType) " +
                "VALUES (-1, '', '', 0, 0, 4, 2, 'PERSONAL', -1, 'AGENDA')",
        )
        dbV38.close()

        // When migrating to v39 (Room also validates the result against the exported v39 schema)
        val dbV39 = helper.runMigrationsAndValidate(TEST_DB, 39, true, Migrations.MIGRATION_38_39)

        // Then the placement is intact and follows the launcher-wide settings
        val cursor = dbV39.query("SELECT appWidgetId, nativeWidgetType, nativeWidgetConfig FROM widget_placements")
        cursor.moveToFirst()
        assertEquals(-1, cursor.getInt(0))
        assertEquals("AGENDA", cursor.getString(1))
        assertTrue(cursor.isNull(2))
        cursor.close()
    }

    @Test
    fun migration39To40KeepsStackItemsAndLeavesTheWidgetConfigEmpty() {
        // Given a v39 database with a native stack page
        val dbV39 = helper.createDatabase(TEST_DB, 39)
        dbV39.execSQL("INSERT INTO clock_stack_items (id, facetId, position, kind, nativeWidgetType) VALUES (3, 1, 0, 'NATIVE_WIDGET', 'WEATHER')")
        dbV39.close()

        // When migrating to v40 (Room also validates the result against the exported v40 schema)
        val dbV40 = helper.runMigrationsAndValidate(TEST_DB, 40, true, Migrations.MIGRATION_39_40)

        // Then the page is intact and follows the launcher-wide settings
        val cursor = dbV40.query("SELECT id, nativeWidgetType, nativeWidgetConfig FROM clock_stack_items")
        cursor.moveToFirst()
        assertEquals(3, cursor.getInt(0))
        assertEquals("WEATHER", cursor.getString(1))
        assertTrue(cursor.isNull(2))
        cursor.close()
    }

    @Test
    fun migration40To41KeepsFacetsAndLeavesTheirClockWeatherLocationEmpty() {
        // Given a v32 database with a facet
        val dbV32 = helper.createDatabase(TEST_DB, 32)
        insertFacetV27(dbV32, id = 1, name = "Work")
        dbV32.close()

        // When migrating through to v41 (Room also validates the result against the exported v41 schema)
        val dbV41 = helper.runMigrationsAndValidate(
            TEST_DB, 41, true,
            Migrations.MIGRATION_32_33, Migrations.MIGRATION_33_34, Migrations.MIGRATION_34_35, Migrations.MIGRATION_35_36,
            Migrations.MIGRATION_36_37, Migrations.MIGRATION_37_38, Migrations.MIGRATION_38_39, Migrations.MIGRATION_39_40,
            Migrations.MIGRATION_40_41,
        )

        // Then the facet is intact and follows Weather settings
        val cursor = dbV41.query("SELECT name, clockWeatherLocation FROM facets")
        cursor.moveToFirst()
        assertEquals("Work", cursor.getString(0))
        assertTrue(cursor.isNull(1))
        cursor.close()
    }

    @Test
    fun migration41To42RewritesTabSeparatedWidgetSettingsAsJson() {
        // Given a v41 database holding old-form settings on a Hub widget, two Home pages and a facet's clock weather location
        helper.createDatabase(TEST_DB, 32).also { insertFacetV27(it, id = 1, name = "Work") }.close()
        val dbV41 = helper.runMigrationsAndValidate(
            TEST_DB, 41, true,
            Migrations.MIGRATION_32_33, Migrations.MIGRATION_33_34, Migrations.MIGRATION_34_35, Migrations.MIGRATION_35_36,
            Migrations.MIGRATION_36_37, Migrations.MIGRATION_37_38, Migrations.MIGRATION_38_39, Migrations.MIGRATION_39_40,
            Migrations.MIGRATION_40_41,
        )
        fun hubWidget(id: Int, type: String, config: String?) = dbV41.execSQL(
            "INSERT INTO widget_placements (appWidgetId, providerPackageName, providerClassName, row, col, colSpan, rowSpan, profile, userId, " +
                "nativeWidgetType, nativeWidgetConfig) VALUES (?, '', '', 0, 0, 4, 2, 'PERSONAL', 0, ?, ?)",
            arrayOf<Any?>(id, type, config),
        )
        hubWidget(-1, "WEATHER", "wx\tcity\tOslo\t59.91\t10.75\tEurope/Oslo")
        hubWidget(-2, "AGENDA", "cal\t7\t3\nallday\t0")
        hubWidget(-3, "NOW_PLAYING", null)
        // (the facet already has its clock page, row 1, from the migration that introduced the stack)
        dbV41.execSQL("INSERT INTO clock_stack_items (id, facetId, position, kind, nativeWidgetType, nativeWidgetConfig) VALUES (2, 1, 1, 'NATIVE_WIDGET', 'WEATHER', 'wx\tcurrent')")
        dbV41.execSQL("UPDATE facets SET clockWeatherLocation = 'wx\tcurrent' WHERE id = 1")
        dbV41.close()

        // When migrating to v42 (Room also validates the result against the exported v42 schema)
        val dbV42 = helper.runMigrationsAndValidate(TEST_DB, 42, true, Migrations.MIGRATION_41_42)
        fun stored(sql: String) = dbV42.query(sql).use { it.moveToFirst(); it.getString(0) }

        // Then each setting reads as the same choice in the current form, and a widget with none still has none
        val oslo = decodeNativeWidgetConfig(stored("SELECT nativeWidgetConfig FROM widget_placements WHERE appWidgetId = -1"))
        assertEquals(WidgetWeatherLocation.City(WeatherCity("Oslo", 59.91, 10.75, "Europe/Oslo")), oslo.weatherLocation)
        val agenda = decodeNativeWidgetConfig(stored("SELECT nativeWidgetConfig FROM widget_placements WHERE appWidgetId = -2"))
        assertEquals(setOf("3", "7"), agenda.calendarIds)
        assertEquals(false, agenda.showAllDayEvents)
        assertNull(stored("SELECT nativeWidgetConfig FROM widget_placements WHERE appWidgetId = -3"))
        assertEquals(WidgetWeatherLocation.Current, decodeNativeWidgetConfig(stored("SELECT nativeWidgetConfig FROM clock_stack_items WHERE id = 2")).weatherLocation)
        assertNull(stored("SELECT nativeWidgetConfig FROM clock_stack_items WHERE id = 1"))
        assertEquals(WidgetWeatherLocation.Current, decodeWeatherLocation(stored("SELECT clockWeatherLocation FROM facets WHERE id = 1")))
        assertTrue(stored("SELECT nativeWidgetConfig FROM widget_placements WHERE appWidgetId = -2").startsWith("{"))
    }

    private val launcherClock = ClockWidgetConfig(
        templateId = ClockTemplateId.DATE_FORWARD, use24HourTime = true, showWeather = true,
        calendar = ClockCalendarConfig(itemsToShow = 2, calendarIds = setOf("9")),
    )

    /** A v42 database with three facets (each with its clock page): 1 overrides the clock and calendar, 2 overrides nothing, 3 overrides only the calendar. */
    private fun createV42WithClockFacets() {
        helper.createDatabase(TEST_DB, 32).also {
            insertFacetV27(it, id = 1, name = "Work")
            insertFacetV27(it, id = 2, name = "Home")
            insertFacetV27(it, id = 3, name = "Play")
        }.close()
        val dbV42 = helper.runMigrationsAndValidate(
            TEST_DB, 42, true,
            Migrations.MIGRATION_32_33, Migrations.MIGRATION_33_34, Migrations.MIGRATION_34_35, Migrations.MIGRATION_35_36,
            Migrations.MIGRATION_36_37, Migrations.MIGRATION_37_38, Migrations.MIGRATION_38_39, Migrations.MIGRATION_39_40,
            Migrations.MIGRATION_40_41, Migrations.MIGRATION_41_42,
        )
        dbV42.execSQL(
            "UPDATE facets SET overrideClock = 1, clockTemplateId = 'LIGHT_STACK', use24HourTime = 0, clockShowWeather = 0, " +
                "clockShowAlarm = 0, overrideCalendar = 1, selectedCalendarIdsCsv = '3,4', calendarItemsToShow = 4, " +
                "clockScale = 1.1, clockAlignment = 'RIGHT', clockPlacementOwn = 1 WHERE id = 1",
        )
        dbV42.execSQL("UPDATE facets SET overrideCalendar = 1, showAllDayEvents = 0, selectedCalendarIdsCsv = '', calendarItemsToShow = 1 WHERE id = 3")
        dbV42.close()
    }

    private fun clockOf(db: androidx.sqlite.db.SupportSQLiteDatabase, facetId: Long): ClockWidgetConfig? =
        db.query("SELECT nativeWidgetConfig FROM clock_stack_items WHERE facetId = $facetId AND kind = 'CLOCK'").use {
            assertTrue(it.moveToFirst())
            decodeNativeWidgetConfig(it.getString(0)).clock
        }

    @Test
    fun migration42To43GivesEachClockPageTheSettingsItShowedFromItsFacetOrTheLauncher() {
        // Given a v42 database whose facets hold their own, mixed, or no clock and calendar overrides
        createV42WithClockFacets()

        // When migrating to v43, with the launcher-wide settings read from the DataStore
        val dbV43 = helper.runMigrationsAndValidate(TEST_DB, 43, true, Migrations.migration42To43 { launcherClock })

        // Then an overriding facet's clock has its own values, and one that overrides nothing has the launcher's
        val own = clockOf(dbV43, 1)!!
        assertEquals(ClockTemplateId.LIGHT_STACK, own.templateId)
        assertEquals(false, own.use24HourTime)
        assertEquals(false, own.showWeather)
        assertEquals(false, own.showAlarm)
        assertEquals(ClockCalendarConfig(showIndicator = true, itemsToShow = 4, showAllDay = true, calendarIds = setOf("3", "4")), own.calendar)
        assertEquals(launcherClock, clockOf(dbV43, 2))

        // And a facet overriding only the calendar keeps the launcher's clock with its own calendar, an empty selection staying "no calendars"
        val calendarOnly = clockOf(dbV43, 3)!!
        assertEquals(launcherClock.copy(calendar = ClockCalendarConfig(showIndicator = true, itemsToShow = 1, showAllDay = false, calendarIds = emptySet())), calendarOnly)
    }

    @Test
    fun migration42To43LeavesAClockPageThatAlreadyHasSettingsAlone() {
        // Given a clock page that already holds its own settings
        createV42WithClockFacets()
        val kept = ClockWidgetConfig(templateId = ClockTemplateId.LIGHT_STACK, showBattery = false)
        helper.runMigrationsAndValidate(TEST_DB, 42, true).also {
            it.execSQL("UPDATE clock_stack_items SET nativeWidgetConfig = ? WHERE facetId = 2 AND kind = 'CLOCK'", arrayOf<Any?>(NativeWidgetConfig(clock = kept).encode()))
            it.close()
        }

        // When migrating to v43
        val dbV43 = helper.runMigrationsAndValidate(TEST_DB, 43, true, Migrations.migration42To43 { launcherClock })

        // Then its settings are untouched
        assertEquals(kept, clockOf(dbV43, 2))
    }

    @Test
    fun migration43To44DropsTheFacetClockColumnsAndKeepsEverythingElse() {
        // Given a v42 database, taken through 42 to 43 so each clock page holds its settings
        createV42WithClockFacets()
        helper.runMigrationsAndValidate(TEST_DB, 43, true, Migrations.migration42To43 { launcherClock }).close()

        // When migrating to v44 (Room also validates the result against the exported v44 schema)
        val dbV44 = helper.runMigrationsAndValidate(TEST_DB, 44, true)

        // Then the clock and calendar columns are gone, the rest of the row is intact, and the facet's clock page still has its settings
        val columns = dbV44.query("SELECT * FROM facets LIMIT 1").use { it.columnNames.toSet() }
        assertTrue("overrideClock" !in columns && "clockTemplateId" !in columns && "selectedCalendarIdsCsv" !in columns && "clockWidgetAppWidgetId" !in columns)
        // The scale is gone too: a clock's size is the box on its page
        assertTrue("clockScale" !in columns && "landscapeClockScale" !in columns)
        dbV44.query("SELECT name, clockAlignment, clockPlacementOwn FROM facets WHERE id = 1").use {
            assertTrue(it.moveToFirst())
            assertEquals("Work", it.getString(0))
            assertEquals("RIGHT", it.getString(1))
            assertEquals(1, it.getInt(2))
        }
        assertEquals(setOf("3", "4"), clockOf(dbV44, 1)!!.calendar.calendarIds)
        assertEquals(launcherClock, clockOf(dbV44, 2))
    }

    @Test
    fun migration37To44KeepsAPopulatedDatabaseAndMovesEachClockOntoItsPage() {
        // Given a v37 database holding facets with clock overrides and a hosted widget placement
        helper.createDatabase(TEST_DB, 32).also {
            insertFacetV27(it, id = 1, name = "Work")
            insertFacetV27(it, id = 2, name = "Home")
        }.close()
        helper.runMigrationsAndValidate(
            TEST_DB, 37, true,
            Migrations.MIGRATION_32_33, Migrations.MIGRATION_33_34, Migrations.MIGRATION_34_35, Migrations.MIGRATION_35_36,
            Migrations.MIGRATION_36_37,
        ).also {
            it.execSQL(
                "UPDATE facets SET overrideClock = 1, clockTemplateId = 'LIGHT_STACK', use24HourTime = 0, overrideCalendar = 1, " +
                    "selectedCalendarIdsCsv = '3,4', calendarItemsToShow = 4, clockAlignment = 'RIGHT' WHERE id = 1",
            )
            it.execSQL(
                "INSERT INTO widget_placements (appWidgetId, providerPackageName, providerClassName, row, col, colSpan, rowSpan, profile, userId) " +
                    "VALUES (5, 'com.example.widget', '.WidgetProvider', 1, 2, 2, 2, 'PERSONAL', -1)",
            )
            it.close()
        }

        // When migrating the whole way to v44 (Room validates the result against the exported v44 schema)
        val dbV44 = helper.runMigrationsAndValidate(
            TEST_DB, 44, true,
            Migrations.MIGRATION_37_38, Migrations.MIGRATION_38_39, Migrations.MIGRATION_39_40, Migrations.MIGRATION_40_41,
            Migrations.MIGRATION_41_42, Migrations.migration42To43 { launcherClock },
        )

        // Then the facets and the widget placement survived, and each facet's clock page holds the settings it showed
        assertEquals(2, dbV44.query("SELECT COUNT(*) FROM facets").use { it.moveToFirst(); it.getInt(0) })
        dbV44.query("SELECT appWidgetId, row, col FROM widget_placements").use {
            assertTrue(it.moveToFirst())
            assertEquals(listOf(5, 1, 2), listOf(it.getInt(0), it.getInt(1), it.getInt(2)))
        }
        val own = clockOf(dbV44, 1)!!
        assertEquals(ClockTemplateId.LIGHT_STACK, own.templateId)
        assertEquals(false, own.use24HourTime)
        assertEquals(setOf("3", "4"), own.calendar.calendarIds)
        assertEquals(launcherClock, clockOf(dbV44, 2))
    }

    private val launcherSettings = LauncherSettings(
        dockDisplayMode = DockDisplayMode.TEXT,
        appRowPosition = AppRowPosition.RIGHT,
        appRowPresentation = AppRowPresentation.TEXT_ONLY,
        listContentMode = ListContentMode.RECENTS,
        appsToShowCount = 9,
        appListVerticalAlignment = AppListVerticalAlignment.TOP,
        appListLayout = AppListLayout.TWO_COLUMN,
        appListColumnAlignment = AppListColumnAlignment.MIRRORED,
        appListGridColumns = AppListGridColumns.SIX,
        appListGridDisplayMode = AppListGridDisplayMode.TEXT,
        appListShrinkToFit = AppListShrinkToFit.ON,
        landscape = LandscapeOverrides(appRowPosition = AppRowPosition.CENTER),
    )

    /** A facet row at v44: every inherit sentinel and flag off unless [values] says otherwise. */
    private fun insertFacetV44(db: androidx.sqlite.db.SupportSQLiteDatabase, id: Long, values: Map<String, Any?> = emptyMap()) {
        val row = linkedMapOf<String, Any?>(
            "id" to id, "name" to "Facet $id", "position" to id, "clockPlacementOwn" to 0, "clockAlignment" to "LEFT",
            "overrideApps" to 0, "appRowPosition" to "LAUNCHER_DEFAULT", "appRowPresentation" to "LAUNCHER_DEFAULT",
            "listContentMode" to "FAVORITES", "appsToShowCount" to 6, "appListVerticalAlignment" to "LAUNCHER_DEFAULT",
            "appListLayout" to "LAUNCHER_DEFAULT", "appListColumnAlignment" to "LAUNCHER_DEFAULT",
            "appListGridColumns" to "LAUNCHER_DEFAULT", "appListGridDisplayMode" to "LAUNCHER_DEFAULT",
            "appListShrinkToFit" to "LAUNCHER_DEFAULT", "overridingFavorites" to 0, "overrideDock" to 0,
            "dockDisplayMode" to "LAUNCHER_DEFAULT",
        ).apply { putAll(values) }
        db.execSQL(
            "INSERT INTO facets (${row.keys.joinToString()}) VALUES (${row.keys.joinToString { "?" }})",
            row.values.toTypedArray(),
        )
    }

    private fun insertApp(db: androidx.sqlite.db.SupportSQLiteDatabase, list: String, ownerKey: Long, pkg: String, position: Int) {
        db.execSQL(
            "INSERT INTO app_placements (list, facetId, ownerKey, packageName, activityName, position, profile, userId) VALUES (?, ?, ?, ?, '.Main', ?, 'PERSONAL', 0)",
            arrayOf<Any?>(list, ownerKey.takeIf { it != 0L }, ownerKey, pkg, position),
        )
    }

    private fun packagesOf(db: androidx.sqlite.db.SupportSQLiteDatabase, list: String, ownerKey: Long): List<String> =
        db.query("SELECT packageName FROM app_placements WHERE list = '$list' AND ownerKey = $ownerKey ORDER BY position").use {
            buildList { while (it.moveToNext()) add(it.getString(0)) }
        }

    private fun foldersOf(db: androidx.sqlite.db.SupportSQLiteDatabase, list: String, ownerKey: Long): List<Long> =
        db.query("SELECT folderId FROM folder_placements WHERE list = '$list' AND ownerKey = $ownerKey ORDER BY position").use {
            buildList { while (it.moveToNext()) add(it.getLong(0)) }
        }

    private fun facetString(db: androidx.sqlite.db.SupportSQLiteDatabase, column: String, id: Long): String? =
        db.query("SELECT $column FROM facets WHERE id = $id").use { it.moveToFirst(); it.getString(0) }

    @Test
    fun migration44To45GivesInheritingFacetsTheLauncherDockFavoritesAndLook() {
        // Given a v44 database: a launcher dock and favorites, an inheriting facet with a stale own dock row, and an overriding facet
        val db44 = helper.createDatabase(TEST_DB, 44)
        db44.execSQL("INSERT INTO folders (id, name) VALUES (10, 'Social')")
        insertFacetV44(db44, 1)
        insertFacetV44(
            db44, 2,
            mapOf(
                "overrideDock" to 1, "overridingFavorites" to 1, "overrideApps" to 1, "listContentMode" to "MOST_USED", "appsToShowCount" to 4,
                "dockDisplayMode" to "ICONS", "appRowPosition" to "LEFT", "appRowPresentation" to "ICON_ONLY", "appListVerticalAlignment" to "BOTTOM",
                "appListLayout" to "GRID", "appListColumnAlignment" to "BOTH_LEFT", "appListGridColumns" to "THREE",
                "appListGridDisplayMode" to "ICONS", "appListShrinkToFit" to "OFF",
            ),
        )
        insertFacetV44(db44, 3, mapOf("landscapeAppRowPosition" to "LEFT"))
        insertApp(db44, "DOCK", 0, "com.example.a", 0)
        insertApp(db44, "DOCK", 0, "com.example.b", 1)
        db44.execSQL("INSERT INTO folder_placements (list, facetId, ownerKey, folderId, position) VALUES ('DOCK', NULL, 0, 10, 2)")
        insertApp(db44, "FAVORITES", 0, "com.example.f", 0)
        insertApp(db44, "DOCK", 1, "com.example.stale", 0)
        insertApp(db44, "DOCK", 2, "com.example.own", 0)
        insertApp(db44, "FAVORITES", 2, "com.example.ownfav", 0)
        db44.close()

        // When migrating to v45 with the launcher-wide settings
        val db45 = helper.runMigrationsAndValidate(TEST_DB, 45, true, Migrations.migration44To45 { launcherSettings })

        // Then the inheriting facet owns a copy of the launcher's lists, its stale row gone
        assertEquals(listOf("com.example.a", "com.example.b"), packagesOf(db45, "DOCK", 1))
        assertEquals(listOf(10L), foldersOf(db45, "DOCK", 1))
        assertEquals(listOf("com.example.f"), packagesOf(db45, "FAVORITES", 1))
        // And the launcher's own lists are untouched
        assertEquals(listOf("com.example.a", "com.example.b"), packagesOf(db45, "DOCK", 0))
        // And its content mode, count and every look field now hold the launcher's values
        assertEquals("RECENTS", facetString(db45, "listContentMode", 1))
        assertEquals("9", facetString(db45, "appsToShowCount", 1))
        assertEquals("TEXT", facetString(db45, "dockDisplayMode", 1))
        assertEquals("RIGHT", facetString(db45, "appRowPosition", 1))
        assertEquals("TEXT_ONLY", facetString(db45, "appRowPresentation", 1))
        assertEquals("TOP", facetString(db45, "appListVerticalAlignment", 1))
        assertEquals("TWO_COLUMN", facetString(db45, "appListLayout", 1))
        assertEquals("MIRRORED", facetString(db45, "appListColumnAlignment", 1))
        assertEquals("SIX", facetString(db45, "appListGridColumns", 1))
        assertEquals("TEXT", facetString(db45, "appListGridDisplayMode", 1))
        assertEquals("ON", facetString(db45, "appListShrinkToFit", 1))
        // And a landscape twin follows the launcher's landscape value only where the launcher has one
        assertEquals("CENTER", facetString(db45, "landscapeAppRowPosition", 1))
        assertNull(facetString(db45, "landscapeAppListVerticalAlignment", 1))
    }

    @Test
    fun migration44To45LeavesAnOverridingFacetAndAnExplicitLandscapeValueAlone() {
        // Given an overriding facet, and an inheriting one whose landscape twin is already set
        val db44 = helper.createDatabase(TEST_DB, 44)
        insertFacetV44(
            db44, 2,
            mapOf(
                "overrideDock" to 1, "overridingFavorites" to 1, "overrideApps" to 1, "listContentMode" to "MOST_USED", "appsToShowCount" to 4,
                "dockDisplayMode" to "ICONS", "appRowPosition" to "LEFT", "appRowPresentation" to "ICON_ONLY", "appListVerticalAlignment" to "BOTTOM",
                "appListLayout" to "GRID", "appListColumnAlignment" to "BOTH_LEFT", "appListGridColumns" to "THREE",
                "appListGridDisplayMode" to "ICONS", "appListShrinkToFit" to "OFF",
            ),
        )
        insertFacetV44(db44, 3, mapOf("landscapeAppRowPosition" to "LEFT"))
        insertApp(db44, "DOCK", 0, "com.example.a", 0)
        insertApp(db44, "DOCK", 2, "com.example.own", 0)
        insertApp(db44, "FAVORITES", 2, "com.example.ownfav", 0)
        db44.close()

        // When migrating to v45
        val db45 = helper.runMigrationsAndValidate(TEST_DB, 45, true, Migrations.migration44To45 { launcherSettings })

        // Then the overriding facet keeps its own lists and values
        assertEquals(listOf("com.example.own"), packagesOf(db45, "DOCK", 2))
        assertEquals(listOf("com.example.ownfav"), packagesOf(db45, "FAVORITES", 2))
        assertEquals("MOST_USED", facetString(db45, "listContentMode", 2))
        assertEquals("4", facetString(db45, "appsToShowCount", 2))
        assertEquals("LEFT", facetString(db45, "appRowPosition", 2))
        assertEquals("GRID", facetString(db45, "appListLayout", 2))
        assertNull(facetString(db45, "landscapeAppRowPosition", 2))
        // And an explicit landscape value survives while the portrait value resolves
        assertEquals("LEFT", facetString(db45, "landscapeAppRowPosition", 3))
        assertEquals("RIGHT", facetString(db45, "appRowPosition", 3))
    }

    @Test
    fun migration45To46DropsTheOverrideFlagsAndKeepsTheFacetsOwnValues() {
        // Given a v44 database taken through 44 to 45, whose facet inherited the launcher's dock and look
        val db44 = helper.createDatabase(TEST_DB, 44)
        insertFacetV44(db44, 1)
        insertApp(db44, "DOCK", 0, "com.example.a", 0)
        db44.close()
        helper.runMigrationsAndValidate(TEST_DB, 45, true, Migrations.migration44To45 { launcherSettings }).close()

        // When migrating to v46 (Room also validates the result against the exported v46 schema)
        val db46 = helper.runMigrationsAndValidate(TEST_DB, 46, true)

        // Then the flags are gone, and the facet keeps the values and dock the 44 to 45 step gave it
        val columns = db46.query("SELECT * FROM facets LIMIT 1").use { it.columnNames.toSet() }
        assertTrue("overrideApps" !in columns && "overridingFavorites" !in columns && "overrideDock" !in columns)
        assertEquals("RIGHT", facetString(db46, "appRowPosition", 1))
        assertEquals("TEXT", facetString(db46, "dockDisplayMode", 1))
        assertEquals(listOf("com.example.a"), packagesOf(db46, "DOCK", 1))
    }

    @Test
    fun migration46To47AddsEmptyHomeCellsAndKeepsEveryPlacement() {
        // Given a v46 database with a launcher-wide app placement
        val db46 = helper.createDatabase(TEST_DB, 46)
        insertApp(db46, "FAVORITES", 0, "com.example.a", 0)
        db46.close()

        // When migrating to v47 (Room also validates the result against the exported v47 schema)
        val db47 = helper.runMigrationsAndValidate(TEST_DB, 47, true)

        // Then the placement is kept and its four cell columns are null
        assertEquals(listOf("com.example.a"), packagesOf(db47, "FAVORITES", 0))
        db47.query("SELECT portraitRow, portraitColumn, landscapeRow, landscapeColumn FROM app_placements").use {
            assertTrue(it.moveToFirst())
            for (column in 0..3) assertTrue(it.isNull(column))
        }
        db47.query("SELECT portraitRow, landscapeColumn FROM folder_placements").close()
    }

    @Test
    fun migration47To48DeletesTheLauncherWideListsAndKeepsFacetLists() {
        // Given a v47 database with a launcher-wide dock and favorites, and a facet's own dock
        val db47 = helper.createDatabase(TEST_DB, 47)
        insertApp(db47, "DOCK", 0, "com.example.global_dock", 0)
        insertApp(db47, "FAVORITES", 0, "com.example.global_favorite", 0)
        insertApp(db47, "DOCK", 7, "com.example.own_dock", 0)
        db47.close()

        // When migrating to v48 (Room also validates the result against the exported v48 schema)
        val db48 = helper.runMigrationsAndValidate(TEST_DB, 48, true, Migrations.MIGRATION_47_48)

        // Then the launcher-wide rows are gone and the facet's own row is kept
        assertEquals(emptyList<String>(), packagesOf(db48, "DOCK", 0))
        assertEquals(emptyList<String>(), packagesOf(db48, "FAVORITES", 0))
        assertEquals(listOf("com.example.own_dock"), packagesOf(db48, "DOCK", 7))
    }

    @Test
    fun migration48To49GivesEveryFacetTheLauncherWideLandscapeChoice() {
        // Given a v48 database with two facets, and a launcher whose landscape switch was off
        val db48 = helper.createDatabase(TEST_DB, 48)
        listOf(1L, 2L).forEach { id ->
            db48.execSQL(
                "INSERT INTO facets (id, name, position, clockPlacementOwn, clockAlignment, appRowPosition, appRowPresentation, listContentMode, " +
                    "appsToShowCount, appListVerticalAlignment, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode, " +
                    "appListShrinkToFit, dockDisplayMode) VALUES ($id, 'Facet $id', $id, 0, 'LEFT', 'LEFT', 'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', " +
                    "'SINGLE_COLUMN', 'BOTH_LEFT', 'FOUR', 'ICONS', 'OFF', 'ICONS')",
            )
        }
        db48.close()

        // When migrating to v49 (Room also validates the result against the exported v49 schema)
        val db49 = helper.runMigrationsAndValidate(TEST_DB, 49, true, Migrations.migration48To49 { false })

        // Then every facet holds the launcher's value, so nothing changes on screen
        db49.query("SELECT allowLandscape FROM facets ORDER BY id").use {
            assertEquals(listOf(0, 0), generateSequence { if (it.moveToNext()) it.getInt(0) else null }.toList())
        }
    }

    @Test
    fun migration49To50AddsGlassStylesThatStartOff() {
        // Given a v49 database with a facet
        val db49 = helper.createDatabase(TEST_DB, 49)
        db49.execSQL(
            "INSERT INTO facets (id, name, position, clockPlacementOwn, clockAlignment, appRowPosition, appRowPresentation, listContentMode, " +
                "appsToShowCount, appListVerticalAlignment, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode, " +
                "appListShrinkToFit, dockDisplayMode, allowLandscape) VALUES (1, 'Facet', 1, 0, 'LEFT', 'LEFT', 'ICON_AND_TEXT', 'FAVORITES', 6, " +
                "'BOTTOM', 'SINGLE_COLUMN', 'BOTH_LEFT', 'FOUR', 'ICONS', 'OFF', 'ICONS', 1)",
        )
        db49.close()

        // When migrating to v50 (Room also validates the result against the exported v50 schema)
        val db50 = helper.runMigrationsAndValidate(TEST_DB, 50, true, Migrations.MIGRATION_49_50)

        // Then the facet's dock and apps list have no glass
        db50.query("SELECT dockGlass, appsListGlass FROM facets").use {
            it.moveToFirst()
            assertEquals("OFF", it.getString(0))
            assertEquals("OFF", it.getString(1))
        }
    }

    @Test
    fun migration50To51AddsEmptyLaunchHistoryAndKeepsFacets() {
        // Given a v50 database with a facet
        val db50 = helper.createDatabase(TEST_DB, 50)
        db50.execSQL(
            "INSERT INTO facets (id, name, position, clockPlacementOwn, clockAlignment, appRowPosition, appRowPresentation, listContentMode, " +
                "appsToShowCount, appListVerticalAlignment, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode, " +
                "appListShrinkToFit, dockDisplayMode, dockGlass, appsListGlass, allowLandscape) VALUES (1, 'Facet', 1, 0, 'LEFT', 'LEFT', " +
                "'ICON_AND_TEXT', 'RECENTS', 6, 'BOTTOM', 'SINGLE_COLUMN', 'BOTH_LEFT', 'FOUR', 'ICONS', 'OFF', 'ICONS', 'OFF', 'OFF', 0)",
        )
        db50.close()

        // When migrating to v51 (Room also validates the result against the exported v51 schema)
        val db51 = helper.runMigrationsAndValidate(TEST_DB, 51, true)

        // Then the facet is kept and the three launch history tables start empty
        db51.query("SELECT listContentMode FROM facets WHERE id = 1").use {
            assertTrue(it.moveToFirst())
            assertEquals("RECENTS", it.getString(0))
        }
        for (table in listOf("app_launches", "app_launch_days", "search_picks")) {
            db51.query("SELECT COUNT(*) FROM $table").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }

    @Test
    fun migration52To53GivesEveryFacetItsOwnUuid() {
        // Given a v52 database with two facets and a rule on one of them
        val db52 = helper.createDatabase(TEST_DB, 52)
        for (id in 1..2) {
            db52.execSQL(
                "INSERT INTO facets (id, name, position, clockPlacementOwn, clockAlignment, appRowPosition, appRowPresentation, listContentMode, " +
                    "appsToShowCount, appListVerticalAlignment, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode, " +
                    "appListShrinkToFit, dockDisplayMode, dockGlass, appsListGlass, allowLandscape) VALUES ($id, 'Facet $id', $id, 0, 'LEFT', 'LEFT', " +
                    "'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', 'SINGLE_COLUMN', 'BOTH_LEFT', 'FOUR', 'ICONS', 'OFF', 'ICONS', 'OFF', 'OFF', 1)",
            )
        }
        db52.execSQL("INSERT INTO automation_rules (id, position, enabled, targetFacetId, endBehavior, triggerType, negated, scheduleDays, scheduleStartMinute, scheduleEndMinute) VALUES (1, 0, 1, 2, 'STAY', 'HEADPHONES', 0, 0, 0, 0)")
        db52.close()

        // When migrating to v53 (Room also validates the result against the exported v53 schema, unique index included)
        val db53 = helper.runMigrationsAndValidate(TEST_DB, 53, true, Migrations.MIGRATION_52_53)

        // Then each facet has a UUID of its own, and the rule is untouched
        val uuids = db53.query("SELECT uuid FROM facets ORDER BY id").use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        assertEquals(2, uuids.size)
        assertEquals(2, uuids.toSet().size)
        uuids.forEach { java.util.UUID.fromString(it) }
        db53.query("SELECT targetFacetId FROM automation_rules").use {
            it.moveToFirst()
            assertEquals(2L, it.getLong(0))
        }
    }

    @Test
    fun migration53To54AddsLocationColumnsAndKeepsExistingRules() {
        // Given a v53 database with a facet and a headphones rule
        val db53 = helper.createDatabase(TEST_DB, 53)
        db53.execSQL(
            "INSERT INTO facets (id, name, position, clockPlacementOwn, clockAlignment, appRowPosition, appRowPresentation, listContentMode, " +
                "appsToShowCount, appListVerticalAlignment, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode, " +
                "appListShrinkToFit, dockDisplayMode, dockGlass, appsListGlass, allowLandscape, uuid) VALUES (2, 'Work', 1, 0, 'LEFT', 'LEFT', " +
                "'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', 'SINGLE_COLUMN', 'BOTH_LEFT', 'FOUR', 'ICONS', 'OFF', 'ICONS', 'OFF', 'OFF', 1, 'work-uuid')",
        )
        db53.execSQL("INSERT INTO automation_rules (id, position, enabled, targetFacetId, endBehavior, triggerType, negated, scheduleDays, scheduleStartMinute, scheduleEndMinute) VALUES (1, 0, 1, 2, 'STAY', 'HEADPHONES', 0, 0, 0, 0)")
        db53.close()

        // When migrating to v54 (Room validates the result against the exported v54 schema)
        val db54 = helper.runMigrationsAndValidate(TEST_DB, 54, true)

        // Then the rule is kept with empty location columns, and a location rule can be written
        db54.query("SELECT triggerType, locationName, locationRadiusM FROM automation_rules WHERE id = 1").use {
            assertTrue(it.moveToFirst())
            assertEquals("HEADPHONES", it.getString(0))
            assertTrue(it.isNull(1))
            assertTrue(it.isNull(2))
        }
        db54.execSQL("UPDATE automation_rules SET triggerType = 'LOCATION', locationName = 'Gym', locationLatitude = 59.9, locationLongitude = 10.7, locationRadiusM = 500 WHERE id = 1")
        db54.query("SELECT locationName, locationRadiusM FROM automation_rules WHERE id = 1").use {
            assertTrue(it.moveToFirst())
            assertEquals("Gym", it.getString(0))
            assertEquals(500, it.getInt(1))
        }
    }

    @Test
    fun migration51To52AddsEmptyIconOverridesAndKeepsLaunchHistory() {
        // Given a v51 database with a recorded launch
        val db51 = helper.createDatabase(TEST_DB, 51)
        db51.execSQL("INSERT INTO app_launches (packageName, activityName, userId, lastLaunchedAt) VALUES ('com.example', 'com.example.Main', 0, 42)")
        db51.close()

        // When migrating to v52 (Room also validates the result against the exported v52 schema)
        val db52 = helper.runMigrationsAndValidate(TEST_DB, 52, true)

        // Then the launch is kept, icon_overrides starts empty and takes a row
        db52.query("SELECT lastLaunchedAt FROM app_launches WHERE packageName = 'com.example'").use {
            assertTrue(it.moveToFirst())
            assertEquals(42L, it.getLong(0))
        }
        db52.query("SELECT COUNT(*) FROM icon_overrides").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        db52.execSQL(
            "INSERT INTO icon_overrides (packageName, activityName, userId, profile, source, packPackage, drawableName, calendarPrefix, " +
                "snapshotFile, updatedAt) VALUES ('com.example', 'com.example.Main', 0, 'PERSONAL', 'PACK', 'com.pack', 'example', NULL, 'a.png', 1)",
        )
        db52.query("SELECT drawableName FROM icon_overrides").use {
            assertTrue(it.moveToFirst())
            assertEquals("example", it.getString(0))
        }
    }

    @Test
    fun migration44To45HandlesAnEmptyLauncherDock() {
        // Given an inheriting facet with a stale own dock row and no launcher dock
        val db44 = helper.createDatabase(TEST_DB, 44)
        insertFacetV44(db44, 1)
        insertApp(db44, "DOCK", 1, "com.example.stale", 0)
        db44.close()

        // When migrating to v45
        val db45 = helper.runMigrationsAndValidate(TEST_DB, 45, true, Migrations.migration44To45 { launcherSettings })

        // Then the facet's dock is empty, as the launcher's is
        assertEquals(emptyList<String>(), packagesOf(db45, "DOCK", 1))
    }

    /** A v27 facet row — the v25 shape plus the two calendar-display columns, which a freshly created database has no defaults for. */
    private fun insertFacetV27(db: androidx.sqlite.db.SupportSQLiteDatabase, id: Long, name: String) {
        insertFacetV25Columns(db, id, name, extraColumns = ", showCalendarIndicator, calendarItemsToShow", extraValues = ", 1, 3")
    }

    private fun insertFacetV25(db: androidx.sqlite.db.SupportSQLiteDatabase, id: Long, name: String) {
        insertFacetV25Columns(db, id, name, extraColumns = "", extraValues = "")
    }

    private fun insertFacetV25Columns(db: androidx.sqlite.db.SupportSQLiteDatabase, id: Long, name: String, extraColumns: String, extraValues: String) {
        db.execSQL(
            "INSERT INTO facets (id, name, position, overrideClock, clockTemplateId, clockFontOption, clockColorOption, " +
                "clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle, clockAlignment, clockZoneHeightDp, " +
                "clockScale, clockWidgetAppWidgetId, clockWidgetWidthDp, clockWidgetHeightDp, overrideApps, appRowPosition, " +
                "appRowPresentation, listContentMode, appsToShowCount, appListVerticalAlignment, overridingFavorites, " +
                "overrideDock, dockDisplayMode, overrideCalendar, showAllDayEvents, selectedCalendarIdsCsv, appListLayout, " +
                "appListColumnAlignment, appListGridColumns, appListGridDisplayMode$extraColumns) VALUES " +
                "($id, '$name', $id, 0, 'LIGHT_STACK', 'SYSTEM', 'THEME', 'ACCENT_PRIMARY', 0, 0, 'FULL', 'LEFT', NULL, " +
                "0.8, NULL, NULL, NULL, 0, 'LAUNCHER_DEFAULT', 'LAUNCHER_DEFAULT', 'FAVORITES', 6, 'LAUNCHER_DEFAULT', 0, 0, " +
                "'LAUNCHER_DEFAULT', 0, 1, NULL, 'LAUNCHER_DEFAULT', 'LAUNCHER_DEFAULT', 'LAUNCHER_DEFAULT', 'LAUNCHER_DEFAULT'$extraValues)",
        )
    }

    private companion object {
        const val TEST_DB = "facet-migration-test.db"
        val OLD_PLACEMENT_TABLES = setOf(
            "dock_apps", "facet_dock_apps", "favorite_apps", "default_favorite_apps",
            "dock_folder_placements", "facet_dock_folder_placements", "favorite_folder_placements", "default_favorite_folder_placements",
        )
    }

    @Test
    fun migration56To57RewritesInvertedTextAndFillInStoredWidgetConfigurations() {
        // Given a v56 database with an inverted clock and an inverted widget fill
        val db56 = helper.createDatabase(TEST_DB, 56)
        db56.execSQL(
            "INSERT INTO facets (id, name, position, clockPlacementOwn, clockAlignment, appRowPosition, appRowPresentation, listContentMode, " +
                "appsToShowCount, appListVerticalAlignment, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode, " +
                "appListShrinkToFit, dockDisplayMode, dockGlass, appsListGlass, allowLandscape, uuid, showWidgetStack, showAppList, showDock) " +
                "VALUES (1, 'Work', 0, 0, 'LEFT', 'LEFT', 'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', 'SINGLE_COLUMN', 'BOTH_LEFT', 'FOUR', " +
                "'ICONS', 'OFF', 'ICONS', 'OFF', 'OFF', 1, 'work-uuid', 1, 1, 1)",
        )
        db56.execSQL(
            "INSERT INTO clock_stack_items (id, facetId, position, kind, nativeWidgetConfig) VALUES " +
                "(1, 1, 0, 'CLOCK', '{\"clock\":{\"color\":\"THEME_INVERTED\",\"accentColor\":\"ACCENT_PRIMARY\"}}')",
        )
        db56.execSQL(
            "INSERT INTO widget_placements (appWidgetId, providerPackageName, providerClassName, row, col, colSpan, rowSpan, profile, userId, " +
                "nativeWidgetConfig) VALUES (-1, '', '', 0, 0, 2, 2, 'PERSONAL', 0, '{\"glass\":\"THEME_INVERTED\"}')",
        )
        db56.close()

        // When migrating to v57 with the launcher in dark theme
        val db57 = helper.runMigrationsAndValidate(TEST_DB, 57, true, Migrations.migration56To57 { true })

        // Then the clock's text is fixed dark, the fill fixed light, and nothing else changed
        fun stored(sql: String) = db57.query(sql).use {
            assertTrue(it.moveToFirst())
            it.getString(0)
        }
        assertEquals("{\"clock\":{\"color\":\"DARK\",\"accentColor\":\"ACCENT_PRIMARY\"}}", stored("SELECT nativeWidgetConfig FROM clock_stack_items"))
        assertEquals("{\"glass\":\"SOLID_LIGHT\"}", stored("SELECT nativeWidgetConfig FROM widget_placements"))
    }

    @Test
    fun migration54To55ShowsEveryPartOfAnExistingFacet() {
        // Given a v54 database with a facet
        val db54 = helper.createDatabase(TEST_DB, 54)
        db54.execSQL(
            "INSERT INTO facets (id, name, position, clockPlacementOwn, clockAlignment, appRowPosition, appRowPresentation, listContentMode, " +
                "appsToShowCount, appListVerticalAlignment, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode, " +
                "appListShrinkToFit, dockDisplayMode, dockGlass, appsListGlass, allowLandscape, uuid) VALUES (2, 'Work', 1, 0, 'LEFT', 'LEFT', " +
                "'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', 'SINGLE_COLUMN', 'BOTH_LEFT', 'FOUR', 'ICONS', 'OFF', 'ICONS', 'OFF', 'OFF', 1, 'work-uuid')",
        )
        db54.close()

        // When migrating to v55 (Room validates the result against the exported v55 schema)
        val db55 = helper.runMigrationsAndValidate(TEST_DB, 55, true)

        // Then the facet shows its widget stack, apps list and dock
        db55.query("SELECT showWidgetStack, showAppList, showDock FROM facets WHERE id = 2").use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
            assertEquals(1, it.getInt(1))
            assertEquals(1, it.getInt(2))
        }
    }

    @Test
    fun migration55To56LeavesAnExistingFacetFollowingTheLaunchersNotificationSettings() {
        // Given a v55 database with a facet
        val db55 = helper.createDatabase(TEST_DB, 55)
        db55.execSQL(
            "INSERT INTO facets (id, name, position, clockPlacementOwn, clockAlignment, appRowPosition, appRowPresentation, listContentMode, " +
                "appsToShowCount, appListVerticalAlignment, appListLayout, appListColumnAlignment, appListGridColumns, appListGridDisplayMode, " +
                "appListShrinkToFit, dockDisplayMode, dockGlass, appsListGlass, allowLandscape, uuid) VALUES (2, 'Work', 1, 0, 'LEFT', 'LEFT', " +
                "'ICON_AND_TEXT', 'FAVORITES', 6, 'BOTTOM', 'SINGLE_COLUMN', 'BOTH_LEFT', 'FOUR', 'ICONS', 'OFF', 'ICONS', 'OFF', 'OFF', 1, 'work-uuid')",
        )
        db55.close()

        // When migrating to v56 (Room validates the result against the exported v56 schema)
        val db56 = helper.runMigrationsAndValidate(TEST_DB, 56, true)

        // Then the facet has none of its own
        db56.query(
            "SELECT notificationBadgesEnabled, notificationBadgeStyle, showNotificationsInAppMenu, showMediaPlayer, " +
                "showMediaSkipButtons, mediaPlayerGlass FROM facets WHERE id = 2",
        ).use {
            assertTrue(it.moveToFirst())
            assertTrue((0 until 6).all { column -> it.isNull(column) })
        }
    }

    @Test
    fun migration57To58StartsEveryFacetWithNothingHidden() {
        // Given a v57 database
        helper.createDatabase(TEST_DB, 57).close()

        // When migrating to v58 (Room validates the result against the exported v58 schema)
        val db58 = helper.runMigrationsAndValidate(TEST_DB, 58, true)

        // Then the new table is there and empty
        db58.query("SELECT COUNT(*) FROM hidden_apps").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migration58To59AddsEmptyDrawerGroupTables() {
        // Given a v58 database
        helper.createDatabase(TEST_DB, 58).close()

        // When migrating to v59 (Room validates the result against the exported v59 schema)
        val db59 = helper.runMigrationsAndValidate(TEST_DB, 59, true)

        // Then the three group tables are there and empty (the starter groups are made at first launch)
        listOf("drawer_groups", "group_categories", "app_group_assignments").forEach { table ->
            db59.query("SELECT COUNT(*) FROM $table").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }
}
