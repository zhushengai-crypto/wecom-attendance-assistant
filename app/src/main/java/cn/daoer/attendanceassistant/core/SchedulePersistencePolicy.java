package cn.daoer.attendanceassistant.core;

/** Pure decoding and fail-safe defaults for the multi-time schedule snapshot. */
public final class SchedulePersistencePolicy {
    private SchedulePersistencePolicy() {
    }

    public static boolean shouldMigrateLegacy(
            boolean schemaMarkerPresent,
            boolean modernSnapshotPreviouslySeen
    ) {
        return !schemaMarkerPresent && !modernSnapshotPreviouslySeen;
    }

    public static DailySchedule restore(
            boolean masterEnabled,
            String encodedTimes,
            boolean requestedJitter,
            Integer storedJitterMinutes
    ) {
        boolean validJitter = storedJitterMinutes != null
                && storedJitterMinutes >= 1
                && storedJitterMinutes <= DailySchedule.MAX_JITTER_MINUTES;
        int minutes = validJitter
                ? storedJitterMinutes
                : DailySchedule.DEFAULT_JITTER_MINUTES;
        return new DailySchedule(
                masterEnabled,
                ScheduleCodec.decode(encodedTimes == null ? "" : encodedTimes),
                validJitter && requestedJitter,
                minutes
        );
    }
}
