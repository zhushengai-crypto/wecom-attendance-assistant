package cn.daoer.attendanceassistant.core;

import java.util.List;

/** Prevents a new slot from starting while the previous automation may still be running. */
public final class ScheduleSpacingPolicy {
    public static final int MINIMUM_SPACING_MINUTES = 3;

    private ScheduleSpacingPolicy() {
    }

    public static boolean isAllowed(
            List<DailyTime> existing,
            int candidateMinuteOfDay,
            Integer excludedMinuteOfDay
    ) {
        return isAllowed(
                existing,
                candidateMinuteOfDay,
                true,
                excludedMinuteOfDay,
                false,
                DailySchedule.DEFAULT_JITTER_MINUTES
        );
    }

    public static boolean isAllowed(
            List<DailyTime> existing,
            int candidateMinuteOfDay,
            boolean candidateEnabled,
            Integer excludedMinuteOfDay,
            boolean jitterEnabled,
            int jitterMinutes
    ) {
        if (candidateMinuteOfDay < 0 || candidateMinuteOfDay >= DailyTime.MINUTES_PER_DAY) {
            return false;
        }
        if (!candidateEnabled || existing == null) {
            return true;
        }
        int required = requiredSpacing(jitterEnabled, jitterMinutes);
        for (DailyTime time : existing) {
            if (excludedMinuteOfDay != null
                    && time.getMinuteOfDay() == excludedMinuteOfDay) {
                continue;
            }
            if (!time.isEnabled()) {
                continue;
            }
            int difference = Math.abs(time.getMinuteOfDay() - candidateMinuteOfDay);
            int circularDifference = Math.min(
                    difference, DailyTime.MINUTES_PER_DAY - difference);
            if (circularDifference < required) {
                return false;
            }
        }
        return true;
    }

    public static boolean isScheduleAllowed(DailySchedule schedule) {
        for (DailyTime time : schedule.getTimes()) {
            if (!isAllowed(
                    schedule.getTimes(),
                    time.getMinuteOfDay(),
                    time.isEnabled(),
                    time.getMinuteOfDay(),
                    schedule.isJitterEnabled(),
                    schedule.getJitterMinutes())) {
                return false;
            }
        }
        return true;
    }

    public static int requiredSpacing(boolean jitterEnabled, int jitterMinutes) {
        if (!jitterEnabled) {
            return MINIMUM_SPACING_MINUTES;
        }
        if (jitterMinutes < 1 || jitterMinutes > DailySchedule.MAX_JITTER_MINUTES) {
            throw new IllegalArgumentException("jitterMinutes out of range: " + jitterMinutes);
        }
        return MINIMUM_SPACING_MINUTES + jitterMinutes * 2;
    }
}
