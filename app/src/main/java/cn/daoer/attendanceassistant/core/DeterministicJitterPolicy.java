package cn.daoer.attendanceassistant.core;

/**
 * Produces a stable pseudo-random offset for one nominal date and time slot.
 * The persisted seed makes a reboot or reschedule reuse the same day's result.
 */
public final class DeterministicJitterPolicy {
    private DeterministicJitterPolicy() {
    }

    public static int offsetMinutes(
            long seed,
            int nominalDateKey,
            int baseMinuteOfDay,
            boolean enabled,
            int radiusMinutes
    ) {
        if (!enabled) {
            return 0;
        }
        if (baseMinuteOfDay < 0 || baseMinuteOfDay >= DailyTime.MINUTES_PER_DAY) {
            throw new IllegalArgumentException("baseMinuteOfDay out of range: " + baseMinuteOfDay);
        }
        if (radiusMinutes < 1 || radiusMinutes > DailySchedule.MAX_JITTER_MINUTES) {
            throw new IllegalArgumentException("radiusMinutes out of range: " + radiusMinutes);
        }
        long value = seed;
        value ^= 0x9E3779B97F4A7C15L * nominalDateKey;
        value ^= 0xD1B54A32D192ED03L * (baseMinuteOfDay + 1L);
        long mixed = mix64(value);
        int width = radiusMinutes * 2 + 1;
        return (int) Math.floorMod(mixed, (long) width) - radiusMinutes;
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
