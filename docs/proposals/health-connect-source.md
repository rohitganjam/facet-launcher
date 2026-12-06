# Health Connect as an optional source for steps and water (future, not approved)

Status: idea only. Today steps come from the phone's step counter sensor and water is logged by hand, both stored on the phone (`StepsRepository`, `WaterRepository`). That stays the default and is enough for now. This records what an optional Health Connect source would take, checked against the Health Connect docs on 2026-12-06.

## Goal
Let a user whose steps and water already live in other fitness apps (a watch, Google Fit, Samsung Health) see the same numbers in the Steps, Water and Pulse widgets and the clock's accessory row, without giving up the on-device default.

## Product shape
- A **Source** choice in each item's own card on the clock accessories sheet, and in the Steps, Water and Pulse widget settings sheets. Off by default; no onboarding prompt or nudge.
- **Steps source:** *This phone* (default) or *Health Connect*. Read-only. We never write steps: our sensor's steps would double count with what the phone's own fitness services already write.
- **Water source:** *Facet only* (default) or *Sync with Health Connect*. With sync on, a glass logged here is also written as a hydration record, and water other apps wrote is read in. Needs a **Glass size** setting (default 250 ml), because Health Connect stores volume, not glasses.
- Copy: "Includes steps from your watch and other fitness apps. Facet only reads them." / "Glasses you log here are also saved to Health Connect, and water logged in other apps shows up here." Above the system permission screen: "Facet reads your steps from Health Connect to show them on your home screen. The data stays on your phone."
- Where Health Connect is missing the row says "Not available on this phone". If the permission is refused the item falls back to *This phone* with a one-line note.

## What Health Connect stores for water
A `HydrationRecord` is one drink: `startTime`, `endTime`, optional zone offsets, `volume` (required, 0 to 100 L) and `metadata`. No glass count, goal or drink type. Goals stay in Facet. Writes need `metadata` with a recording method and a device type (mandatory from `connect-client` 1.1.0).

## Reading the right value
- **Steps:** `aggregate` with `StepsRecord.COUNT_TOTAL` over local midnight to now. Health Connect de-duplicates overlapping Activity data across apps using the priority order the user sets in Health Connect, so never sum records ourselves. Hourly bars: `aggregateGroupByDuration` with one-hour buckets (a bucket with no data is left out of the list, so fill gaps with zero).
- **Water:** `HydrationRecord.VOLUME_TOTAL`. **Not de-duplicated**: only Activity and Sleep are, so a hydration total adds up every app's records. If another app copies our entries back in, a glass counts twice. Decide whether the synced total filters with `dataOriginFilter` or includes other apps, and say so in the copy.
- Convert volume to glasses by dividing by the glass size; show a fraction or round, and decide which before building.
- Day boundaries are local time (`ZoneId.systemDefault()`), the same as today.
- Fall back to the sensor (steps) or the local count (water) whenever Health Connect is unavailable or not permitted.

## Limits to design around
- **30-day history:** only data from up to 30 days before the grant is readable without `READ_HEALTH_DATA_HISTORY`. Irrelevant for a today widget, relevant for any trend view.
- **No live push:** poll on a timer and when the launcher comes to the front, or use the changes API. Watches sync in batches, so values can lag.
- **Background reads** need `READ_HEALTH_DATA_IN_BACKGROUND` and a `getFeatureStatus(FEATURE_READ_HEALTH_DATA_IN_BACKGROUND)` check. Not planned: update while the launcher is open only.
- Other apps (Google Fit, Samsung Health) apply their own merging, so a small difference from their screens is possible; ours matches Health Connect's own totals.

## Work
1. **Dependency and manifest:** `androidx.health.connect:connect-client` (1.1.0 needs `compileSdk` 36 and AGP 8.9.1 or higher). Permissions `READ_STEPS`, `READ_HYDRATION`, `WRITE_HYDRATION`. A `<queries>` entry for `com.google.android.apps.healthdata`. An activity handling the permissions-rationale intent that shows our privacy text.
2. **Data layer:** a `HealthConnectRepository` (availability via `getSdkStatus`, permission state, aggregates, hydration insert and delete) behind the existing `StepsRepository` / `WaterRepository` so the UI does not change. A per-item source setting in the activity DataStore, and a backup field (`BackupBundle`, bump `CURRENT_BACKUP_VERSION`).
3. **Water writes:** write with our own client record ID per logged glass so removing a glass deletes just that record. The docs pages checked do not cover deleting by client record ID or whether an app may delete other apps' records; confirm `deleteRecords` in the API reference before building.
4. **UI:** the Source rows, Glass size stepper, permission flow, fallback notes, in all eight locales, with tests (`HealthConnectRepositoryTest` with a fake client, screen tests for the rows).
5. **Docs:** architecture `02 §5` (keys), `03`, `07`, `20`; `TEST_REGISTRY.md`.
6. **Store and policy (the gating work):** Play Console Health apps declaration and the Health Connect permissions declaration with a justification; a privacy-policy section naming Health Connect, what is read and written, and that nothing leaves the phone (site repo `build.py`, also still owed for the existing activity and Usage access permissions). Play can reject or delay a release over this, so do it first.

## Open questions
- Does the synced water total include other apps' records, or only ours?
- Show glasses as a fraction or round?
- Is the Play review worth it for the share of users with a watch or fitness app? There is no usage data; ask before building.
