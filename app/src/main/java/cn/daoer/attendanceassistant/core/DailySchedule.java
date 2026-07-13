package cn.daoer.attendanceassistant.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/** Immutable, sorted and duplicate-free collection of daily punch times. */
public final class DailySchedule {
    public static final int DEFAULT_JITTER_MINUTES = 5;
    public static final int MAX_JITTER_MINUTES = 30;

    private final boolean enabled;
    private final List<DailyTime> times;
    private final boolean jitterEnabled;
    private final int jitterMinutes;

    public DailySchedule(boolean enabled, List<DailyTime> values) {
        this(enabled, values, false, DEFAULT_JITTER_MINUTES);
    }

    public DailySchedule(
            boolean enabled,
            List<DailyTime> values,
            boolean jitterEnabled,
            int jitterMinutes
    ) {
        if (jitterMinutes < 1 || jitterMinutes > MAX_JITTER_MINUTES) {
            throw new IllegalArgumentException("jitterMinutes out of range: " + jitterMinutes);
        }
        List<DailyTime> copy = new ArrayList<>();
        if (values != null) {
            copy.addAll(values);
        }
        Collections.sort(copy);
        int previous = -1;
        for (DailyTime value : copy) {
            if (value == null || value.getMinuteOfDay() == previous) {
                throw new IllegalArgumentException("daily times must be non-null and unique");
            }
            previous = value.getMinuteOfDay();
        }
        this.enabled = enabled;
        this.times = Collections.unmodifiableList(copy);
        this.jitterEnabled = jitterEnabled;
        this.jitterMinutes = jitterMinutes;
    }

    public static DailySchedule empty() {
        return new DailySchedule(false, Collections.emptyList());
    }

    public boolean isEnabled() {
        return enabled;
    }

    public List<DailyTime> getTimes() {
        return times;
    }

    public boolean isJitterEnabled() {
        return jitterEnabled;
    }

    public int getJitterMinutes() {
        return jitterMinutes;
    }

    public DailySchedule withEnabled(boolean value) {
        return new DailySchedule(value, times, jitterEnabled, jitterMinutes);
    }

    public DailySchedule withJitter(boolean value, int minutes) {
        return new DailySchedule(enabled, times, value, minutes);
    }

    public DailySchedule add(DailyTime value) {
        if (find(value.getMinuteOfDay()) != null) {
            throw new IllegalArgumentException("duplicate daily time: " + value.format());
        }
        List<DailyTime> result = new ArrayList<>(times);
        result.add(value);
        return new DailySchedule(enabled, result, jitterEnabled, jitterMinutes);
    }

    public DailySchedule replace(int originalMinuteOfDay, DailyTime replacement) {
        if (originalMinuteOfDay != replacement.getMinuteOfDay()
                && find(replacement.getMinuteOfDay()) != null) {
            throw new IllegalArgumentException("duplicate daily time: " + replacement.format());
        }
        List<DailyTime> result = new ArrayList<>();
        boolean found = false;
        for (DailyTime value : times) {
            if (value.getMinuteOfDay() == originalMinuteOfDay) {
                result.add(replacement);
                found = true;
            } else {
                result.add(value);
            }
        }
        if (!found) {
            throw new IllegalArgumentException("daily time not found: " + originalMinuteOfDay);
        }
        return new DailySchedule(enabled, result, jitterEnabled, jitterMinutes);
    }

    public DailySchedule remove(int minuteOfDay) {
        List<DailyTime> result = new ArrayList<>();
        for (DailyTime value : times) {
            if (value.getMinuteOfDay() != minuteOfDay) {
                result.add(value);
            }
        }
        return new DailySchedule(
                enabled && !result.isEmpty(), result, jitterEnabled, jitterMinutes);
    }

    public DailyTime find(int minuteOfDay) {
        for (DailyTime value : times) {
            if (value.getMinuteOfDay() == minuteOfDay) {
                return value;
            }
        }
        return null;
    }

    public int activeCount() {
        if (!enabled) {
            return 0;
        }
        int count = 0;
        for (DailyTime value : times) {
            if (value.isEnabled()) {
                count++;
            }
        }
        return count;
    }

    public long nextTriggerMillis(long nowMillis, TimeZone timeZone) {
        return nextTriggerMillis(nowMillis, timeZone, 0L);
    }

    public long nextTriggerMillis(long nowMillis, TimeZone timeZone, long jitterSeed) {
        if (!enabled) {
            return Long.MAX_VALUE;
        }
        long next = Long.MAX_VALUE;
        for (DailyTime value : times) {
            if (value.isEnabled()) {
                next = Math.min(next, JitteredOccurrencePolicy.nextOccurrence(
                        value.getMinuteOfDay(),
                        nowMillis,
                        timeZone,
                        jitterEnabled,
                        jitterMinutes,
                        jitterSeed
                ).getTriggerAtMillis());
            }
        }
        return next;
    }
}
