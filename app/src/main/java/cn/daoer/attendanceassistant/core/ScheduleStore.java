package cn.daoer.attendanceassistant.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;
import java.util.Set;

/** Persists v4 schedules, stable jitter, and nominal-date rest-day overrides. */
public final class ScheduleStore {
    private static final String PREFS = "daily_schedule_v2";
    private static final String KEY_SCHEMA = "schema";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_TIMES = "times";
    private static final String KEY_JITTER_ENABLED = "jitter_enabled";
    private static final String KEY_JITTER_MINUTES = "jitter_minutes";
    private static final String KEY_JITTER_SEED = "jitter_seed";
    private static final String KEY_REST_DATES = "rest_dates";
    private static final String KEY_REST_DATES_CHECKSUM = "rest_dates_checksum";
    private static final String KEY_REVISION = "revision";
    private static final int SCHEMA_VERSION = 4;

    private static final String LEGACY_PREFS = "schedule_rule";
    private static final String LEGACY_ENABLED = "enabled";
    private static final String LEGACY_HOUR = "hour";
    private static final String LEGACY_MINUTE = "minute";
    private static final String LEGACY_MODERN_SNAPSHOT_SEEN = "modern_snapshot_seen";

    private final Context context;

    public ScheduleStore(Context context) {
        this.context = context.getApplicationContext();
    }

    public DailySchedule load() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean schemaPresent = prefs.contains(KEY_SCHEMA);
        boolean modernSnapshotSeen = modernSnapshotPreviouslySeen();
        if (SchedulePersistencePolicy.shouldMigrateLegacy(
                schemaPresent, modernSnapshotSeen)) {
            DailySchedule migrated = migrateLegacy();
            save(migrated);
            return migrated;
        }
        if (!schemaPresent) {
            // The modern preferences disappeared after a successful migration.
            // Never resurrect the retained downgrade snapshot without rest dates.
            return DailySchedule.empty();
        }
        try {
            Integer storedJitterMinutes = prefs.contains(KEY_JITTER_MINUTES)
                    ? prefs.getInt(KEY_JITTER_MINUTES, DailySchedule.DEFAULT_JITTER_MINUTES)
                    : null;
            DailySchedule schedule = SchedulePersistencePolicy.restore(
                    prefs.getBoolean(KEY_ENABLED, false),
                    prefs.getString(KEY_TIMES, ""),
                    prefs.getBoolean(KEY_JITTER_ENABLED, false),
                    storedJitterMinutes
            );
            if (prefs.getInt(KEY_SCHEMA, 2) < SCHEMA_VERSION) {
                save(schedule);
            }
            return schedule;
        } catch (RuntimeException invalidData) {
            return DailySchedule.empty();
        }
    }

    public void save(DailySchedule schedule) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long nextRevision = prefs.getLong(KEY_REVISION, 0L) + 1L;
        int previousSchema = prefs.getInt(KEY_SCHEMA, 0);

        // Persist the cross-file migration marker first. If the modern commit
        // fails afterwards, the next load fails closed instead of reviving a
        // legacy enabled time without its rest-day calendar.
        SharedPreferences.Editor legacy = context.getSharedPreferences(
                LEGACY_PREFS, Context.MODE_PRIVATE).edit();
        DailyTime downgradeTime = ScheduleMigrationPolicy.firstIndividuallyEnabledTime(schedule);
        legacy.putBoolean(LEGACY_MODERN_SNAPSHOT_SEEN, true);
        legacy.putBoolean(LEGACY_ENABLED, schedule.isEnabled() && downgradeTime != null);
        if (downgradeTime != null) {
            legacy.putInt(LEGACY_HOUR, downgradeTime.getHour());
            legacy.putInt(LEGACY_MINUTE, downgradeTime.getMinute());
        }
        if (!legacy.commit()) {
            throw new IllegalStateException("unable to persist migration guard");
        }

        SharedPreferences.Editor editor = prefs
                .edit()
                .putInt(KEY_SCHEMA, SCHEMA_VERSION)
                .putBoolean(KEY_ENABLED, schedule.isEnabled())
                .putString(KEY_TIMES, ScheduleCodec.encode(schedule.getTimes()))
                .putBoolean(KEY_JITTER_ENABLED, schedule.isJitterEnabled())
                .putInt(KEY_JITTER_MINUTES, schedule.getJitterMinutes())
                .putLong(KEY_REVISION, nextRevision);
        if (previousSchema < SCHEMA_VERSION) {
            String migratedRestDates = prefs.contains(KEY_REST_DATES)
                    ? prefs.getString(KEY_REST_DATES, null)
                    : "";
            RestDaySnapshot migratedRestSnapshot =
                    RestDayPersistencePolicy.restore(migratedRestDates);
            if (!migratedRestSnapshot.isValid()) {
                throw new IllegalStateException("unable to migrate invalid rest dates");
            }
            // Marker and checksum are written atomically with v3 -> v4 migration.
            editor.putString(KEY_REST_DATES, migratedRestDates);
            editor.putLong(
                    KEY_REST_DATES_CHECKSUM,
                    RestDayIntegrityPolicy.checksum(migratedRestDates));
        }
        boolean saved = editor.commit();
        if (!saved) {
            throw new IllegalStateException("unable to persist daily schedule");
        }
    }

    /** Invalid encoded dates are fail-closed by returning an invalid snapshot. */
    public RestDaySnapshot loadRestDays() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            if (!prefs.contains(KEY_SCHEMA)
                    || prefs.getInt(KEY_SCHEMA, 0) < SCHEMA_VERSION) {
                // Complete the legacy migration first so schedule and calendar share
                // one authoritative revision namespace.
                load();
                prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            }
            if (!prefs.contains(KEY_REST_DATES)
                    || !prefs.contains(KEY_REST_DATES_CHECKSUM)) {
                return RestDaySnapshot.invalid();
            }
            String encodedDates = prefs.getString(KEY_REST_DATES, null);
            long storedChecksum = prefs.getLong(KEY_REST_DATES_CHECKSUM, -1L);
            if (!RestDayIntegrityPolicy.matches(encodedDates, storedChecksum)) {
                return RestDaySnapshot.invalid();
            }
            return RestDayPersistencePolicy.restore(encodedDates);
        } catch (RuntimeException invalidStoredValue) {
            return RestDaySnapshot.invalid();
        }
    }

    public void saveRestDays(Set<Integer> restDateKeys) {
        String encoded = RestDayCodec.encode(restDateKeys);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.contains(KEY_SCHEMA)
                || prefs.getInt(KEY_SCHEMA, 0) < SCHEMA_VERSION) {
            DailySchedule recovered = load();
            prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (!prefs.contains(KEY_SCHEMA)) {
                // Explicit calendar reset is also the recovery path after the
                // modern preference file disappeared. Keep the schedule off.
                save(recovered);
                prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            }
        }
        long nextRevision = prefs.getLong(KEY_REVISION, 0L) + 1L;
        boolean saved = prefs
                .edit()
                .putInt(KEY_SCHEMA, SCHEMA_VERSION)
                .putString(KEY_REST_DATES, encoded)
                .putLong(KEY_REST_DATES_CHECKSUM, RestDayIntegrityPolicy.checksum(encoded))
                .putLong(KEY_REVISION, nextRevision)
                .commit();
        if (!saved) {
            throw new IllegalStateException("unable to persist rest dates");
        }
    }

    public long getRevision() {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_REVISION, 0L);
    }

    public synchronized long getOrCreateJitterSeed() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.contains(KEY_JITTER_SEED)) {
            return prefs.getLong(KEY_JITTER_SEED, 0L);
        }
        long seed = new SecureRandom().nextLong();
        if (!prefs.edit().putLong(KEY_JITTER_SEED, seed).commit()) {
            throw new IllegalStateException("unable to persist jitter seed");
        }
        return seed;
    }

    private DailySchedule migrateLegacy() {
        SharedPreferences legacy = context.getSharedPreferences(
                LEGACY_PREFS, Context.MODE_PRIVATE);
        boolean hasLegacy = legacy.contains(LEGACY_ENABLED)
                || legacy.contains(LEGACY_HOUR)
                || legacy.contains(LEGACY_MINUTE);
        int hour = legacy.getInt(LEGACY_HOUR, 9);
        int minute = legacy.getInt(LEGACY_MINUTE, 0);
        return ScheduleMigrationPolicy.fromLegacy(
                hasLegacy,
                legacy.getBoolean(LEGACY_ENABLED, false),
                hour,
                minute
        );
    }

    private boolean modernSnapshotPreviouslySeen() {
        try {
            return context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
                    .getBoolean(LEGACY_MODERN_SNAPSHOT_SEEN, false);
        } catch (RuntimeException invalidMarker) {
            return true;
        }
    }
}
