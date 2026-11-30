package com.facetlauncher.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.facetlauncher.app.data.model.ClockWidgetConfig
import com.facetlauncher.app.data.model.LauncherSettings
import com.facetlauncher.app.data.model.invertedWidgetConfigReplacements
import com.facetlauncher.app.data.model.newFacetUuid
import com.facetlauncher.app.data.model.upgradeLegacyNativeWidgetConfig

/**
 * Every real Room [Migration] this app ships, wired into [FacetDatabase]'s builder via
 * [DatabaseModule][com.facetlauncher.app.data.di.DatabaseModule].
 *
 * Any change to `version` in [FacetDatabase] MUST come with a matching entry here, or Room throws
 * `IllegalStateException` on every affected device the moment it tries to open the database (by
 * design — see [DatabaseModule][com.facetlauncher.app.data.di.DatabaseModule]'s own doc comment
 * for why that's preferable to a silent destructive fallback). To add one:
 *
 * 1. Bump `version` in `FacetDatabase.kt` and make the schema change (new entity, new/changed
 *    column, etc). Building the project re-exports `app/schemas/.../<newVersion>.json`.
 * 2. Add `MIGRATION_<old>_<new> = object : Migration(<old>, <new>) { override fun migrate(db:
 *    SupportSQLiteDatabase) { db.execSQL(...) } }` below, and add it to [ALL].
 * 3. Add a test to `FacetDatabaseMigrationTest` that builds the pre-migration schema via
 *    `MigrationTestHelper.createDatabase(name, <old>)`, inserts a representative row with real
 *    SQL, runs the migration, and asserts the row/column survived — mirroring Room's own official
 *    migration-testing guide. A migration that only compiles but was never run against real data is
 *    not verified.
 */
object Migrations {
    /**
     * Adds `profiles.selectedCalendarIdsCsv` (nullable `TEXT`, no default needed since `NULL`
     * is itself a valid, meaningful value — "every calendar selected" — not a placeholder to
     * paper over). Every other v10->v11 schema change (calendarFontOption/calendarColorOption
     * moving from being gated by `overrideCalendar` to `overrideClock`) is an application-logic
     * change only — those columns already existed and aren't touched here.
     */
    val MIGRATION_10_11: Migration = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles ADD COLUMN selectedCalendarIdsCsv TEXT")
        }
    }

    /**
     * Adds `profiles.calendarFontWeight` — part of the same Clock+Calendar design bundle as the
     * existing `calendarFontOption`/`calendarColorOption` columns, so it needs the same `NOT NULL
     * DEFAULT` treatment those got when they were first added: a real enum with a meaningful
     * default (`REGULAR`), not a placeholder `NULL`.
     */
    val MIGRATION_11_12: Migration = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles ADD COLUMN calendarFontWeight TEXT NOT NULL DEFAULT 'REGULAR'")
        }
    }

    /**
     * Adds `profiles.appListVerticalAlignment` — part of the same "Apps section" bundle as the
     * existing `appRowPosition`/`appRowPresentation`/`listContentMode` columns (all gated by
     * `overrideApps`), so it gets the same `NOT NULL DEFAULT` treatment: a real enum with a
     * meaningful default (`BOTTOM`, today's unchanged behavior), not a placeholder `NULL`.
     */
    val MIGRATION_12_13: Migration = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles ADD COLUMN appListVerticalAlignment TEXT NOT NULL DEFAULT 'BOTTOM'")
        }
    }

    /**
     * Adds `profiles.clockAlignment`/`calendarAlignment`/`clockZoneHeightDp` — the clock widget's
     * position settings move into the same Clock+Calendar design bundle (gated by `overrideClock`)
     * as `clockTemplateId`/etc, so a profile can now override its own alignment/zone-height
     * independent of the global default. The two alignment enums get the same `NOT NULL DEFAULT
     * 'LEFT'` treatment as every other enum column in this bundle; `clockZoneHeightDp` stays
     * nullable with no default, same reasoning as `selectedCalendarIdsCsv` in MIGRATION_10_11 —
     * `NULL` here is itself meaningful ("never dragged, use the block's natural default position"),
     * not a placeholder.
     */
    val MIGRATION_13_14: Migration = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles ADD COLUMN clockAlignment TEXT NOT NULL DEFAULT 'LEFT'")
            db.execSQL("ALTER TABLE profiles ADD COLUMN calendarAlignment TEXT NOT NULL DEFAULT 'LEFT'")
            db.execSQL("ALTER TABLE profiles ADD COLUMN clockZoneHeightDp REAL")
        }
    }

    /**
     * Adds the current Clock+Calendar design columns to `profiles` (all gated by `overrideClock`):
     * `clockAccentColorOption`/`clockDateStyle` (same `NOT NULL DEFAULT` treatment as every other
     * enum column in that bundle) and `clockScale` (uniform Home-clock scaling). One migration —
     * nothing shipped between v14 and v15.
     */
    val MIGRATION_14_15: Migration = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles ADD COLUMN clockAccentColorOption TEXT NOT NULL DEFAULT 'ACCENT_PRIMARY'")
            db.execSQL("ALTER TABLE profiles ADD COLUMN clockDateStyle TEXT NOT NULL DEFAULT 'FULL'")
            db.execSQL("ALTER TABLE profiles ADD COLUMN clockScale REAL NOT NULL DEFAULT 0.8")
        }
    }

    /**
     * Per-profile dock overrides. Adds `profiles.overrideDock` (the single flag gating the whole
     * Dock section, same `NOT NULL DEFAULT 0` treatment as `overrideApps`/`overrideClock`) and
     * `profiles.dockDisplayMode` (this profile's own Icons/Text style, `NOT NULL DEFAULT 'ICONS'`
     * — today's unchanged look — same treatment as every other enum column in the profile bundles),
     * plus the new `profile_dock_apps` table: the per-profile counterpart to the existing global
     * `dock_apps`, structurally identical to `favorite_apps` (profileId FK, cascade delete, unique
     * (profileId, packageName, activityName) index).
     */
    val MIGRATION_15_16: Migration = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles ADD COLUMN overrideDock INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE profiles ADD COLUMN dockDisplayMode TEXT NOT NULL DEFAULT 'ICONS'")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `profile_dock_apps` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`profileId` INTEGER NOT NULL, " +
                    "`packageName` TEXT NOT NULL, " +
                    "`activityName` TEXT NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_profile_dock_apps_profileId_packageName_activityName` " +
                    "ON `profile_dock_apps` (`profileId`, `packageName`, `activityName`)",
            )
        }
    }

    /**
     * The Profile -> Facet rename: `profiles` -> `facets`, `profile_dock_apps` -> `facet_dock_apps`,
     * and the `profileId` FK column -> `facetId` on `facet_dock_apps`/`favorite_apps` (`dock_apps`
     * has no such column — it's the launcher-wide default dock, not per-facet).
     *
     * `profiles` itself has no FK of its own, so a plain `RENAME TABLE` is enough for it. But
     * `facet_dock_apps`/`favorite_apps` each embed their parent table's name inside their own
     * FOREIGN KEY clause, and on this device's SQLite build that embedded reference does NOT get
     * rewritten by `RENAME TABLE`/`RENAME COLUMN` the way SQLite's docs describe — confirmed by two
     * separate instrumented `FacetDatabaseMigrationTest` runs on a real emulator, each catching
     * Room's schema validator still seeing `referenceTable = 'profiles'` on whichever of the two
     * tables happened to be checked first (the JVM/Robolectric unit-test run of the same migration
     * didn't surface this at all — different SQLite build, different behavior). So both are
     * recreated outright (create-copy-drop-rename) rather than renamed/altered in place, and their
     * unique indices recreated fresh under the name Room's convention expects (SQLite has no
     * `ALTER INDEX RENAME`, and recreating the table drops them anyway).
     */
    val MIGRATION_16_17: Migration = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles RENAME TO facets")

            db.execSQL(
                "CREATE TABLE facet_dock_apps_new (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`facetId` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `activityName` TEXT NOT NULL, " +
                    "`position` INTEGER NOT NULL, FOREIGN KEY(`facetId`) REFERENCES `facets`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "INSERT INTO facet_dock_apps_new (id, facetId, packageName, activityName, position) " +
                    "SELECT id, profileId, packageName, activityName, position FROM profile_dock_apps",
            )
            db.execSQL("DROP TABLE profile_dock_apps")
            db.execSQL("ALTER TABLE facet_dock_apps_new RENAME TO facet_dock_apps")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_facet_dock_apps_facetId_packageName_activityName " +
                    "ON facet_dock_apps (facetId, packageName, activityName)",
            )

            db.execSQL(
                "CREATE TABLE favorite_apps_new (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`facetId` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `activityName` TEXT NOT NULL, " +
                    "`position` INTEGER NOT NULL, FOREIGN KEY(`facetId`) REFERENCES `facets`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "INSERT INTO favorite_apps_new (id, facetId, packageName, activityName, position) " +
                    "SELECT id, profileId, packageName, activityName, position FROM favorite_apps",
            )
            db.execSQL("DROP TABLE favorite_apps")
            db.execSQL("ALTER TABLE favorite_apps_new RENAME TO favorite_apps")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_favorite_apps_facetId_packageName_activityName " +
                    "ON favorite_apps (facetId, packageName, activityName)",
            )
        }
    }

    /**
     * Folders (F-Folders): a folder is a first-class, independent, global entity (`folders` +
     * its membership `folder_apps`) with no position of its own — it can be placed into any of
     * the four existing Dock/Favorites slot lists via four purely-additive placement tables,
     * each just a (folder, position) pointer merged in Kotlin against its own list's app rows.
     * A 0-app folder is valid and persists — nothing here auto-deletes on empty membership.
     */
    val MIGRATION_17_18: Migration = object : Migration(17, 18) {
        // A flat run of CREATE statements; splitting it would only scatter one schema step.
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `folders` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `folder_apps` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`folderId` INTEGER NOT NULL, " +
                    "`packageName` TEXT NOT NULL, " +
                    "`activityName` TEXT NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_folder_apps_folderId_packageName_activityName` " +
                    "ON `folder_apps` (`folderId`, `packageName`, `activityName`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `dock_folder_placements` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`folderId` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_dock_folder_placements_folderId` " +
                    "ON `dock_folder_placements` (`folderId`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `default_favorite_folder_placements` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`folderId` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_default_favorite_folder_placements_folderId` " +
                    "ON `default_favorite_folder_placements` (`folderId`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `facet_dock_folder_placements` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`facetId` INTEGER NOT NULL, " +
                    "`folderId` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`facetId`) REFERENCES `facets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_facet_dock_folder_placements_facetId_folderId` " +
                    "ON `facet_dock_folder_placements` (`facetId`, `folderId`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `favorite_folder_placements` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`facetId` INTEGER NOT NULL, " +
                    "`folderId` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`facetId`) REFERENCES `facets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_favorite_folder_placements_facetId_folderId` " +
                    "ON `favorite_folder_placements` (`facetId`, `folderId`)",
            )
        }
    }

    /**
     * Android Work Profile support: every place an app is identified by (packageName,
     * activityName) also needs to know *which* Android user it came from, or a personal and a
     * Work Profile copy of the same app (identical package + activity, different user) collide as
     * the same row. Adds a `profile` column (`'PERSONAL'`/`'WORK'`, `NOT NULL DEFAULT 'PERSONAL'`
     * — every existing row predates Work Profile support, so it's unambiguously personal) to every
     * table keyed that way, and widens their unique indices to include it. `widget_placements` is
     * keyed on the real system `appWidgetId` instead, so it only needs the plain column, no index
     * change.
     */
    val MIGRATION_18_19: Migration = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE favorite_apps ADD COLUMN profile TEXT NOT NULL DEFAULT 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_favorite_apps_facetId_packageName_activityName")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_favorite_apps_facetId_packageName_activityName_profile " +
                    "ON favorite_apps (facetId, packageName, activityName, profile)",
            )

            db.execSQL("ALTER TABLE facet_dock_apps ADD COLUMN profile TEXT NOT NULL DEFAULT 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_facet_dock_apps_facetId_packageName_activityName")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_facet_dock_apps_facetId_packageName_activityName_profile " +
                    "ON facet_dock_apps (facetId, packageName, activityName, profile)",
            )

            db.execSQL("ALTER TABLE dock_apps ADD COLUMN profile TEXT NOT NULL DEFAULT 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_dock_apps_packageName_activityName")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_dock_apps_packageName_activityName_profile " +
                    "ON dock_apps (packageName, activityName, profile)",
            )

            db.execSQL("ALTER TABLE default_favorite_apps ADD COLUMN profile TEXT NOT NULL DEFAULT 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_default_favorite_apps_packageName_activityName")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_default_favorite_apps_packageName_activityName_profile " +
                    "ON default_favorite_apps (packageName, activityName, profile)",
            )

            db.execSQL("ALTER TABLE folder_apps ADD COLUMN profile TEXT NOT NULL DEFAULT 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_folder_apps_folderId_packageName_activityName")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_folder_apps_folderId_packageName_activityName_profile " +
                    "ON folder_apps (folderId, packageName, activityName, profile)",
            )

            db.execSQL("ALTER TABLE widget_placements ADD COLUMN profile TEXT NOT NULL DEFAULT 'PERSONAL'")
        }
    }

    /**
     * `profile` (PERSONAL/WORK/PRIVATE/OTHER) turned out to not be a safe identity key on its
     * own: two distinct real Android user profiles can land on the same `profile` value (e.g. a
     * genuine Work Profile and an OEM clone/dual-app profile both classify as WORK below API 35,
     * where `LauncherApps.getLauncherUserInfo` doesn't exist to tell them apart) — so favoriting
     * one could silently collide with the other in these unique indices, and launch routing could
     * resolve to the wrong one. Adds `userId` (the real `UserHandle.hashCode()` — AOSP's own
     * implementation returns its internal per-user int id verbatim, and this is the standard
     * workaround third-party launchers use since `UserHandle.getIdentifier()` itself is hidden
     * API, not part of the public SDK) as the actual identity key, moving the unique indices from
     * `(..., profile)` to `(..., userId)`; `profile` stays as a plain column for display/backup.
     * The calling (primary) process's own `UserHandle` hashes to `0` (`UserHandle.USER_SYSTEM`)
     * — this launcher never runs inside a Work Profile/clone profile itself — so every existing
     * `'PERSONAL'` row can be backfilled deterministically here.
     * Non-PERSONAL rows are left at the `-1` sentinel: their real historical `UserHandle` was
     * never stored pre-v20, so pure SQL can't recover it — see `RepairOrphanedProfileRowsUseCase`
     * for the one-time startup backfill against whichever live handle currently matches.
     */
    val MIGRATION_19_20: Migration = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE favorite_apps ADD COLUMN userId INTEGER NOT NULL DEFAULT -1")
            db.execSQL("UPDATE favorite_apps SET userId = 0 WHERE profile = 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_favorite_apps_facetId_packageName_activityName_profile")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_favorite_apps_facetId_packageName_activityName_userId " +
                    "ON favorite_apps (facetId, packageName, activityName, userId)",
            )

            db.execSQL("ALTER TABLE facet_dock_apps ADD COLUMN userId INTEGER NOT NULL DEFAULT -1")
            db.execSQL("UPDATE facet_dock_apps SET userId = 0 WHERE profile = 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_facet_dock_apps_facetId_packageName_activityName_profile")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_facet_dock_apps_facetId_packageName_activityName_userId " +
                    "ON facet_dock_apps (facetId, packageName, activityName, userId)",
            )

            db.execSQL("ALTER TABLE dock_apps ADD COLUMN userId INTEGER NOT NULL DEFAULT -1")
            db.execSQL("UPDATE dock_apps SET userId = 0 WHERE profile = 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_dock_apps_packageName_activityName_profile")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_dock_apps_packageName_activityName_userId " +
                    "ON dock_apps (packageName, activityName, userId)",
            )

            db.execSQL("ALTER TABLE default_favorite_apps ADD COLUMN userId INTEGER NOT NULL DEFAULT -1")
            db.execSQL("UPDATE default_favorite_apps SET userId = 0 WHERE profile = 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_default_favorite_apps_packageName_activityName_profile")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_default_favorite_apps_packageName_activityName_userId " +
                    "ON default_favorite_apps (packageName, activityName, userId)",
            )

            db.execSQL("ALTER TABLE folder_apps ADD COLUMN userId INTEGER NOT NULL DEFAULT -1")
            db.execSQL("UPDATE folder_apps SET userId = 0 WHERE profile = 'PERSONAL'")
            db.execSQL("DROP INDEX IF EXISTS index_folder_apps_folderId_packageName_activityName_profile")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_folder_apps_folderId_packageName_activityName_userId " +
                    "ON folder_apps (folderId, packageName, activityName, userId)",
            )

            db.execSQL("ALTER TABLE widget_placements ADD COLUMN userId INTEGER NOT NULL DEFAULT -1")
            db.execSQL("UPDATE widget_placements SET userId = 0 WHERE profile = 'PERSONAL'")
        }
    }

    /** Adds `facets.clockWidgetAppWidgetId` (nullable `INTEGER`) — PRD F15, see [FacetEntity.clockWidgetAppWidgetId]'s own doc. `NULL` is itself the meaningful default ("this facet uses its native clock"), not a placeholder. */
    val MIGRATION_20_21: Migration = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN clockWidgetAppWidgetId INTEGER DEFAULT NULL")
        }
    }

    /** Adds `facets.clockWidgetWidthDp`/`clockWidgetHeightDp` (nullable `INTEGER`) — PRD F15's interactive resize, see [FacetEntity.clockWidgetWidthDp]'s own doc. `NULL` means "not yet resized — use the provider's own declared minimum", not a placeholder. */
    val MIGRATION_21_22: Migration = object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN clockWidgetWidthDp INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE facets ADD COLUMN clockWidgetHeightDp INTEGER DEFAULT NULL")
        }
    }

    /**
     * Removes `facets.calendarFontOption`/`calendarColorOption`/`calendarFontWeight`/
     * `calendarAlignment` — the calendar events strip no longer has independent styling; it reads
     * Appearance's home-text settings and the clock's own `clockAlignment` instead (see chat
     * history: calendar/appearance styling consolidation). SQLite `DROP COLUMN` needs 3.35+, not
     * reliably available across this app's minSdk 31 devices, so — same
     * create-copy-drop-rename pattern MIGRATION_16_17 used, and for the same reason — the table is
     * recreated without the four columns rather than altered in place. `facets` has no indices or
     * declared foreign keys of its own to recreate; the child tables that reference it by name
     * (`facet_dock_apps`, `favorite_apps`, etc.) are unaffected since the table's *name* doesn't
     * change, only its column set — unlike MIGRATION_16_17's rename, where the name itself changed.
     */
    val MIGRATION_22_23: Migration = object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE facets_new (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `position` INTEGER NOT NULL, " +
                    "`overrideClock` INTEGER NOT NULL, `clockTemplateId` TEXT NOT NULL, `clockFontOption` TEXT NOT NULL, " +
                    "`clockColorOption` TEXT NOT NULL, `clockAccentColorOption` TEXT NOT NULL, `use24HourTime` INTEGER NOT NULL, " +
                    "`clockShowMeridiem` INTEGER NOT NULL, `clockDateStyle` TEXT NOT NULL, `clockAlignment` TEXT NOT NULL, " +
                    "`clockZoneHeightDp` REAL, `clockScale` REAL NOT NULL, `clockWidgetAppWidgetId` INTEGER, " +
                    "`clockWidgetWidthDp` INTEGER, `clockWidgetHeightDp` INTEGER, `overrideApps` INTEGER NOT NULL, " +
                    "`appRowPosition` TEXT NOT NULL, `appRowPresentation` TEXT NOT NULL, `listContentMode` TEXT NOT NULL, " +
                    "`appsToShowCount` INTEGER NOT NULL, `appListVerticalAlignment` TEXT NOT NULL, `overridingFavorites` INTEGER NOT NULL, " +
                    "`overrideDock` INTEGER NOT NULL, `dockDisplayMode` TEXT NOT NULL, `overrideCalendar` INTEGER NOT NULL, " +
                    "`showAllDayEvents` INTEGER NOT NULL, `selectedCalendarIdsCsv` TEXT)",
            )
            db.execSQL(
                "INSERT INTO facets_new (id, name, position, overrideClock, clockTemplateId, clockFontOption, " +
                    "clockColorOption, clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle, " +
                    "clockAlignment, clockZoneHeightDp, clockScale, clockWidgetAppWidgetId, clockWidgetWidthDp, " +
                    "clockWidgetHeightDp, overrideApps, appRowPosition, appRowPresentation, listContentMode, " +
                    "appsToShowCount, appListVerticalAlignment, overridingFavorites, overrideDock, dockDisplayMode, " +
                    "overrideCalendar, showAllDayEvents, selectedCalendarIdsCsv) " +
                    "SELECT id, name, position, overrideClock, clockTemplateId, clockFontOption, " +
                    "clockColorOption, clockAccentColorOption, use24HourTime, clockShowMeridiem, clockDateStyle, " +
                    "clockAlignment, clockZoneHeightDp, clockScale, clockWidgetAppWidgetId, clockWidgetWidthDp, " +
                    "clockWidgetHeightDp, overrideApps, appRowPosition, appRowPresentation, listContentMode, " +
                    "appsToShowCount, appListVerticalAlignment, overridingFavorites, overrideDock, dockDisplayMode, " +
                    "overrideCalendar, showAllDayEvents, selectedCalendarIdsCsv FROM facets",
            )
            db.execSQL("DROP TABLE facets")
            db.execSQL("ALTER TABLE facets_new RENAME TO facets")
        }
    }

    /**
     * Decouples `facets.appRowPosition`/`appRowPresentation`/`appListVerticalAlignment`/
     * `dockDisplayMode` from the whole-block `overrideApps`/`overrideDock` gate — these four
     * "look" fields are edited from Settings → Appearance now, independently of Dock's/Apps-list's
     * own content (see chat history: dock/favorites display controls moved to Appearance with a
     * per-field `LAUNCHER_DEFAULT` sentinel, mirroring `clockFontOption`'s existing one). No column
     * type changes — `LAUNCHER_DEFAULT` is just a new valid string for these already-`TEXT NOT NULL`
     * columns — but a data migration is still needed: a facet that was NOT overriding apps/dock had
     * its `appRowPosition`/etc columns sitting at whatever stale default they were created with
     * (unread, since resolution ignored them while `overrideApps`/`overrideDock` was `false`).
     * Leaving that stale literal value in place after this change would make the facet silently
     * start "overriding" with that value instead of continuing to inherit — so every row where the
     * matching flag is `0` gets reset to `'LAUNCHER_DEFAULT'` here; a row that *was* overriding
     * keeps its real chosen value untouched.
     */
    val MIGRATION_23_24: Migration = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "UPDATE facets SET appRowPosition = 'LAUNCHER_DEFAULT', appRowPresentation = 'LAUNCHER_DEFAULT', " +
                    "appListVerticalAlignment = 'LAUNCHER_DEFAULT' WHERE overrideApps = 0",
            )
            db.execSQL("UPDATE facets SET dockDisplayMode = 'LAUNCHER_DEFAULT' WHERE overrideDock = 0")
        }
    }

    /**
     * Adds Home app list layout (single column/two columns/grid) and its two mode-specific "look"
     * fields — brand-new columns, so (unlike [MIGRATION_23_24]) there's no prior stored value to
     * reset: every existing row gets `'LAUNCHER_DEFAULT'` straight away, same as any other
     * `LAUNCHER_DEFAULT`-sentinel field's first-ever add (see [MIGRATION_15_16]'s own `dockDisplayMode`
     * add for the shape, though that one predates the sentinel convention and used a concrete default).
     */
    val MIGRATION_24_25: Migration = object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN appListLayout TEXT NOT NULL DEFAULT 'LAUNCHER_DEFAULT'")
            db.execSQL("ALTER TABLE facets ADD COLUMN appListColumnAlignment TEXT NOT NULL DEFAULT 'LAUNCHER_DEFAULT'")
            db.execSQL("ALTER TABLE facets ADD COLUMN appListGridColumns TEXT NOT NULL DEFAULT 'LAUNCHER_DEFAULT'")
            db.execSQL("ALTER TABLE facets ADD COLUMN appListGridDisplayMode TEXT NOT NULL DEFAULT 'LAUNCHER_DEFAULT'")
        }
    }

    /** Adds `automation_rules` (facet automation). A brand-new table, so no existing data to carry over. */
    val MIGRATION_25_26: Migration = object : Migration(25, 26) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `automation_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`position` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `targetFacetId` INTEGER NOT NULL, " +
                    "`endBehavior` TEXT NOT NULL, `endFacetId` INTEGER, `triggerType` TEXT NOT NULL, " +
                    "`negated` INTEGER NOT NULL, `scheduleDays` INTEGER NOT NULL, `scheduleStartMinute` INTEGER NOT NULL, " +
                    "`scheduleEndMinute` INTEGER NOT NULL, `deviceAddress` TEXT, `deviceName` TEXT, `wifiSsid` TEXT, " +
                    "`batteryThreshold` INTEGER, `batteryDirection` TEXT, " +
                    "FOREIGN KEY(`targetFacetId`) REFERENCES `facets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`endFacetId`) REFERENCES `facets`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_rules_targetFacetId` ON `automation_rules` (`targetFacetId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_rules_endFacetId` ON `automation_rules` (`endFacetId`)")
        }
    }

    /** Adds the per-facet calendar display overrides (indicator bar on/off, number of events); existing rows keep today's look. */
    val MIGRATION_26_27: Migration = object : Migration(26, 27) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN showCalendarIndicator INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE facets ADD COLUMN calendarItemsToShow INTEGER NOT NULL DEFAULT 3")
        }
    }

    /**
     * Folds the eight Dock/Favorites tables into `app_placements` and `folder_placements` (one row per
     * placed app / folder, tagged with its `list` and owning facet). Rows are copied in `id` order so
     * relative ordering survives, then the old tables are dropped.
     */
    val MIGRATION_27_28: Migration = object : Migration(27, 28) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `app_placements` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`list` TEXT NOT NULL, `facetId` INTEGER, `ownerKey` INTEGER NOT NULL, `packageName` TEXT NOT NULL, " +
                    "`activityName` TEXT NOT NULL, `position` INTEGER NOT NULL, `profile` TEXT NOT NULL, `userId` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`facetId`) REFERENCES `facets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_app_placements_list_ownerKey_packageName_activityName_userId` " +
                    "ON `app_placements` (`list`, `ownerKey`, `packageName`, `activityName`, `userId`)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_app_placements_facetId` ON `app_placements` (`facetId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `folder_placements` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`list` TEXT NOT NULL, `facetId` INTEGER, `ownerKey` INTEGER NOT NULL, `folderId` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`facetId`) REFERENCES `facets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_folder_placements_list_ownerKey_folderId` ON `folder_placements` (`list`, `ownerKey`, `folderId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_folder_placements_facetId` ON `folder_placements` (`facetId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_folder_placements_folderId` ON `folder_placements` (`folderId`)")

            val appColumns = "`list`, `facetId`, `ownerKey`, `packageName`, `activityName`, `position`, `profile`, `userId`"
            db.execSQL("INSERT INTO `app_placements` ($appColumns) SELECT 'DOCK', NULL, 0, packageName, activityName, position, profile, userId FROM `dock_apps` ORDER BY id")
            db.execSQL("INSERT INTO `app_placements` ($appColumns) SELECT 'DOCK', facetId, facetId, packageName, activityName, position, profile, userId FROM `facet_dock_apps` ORDER BY id")
            db.execSQL("INSERT INTO `app_placements` ($appColumns) SELECT 'FAVORITES', facetId, facetId, packageName, activityName, position, profile, userId FROM `favorite_apps` ORDER BY id")
            db.execSQL("INSERT INTO `app_placements` ($appColumns) SELECT 'FAVORITES', NULL, 0, packageName, activityName, position, profile, userId FROM `default_favorite_apps` ORDER BY id")

            val folderColumns = "`list`, `facetId`, `ownerKey`, `folderId`, `position`"
            db.execSQL("INSERT INTO `folder_placements` ($folderColumns) SELECT 'DOCK', NULL, 0, folderId, position FROM `dock_folder_placements` ORDER BY id")
            db.execSQL("INSERT INTO `folder_placements` ($folderColumns) SELECT 'DOCK', facetId, facetId, folderId, position FROM `facet_dock_folder_placements` ORDER BY id")
            db.execSQL("INSERT INTO `folder_placements` ($folderColumns) SELECT 'FAVORITES', facetId, facetId, folderId, position FROM `favorite_folder_placements` ORDER BY id")
            db.execSQL("INSERT INTO `folder_placements` ($folderColumns) SELECT 'FAVORITES', NULL, 0, folderId, position FROM `default_favorite_folder_placements` ORDER BY id")

            listOf(
                "dock_apps", "facet_dock_apps", "favorite_apps", "default_favorite_apps",
                "dock_folder_placements", "facet_dock_folder_placements", "favorite_folder_placements", "default_favorite_folder_placements",
            ).forEach { db.execSQL("DROP TABLE `$it`") }
        }
    }

    /** Adds the landscape Hub's flow order to each widget; null for every existing row, which falls back to portrait's reading order. */
    val MIGRATION_28_29: Migration = object : Migration(28, 29) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE widget_placements ADD COLUMN landscapeOrder INTEGER")
        }
    }

    /** Adds `facets.landscapeClockWidgetWidthDp`/`landscapeClockWidgetHeightDp` (nullable) — a hosted clock widget's own landscape size. */
    val MIGRATION_29_30: Migration = object : Migration(29, 30) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN landscapeClockWidgetWidthDp INTEGER")
            db.execSQL("ALTER TABLE facets ADD COLUMN landscapeClockWidgetHeightDp INTEGER")
        }
    }

    /** Adds `facets.landscapeClockAlignment`/`landscapeClockZoneHeightDp`/`landscapeClockScale` (nullable) — landscape's own clock placement. */
    val MIGRATION_30_31: Migration = object : Migration(30, 31) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN landscapeClockAlignment TEXT")
            db.execSQL("ALTER TABLE facets ADD COLUMN landscapeClockZoneHeightDp REAL")
            db.execSQL("ALTER TABLE facets ADD COLUMN landscapeClockScale REAL")
        }
    }

    /** Adds `facets.landscapeAppRowPosition`/`landscapeAppListVerticalAlignment`/`landscapeAppListColumnAlignment` (nullable TEXT) — landscape's own list alignment. */
    val MIGRATION_31_32: Migration = object : Migration(31, 32) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN landscapeAppRowPosition TEXT")
            db.execSQL("ALTER TABLE facets ADD COLUMN landscapeAppListVerticalAlignment TEXT")
            db.execSQL("ALTER TABLE facets ADD COLUMN landscapeAppListColumnAlignment TEXT")
        }
    }

    /**
     * Adds the per-facet clock accessory switches (alarm and battery on, weather off, so a facet looks as it did) and the
     * two weather tables: the stored forecast hours and the single row of fetch state.
     */
    val MIGRATION_32_33: Migration = object : Migration(32, 33) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN clockShowAlarm INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE facets ADD COLUMN clockShowBattery INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE facets ADD COLUMN clockShowWeather INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `weather_hours` (`timeEpochSecond` INTEGER NOT NULL, `temperatureC` REAL NOT NULL, " +
                    "`humidityPercent` REAL, `pressureHpa` REAL, `cloudPercent` REAL, `windSpeedMps` REAL, `windFromDegrees` REAL, " +
                    "`precipitationMm` REAL, `symbolCode` TEXT, PRIMARY KEY(`timeEpochSecond`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `weather_meta` (`id` INTEGER NOT NULL, `latitude` REAL, `longitude` REAL, `altitudeM` INTEGER, " +
                    "`fetchedAtEpochSecond` INTEGER, `expiresAtEpochSecond` INTEGER, `lastModified` TEXT, `lastAttemptAtEpochSecond` INTEGER, " +
                    "`blockedUntilEpochSecond` INTEGER, `placeName` TEXT, `placeNameSource` TEXT, PRIMARY KEY(`id`))",
            )
        }
    }

    /** Adds the per-facet weather picture style (coloured, the launcher default), used while the facet overrides the clock. */
    val MIGRATION_33_34: Migration = object : Migration(33, 34) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN clockWeatherIconStyle TEXT NOT NULL DEFAULT 'COLORED'")
        }
    }

    /**
     * Adds `clock_stack_items` and gives every facet its first page at position 0: a facet with a hosted clock
     * widget gets that widget (its size and alignment carried over), every other facet gets the native clock. An
     * empty stack draws nothing, so no facet may be left without a row. The old `facets.clockWidget*` columns stay in
     * place, retired.
     */
    val MIGRATION_34_35: Migration = object : Migration(34, 35) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `clock_stack_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `facetId` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, `kind` TEXT NOT NULL, `appWidgetId` INTEGER, `widthDp` INTEGER, `heightDp` INTEGER, " +
                    "`alignment` TEXT, `landscapeWidthDp` INTEGER, `landscapeHeightDp` INTEGER, `landscapeAlignment` TEXT, " +
                    "FOREIGN KEY(`facetId`) REFERENCES `facets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_clock_stack_items_facetId_position` ON `clock_stack_items` (`facetId`, `position`)")
            db.execSQL(
                "INSERT INTO clock_stack_items (facetId, position, kind, appWidgetId, widthDp, heightDp, alignment, " +
                    "landscapeWidthDp, landscapeHeightDp, landscapeAlignment) " +
                    "SELECT id, 0, 'WIDGET', clockWidgetAppWidgetId, clockWidgetWidthDp, clockWidgetHeightDp, clockAlignment, " +
                    "landscapeClockWidgetWidthDp, landscapeClockWidgetHeightDp, landscapeClockAlignment " +
                    "FROM facets WHERE clockWidgetAppWidgetId IS NOT NULL",
            )
            db.execSQL("INSERT INTO clock_stack_items (facetId, position, kind) SELECT id, 0, 'CLOCK' FROM facets WHERE clockWidgetAppWidgetId IS NULL")
        }
    }

    /**
     * Adds `facets.clockPlacementOwn`: whether the facet's clock placement (alignment, scale, divider and their landscape
     * twins) is its own. A facet that overrides the clock already had its own, so it starts owning it; the others keep
     * showing the launcher's fallback placement until first adjusted on Home.
     */
    val MIGRATION_35_36: Migration = object : Migration(35, 36) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN clockPlacementOwn INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE facets SET clockPlacementOwn = overrideClock")
        }
    }

    /** Home's "Shrink list to fit", per facet; every existing facet follows the launcher-wide value. */
    val MIGRATION_36_37: Migration = object : Migration(36, 37) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN appListShrinkToFit TEXT NOT NULL DEFAULT 'LAUNCHER_DEFAULT'")
        }
    }

    val MIGRATION_37_38: Migration = object : Migration(37, 38) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE clock_stack_items ADD COLUMN nativeWidgetType TEXT")
            db.execSQL("ALTER TABLE widget_placements ADD COLUMN nativeWidgetType TEXT")
        }
    }

    /** What one Weather or Agenda widget on the Hub is set to instead of the launcher-wide setting. */
    val MIGRATION_38_39: Migration = object : Migration(38, 39) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE widget_placements ADD COLUMN nativeWidgetConfig TEXT")
        }
    }

    /** What one native widget page on Home's clock stack is set to instead of the launcher-wide setting. */
    val MIGRATION_39_40: Migration = object : Migration(39, 40) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE clock_stack_items ADD COLUMN nativeWidgetConfig TEXT")
        }
    }

    val MIGRATION_40_41: Migration = object : Migration(40, 41) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN clockWeatherLocation TEXT")
        }
    }

    /** A widget's own setting, and a facet's clock weather location, move from the tab-separated lines to JSON (see `LegacyNativeWidgetConfig`). */
    val MIGRATION_41_42: Migration = object : Migration(41, 42) {
        override fun migrate(db: SupportSQLiteDatabase) {
            rewriteLegacyConfigs(db, table = "widget_placements", keyColumn = "appWidgetId", column = "nativeWidgetConfig")
            rewriteLegacyConfigs(db, table = "clock_stack_items", keyColumn = "id", column = "nativeWidgetConfig")
            rewriteLegacyConfigs(db, table = "facets", keyColumn = "id", column = "clockWeatherLocation")
        }
    }

    private fun rewriteLegacyConfigs(db: SupportSQLiteDatabase, table: String, keyColumn: String, column: String) {
        val rewrites = db.query("SELECT $keyColumn, $column FROM $table WHERE $column IS NOT NULL").use { cursor ->
            buildList<Pair<Long, String?>> { while (cursor.moveToNext()) add(cursor.getLong(0) to upgradeLegacyNativeWidgetConfig(cursor.getString(1))) }
        }
        rewrites.forEach { (key, upgraded) -> db.execSQL("UPDATE $table SET $column = ? WHERE $keyColumn = ?", arrayOf<Any?>(upgraded, key)) }
    }

    /**
     * 42→43 changes no schema: it copies each facet's clock and calendar settings onto its clock page, so the 43→44 column drop loses nothing.
     * [launcherClock] reads the launcher-wide values from the settings DataStore, which a migration cannot reach on its own.
     */
    fun migration42To43(isDark: () -> Boolean = { false }, launcherClock: () -> ClockWidgetConfig): Migration = object : Migration(42, 43) {
        override fun migrate(db: SupportSQLiteDatabase) = materializeClockConfigs(db, launcherClock(), isDark())
    }

    /**
     * 56→57 changes no schema: stored widget configurations lose their "Theme inverted" text and fill choices, each becoming the fixed
     * one it was showing. [isDark] is the launcher's theme right now, read from outside the database.
     */
    fun migration56To57(isDark: () -> Boolean): Migration = object : Migration(56, 57) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val replacements = invertedWidgetConfigReplacements(isDark())
            listOf("clock_stack_items", "widget_placements").forEach { table ->
                replacements.forEach { (old, new) ->
                    db.execSQL("UPDATE $table SET nativeWidgetConfig = REPLACE(nativeWidgetConfig, ?, ?)", arrayOf<Any?>(old, new))
                }
            }
        }
    }

    /**
     * 44→45 changes no schema: it writes the launcher's dock, favorites, content mode and look into every facet that inherited them
     * ([materializeFacetDefaults]), so dropping the override flags afterwards loses nothing. [launcher] is read from the settings DataStore.
     */
    fun migration44To45(launcher: () -> LauncherSettings): Migration = object : Migration(44, 45) {
        override fun migrate(db: SupportSQLiteDatabase) = materializeFacetDefaults(db, launcher())
    }

    /**
     * 47→48 changes no schema: the launcher-wide Dock and Favorites no longer exist (a facet owns its lists, copied into it since 44→45),
     * so their rows (no facet, owner key 0) are deleted.
     */
    val MIGRATION_47_48: Migration = object : Migration(47, 48) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DELETE FROM app_placements WHERE facetId IS NULL")
            db.execSQL("DELETE FROM folder_placements WHERE facetId IS NULL")
        }
    }

    /**
     * 48→49: whether Home may rotate becomes a facet's own choice (`facets.allowLandscape`). Every facet takes the launcher-wide value the
     * switch had, so nothing changes on screen. [launcherAllowLandscape] reads it from the settings DataStore, which the database cannot.
     */
    fun migration48To49(launcherAllowLandscape: () -> Boolean): Migration = object : Migration(48, 49) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN allowLandscape INTEGER NOT NULL DEFAULT 1")
            db.execSQL("UPDATE facets SET allowLandscape = ?", arrayOf<Any?>(if (launcherAllowLandscape()) 1 else 0))
        }
    }

    /** 49→50: two per-facet glass styles (dock, apps list items), both `OFF`; the calendar's lives in the clock config, the media row's in the launcher settings. */
    val MIGRATION_49_50: Migration = object : Migration(49, 50) {
        override fun migrate(db: SupportSQLiteDatabase) {
            listOf("dockGlass", "appsListGlass").forEach {
                db.execSQL("ALTER TABLE facets ADD COLUMN $it TEXT NOT NULL DEFAULT 'OFF'")
            }
        }
    }

    /** 52→53: every facet gets a permanent UUID (backed-up automation rules point at it), one per existing row, kept unique by an index. */
    val MIGRATION_52_53: Migration = object : Migration(52, 53) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE facets ADD COLUMN uuid TEXT NOT NULL DEFAULT ''")
            val ids = db.query("SELECT id FROM facets").use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) }
            }
            ids.forEach { id -> db.execSQL("UPDATE facets SET uuid = ? WHERE id = ?", arrayOf<Any?>(newFacetUuid(), id)) }
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_facets_uuid ON facets (uuid)")
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16,
        MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22,
        MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28,
        MIGRATION_28_29,
        MIGRATION_29_30,
        MIGRATION_30_31,
        MIGRATION_31_32,
        MIGRATION_32_33,
        MIGRATION_33_34,
        MIGRATION_34_35,
        MIGRATION_35_36,
        MIGRATION_36_37,
        MIGRATION_37_38,
        MIGRATION_38_39,
        MIGRATION_39_40,
        MIGRATION_40_41,
        MIGRATION_41_42,
        MIGRATION_47_48,
        MIGRATION_49_50,
        MIGRATION_52_53,
    )
}
