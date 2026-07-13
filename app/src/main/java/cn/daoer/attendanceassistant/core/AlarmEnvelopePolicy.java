package cn.daoer.attendanceassistant.core;

import java.util.TimeZone;

/** Pure validation for a scheduled broadcast before it can start automation. */
public final class AlarmEnvelopePolicy {
    public static final long EARLY_TOLERANCE_MILLIS = 0L;
    public static final long MAX_LATE_MILLIS = 60L * 60L * 1000L;

    private AlarmEnvelopePolicy() {
    }

    public static boolean isValid(
            DailySchedule schedule,
            int baseMinuteOfDay,
            int nominalDateKey,
            int offsetMinutes,
            int safetyDelayMinutes,
            long triggerAtMillis,
            long fingerprint,
            long jitterSeed,
            long revision,
            long receivedAtMillis,
            TimeZone timeZone
    ) {
        if (schedule == null || !schedule.isEnabled()) {
            return false;
        }
        DailyTime time = schedule.find(baseMinuteOfDay);
        if (time == null || !time.isEnabled()) {
            return false;
        }
        if (fingerprint != ScheduleFingerprintPolicy.fingerprint(
                schedule, jitterSeed, revision)) {
            return false;
        }
        int maximumSafetyDelay = Math.max(0, schedule.activeCount() - 1)
                * ScheduleSpacingPolicy.MINIMUM_SPACING_MINUTES;
        if (safetyDelayMinutes < 0 || safetyDelayMinutes > maximumSafetyDelay) {
            return false;
        }
        JitteredOccurrence expected;
        try {
            expected = JitteredOccurrencePolicy.occurrenceForNominalDate(
                    baseMinuteOfDay,
                    nominalDateKey,
                    timeZone,
                    schedule.isJitterEnabled(),
                    schedule.getJitterMinutes(),
                    jitterSeed
            );
        } catch (RuntimeException invalidEnvelope) {
            return false;
        }
        long expectedTrigger = expected.getTriggerAtMillis()
                + safetyDelayMinutes * 60_000L;
        if (expected.getOffsetMinutes() != offsetMinutes
                || expectedTrigger != triggerAtMillis) {
            return false;
        }
        long lateness = receivedAtMillis - triggerAtMillis;
        return lateness >= -EARLY_TOLERANCE_MILLIS && lateness <= MAX_LATE_MILLIS;
    }
}
