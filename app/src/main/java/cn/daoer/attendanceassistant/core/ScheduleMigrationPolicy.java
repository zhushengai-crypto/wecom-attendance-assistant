package cn.daoer.attendanceassistant.core;

import java.util.Collections;

/** Pure, fail-safe v0.4 singleton migration and downgrade selection policy. */
public final class ScheduleMigrationPolicy {
    private ScheduleMigrationPolicy() {
    }

    public static DailySchedule fromLegacy(
            boolean hasLegacy,
            boolean enabled,
            int hour,
            int minute
    ) {
        if (!hasLegacy || hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            return DailySchedule.empty();
        }
        return new DailySchedule(
                enabled,
                Collections.singletonList(DailyTime.of(hour, minute, true))
        );
    }

    public static DailyTime firstIndividuallyEnabledTime(DailySchedule schedule) {
        for (DailyTime time : schedule.getTimes()) {
            if (time.isEnabled()) {
                return time;
            }
        }
        return null;
    }
}
