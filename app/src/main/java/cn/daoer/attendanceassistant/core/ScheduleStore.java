package cn.daoer.attendanceassistant.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;

/** Persists v3 multi-time schedules and migrates older configurations once. */
public final class ScheduleStore {
    private static final String PREFS = "daily_schedule_v2";
    private static final String KEY_SCHEMA = "schema";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_TIMES = "times";
    private static final String KEY_JITTER_ENABLED = "jitter_enabled";
    private static final String KEY_JITTER_MINUTES = "jitter_minutes";
    private static final String KEY_JITTER_SEED = "jitter_seed";
    private static final String KEY_REVISION = "revision";
    private static final int SCHEMA_VERSION = 3;

    private static final String LEGACY_PREFS = "schedule_rule";
    private static final String LEGACY_ENABLED = "enabled";
    private static final String LEGACY_HOUR = "hour";
    private static final String LEGACY_MINUTE = "minute";

    private final Context context;

    public ScheduleStore(Context context) {
        this.context = context.getApplicationContext();
    }

    public DailySchedule load() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (SchedulePersistencePolicy.shouldMigrateLegacy(prefs.contains(KEY_SCHEMA))) {
            DailySchedule migrated = migrateLegacy();
            save(migrated);
            return migrated;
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
        boolean saved = prefs
                .edit()
                .putInt(KEY_SCHEMA, SCHEMA_VERSION)
                .putBoolean(KEY_ENABLED, schedule.isEnabled())
                .putString(KEY_TIMES, ScheduleCodec.encode(schedule.getTimes()))
                .putBoolean(KEY_JITTER_ENABLED, schedule.isJitterEnabled())
                .putInt(KEY_JITTER_MINUTES, schedule.getJitterMinutes())
                .putLong(KEY_REVISION, nextRevision)
                .commit();
        if (!saved) {
            throw new IllegalStateException("unable to persist daily schedule");
        }

        // Keep a safe downgrade snapshot, but KEY_SCHEMA always wins after an
        // empty v2 list so deleted times can never resurrect from legacy data.
        SharedPreferences.Editor legacy = context.getSharedPreferences(
                LEGACY_PREFS, Context.MODE_PRIVATE).edit();
        DailyTime downgradeTime = ScheduleMigrationPolicy.firstIndividuallyEnabledTime(schedule);
        legacy.putBoolean(LEGACY_ENABLED, schedule.isEnabled() && downgradeTime != null);
        if (downgradeTime != null) {
            legacy.putInt(LEGACY_HOUR, downgradeTime.getHour());
            legacy.putInt(LEGACY_MINUTE, downgradeTime.getMinute());
        }
        legacy.apply();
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
}
