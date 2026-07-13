package cn.daoer.attendanceassistant.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Deterministic SharedPreferences representation: minute:enabled;minute:enabled. */
public final class ScheduleCodec {
    private ScheduleCodec() {
    }

    public static String encode(List<DailyTime> values) {
        List<DailyTime> sorted = new ArrayList<>();
        if (values != null) {
            sorted.addAll(values);
        }
        Collections.sort(sorted);
        StringBuilder result = new StringBuilder();
        int previous = -1;
        for (DailyTime value : sorted) {
            if (value == null || value.getMinuteOfDay() == previous) {
                throw new IllegalArgumentException("cannot encode null or duplicate daily time");
            }
            if (result.length() > 0) {
                result.append(';');
            }
            result.append(value.getMinuteOfDay())
                    .append(':')
                    .append(value.isEnabled() ? '1' : '0');
            previous = value.getMinuteOfDay();
        }
        return result.toString();
    }

    public static List<DailyTime> decode(String encoded) {
        if (encoded == null || encoded.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<DailyTime> result = new ArrayList<>();
        String[] entries = encoded.split(";", -1);
        for (String entry : entries) {
            String[] parts = entry.split(":", -1);
            if (parts.length != 2 || !("1".equals(parts[1]) || "0".equals(parts[1]))) {
                throw new IllegalArgumentException("invalid daily schedule token: " + entry);
            }
            try {
                result.add(new DailyTime(Integer.parseInt(parts[0]), "1".equals(parts[1])));
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("invalid daily schedule minute: " + entry, exception);
            }
        }
        return new DailySchedule(false, result).getTimes();
    }
}
