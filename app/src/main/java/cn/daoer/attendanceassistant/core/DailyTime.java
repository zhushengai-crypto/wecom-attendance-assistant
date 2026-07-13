package cn.daoer.attendanceassistant.core;

import java.util.Locale;

/** One independently enabled wall-clock time in a daily schedule. */
public final class DailyTime implements Comparable<DailyTime> {
    public static final int MINUTES_PER_DAY = 24 * 60;

    private final int minuteOfDay;
    private final boolean enabled;

    public DailyTime(int minuteOfDay, boolean enabled) {
        if (minuteOfDay < 0 || minuteOfDay >= MINUTES_PER_DAY) {
            throw new IllegalArgumentException("minuteOfDay out of range: " + minuteOfDay);
        }
        this.minuteOfDay = minuteOfDay;
        this.enabled = enabled;
    }

    public static DailyTime of(int hour, int minute, boolean enabled) {
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            throw new IllegalArgumentException("invalid daily time: " + hour + ":" + minute);
        }
        return new DailyTime(hour * 60 + minute, enabled);
    }

    public int getMinuteOfDay() {
        return minuteOfDay;
    }

    public int getHour() {
        return minuteOfDay / 60;
    }

    public int getMinute() {
        return minuteOfDay % 60;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public DailyTime withEnabled(boolean value) {
        return new DailyTime(minuteOfDay, value);
    }

    public String format() {
        return String.format(Locale.CHINA, "%02d:%02d", getHour(), getMinute());
    }

    @Override
    public int compareTo(DailyTime other) {
        return Integer.compare(minuteOfDay, other.minuteOfDay);
    }

    @Override
    public boolean equals(Object value) {
        if (this == value) {
            return true;
        }
        if (!(value instanceof DailyTime)) {
            return false;
        }
        DailyTime other = (DailyTime) value;
        return minuteOfDay == other.minuteOfDay && enabled == other.enabled;
    }

    @Override
    public int hashCode() {
        return minuteOfDay * 31 + (enabled ? 1 : 0);
    }
}
