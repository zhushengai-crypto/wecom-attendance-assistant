package cn.daoer.attendanceassistant.core;

/** One concrete alarm time derived from a nominal daily time slot. */
public final class JitteredOccurrence {
    private final int nominalDateKey;
    private final int baseMinuteOfDay;
    private final int offsetMinutes;
    private final long triggerAtMillis;
    private final int safetyDelayMinutes;

    public JitteredOccurrence(
            int nominalDateKey,
            int baseMinuteOfDay,
            int offsetMinutes,
            long triggerAtMillis
    ) {
        this(nominalDateKey, baseMinuteOfDay, offsetMinutes, triggerAtMillis, 0);
    }

    public JitteredOccurrence(
            int nominalDateKey,
            int baseMinuteOfDay,
            int offsetMinutes,
            long triggerAtMillis,
            int safetyDelayMinutes
    ) {
        this.nominalDateKey = nominalDateKey;
        this.baseMinuteOfDay = baseMinuteOfDay;
        this.offsetMinutes = offsetMinutes;
        this.triggerAtMillis = triggerAtMillis;
        this.safetyDelayMinutes = safetyDelayMinutes;
    }

    public int getNominalDateKey() {
        return nominalDateKey;
    }

    public int getBaseMinuteOfDay() {
        return baseMinuteOfDay;
    }

    public int getOffsetMinutes() {
        return offsetMinutes;
    }

    public long getTriggerAtMillis() {
        return triggerAtMillis;
    }

    /** Additional delay used only when DST normalization compresses two alarms. */
    public int getSafetyDelayMinutes() {
        return safetyDelayMinutes;
    }
}
