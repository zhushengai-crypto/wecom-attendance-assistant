package cn.daoer.attendanceassistant.core;

/** Pure bounded serialization for delivered nominal occurrence tokens. */
public final class OccurrenceTokenPolicy {
    private OccurrenceTokenPolicy() {
    }

    public static boolean contains(String serialized, int baseMinuteOfDay, int nominalDateKey) {
        String wanted = token(baseMinuteOfDay, nominalDateKey);
        if (serialized == null || serialized.isEmpty()) {
            return false;
        }
        for (String value : serialized.split(";")) {
            if (wanted.equals(value)) {
                return true;
            }
        }
        return false;
    }

    public static String add(
            String serialized,
            int baseMinuteOfDay,
            int nominalDateKey,
            int maximumTokens
    ) {
        if (maximumTokens < 1) {
            throw new IllegalArgumentException("maximumTokens must be positive");
        }
        String wanted = token(baseMinuteOfDay, nominalDateKey);
        if (contains(serialized, baseMinuteOfDay, nominalDateKey)) {
            return serialized;
        }
        StringBuilder updated = new StringBuilder(wanted);
        int retained = 1;
        if (serialized != null) {
            for (String value : serialized.split(";")) {
                if (value.isEmpty() || retained >= maximumTokens) {
                    continue;
                }
                updated.append(';').append(value);
                retained++;
            }
        }
        return updated.toString();
    }

    private static String token(int baseMinuteOfDay, int nominalDateKey) {
        if (baseMinuteOfDay < 0 || baseMinuteOfDay >= DailyTime.MINUTES_PER_DAY) {
            throw new IllegalArgumentException("baseMinuteOfDay out of range: " + baseMinuteOfDay);
        }
        if (nominalDateKey <= 0) {
            throw new IllegalArgumentException("invalid nominalDateKey: " + nominalDateKey);
        }
        return baseMinuteOfDay + "@" + nominalDateKey;
    }
}
