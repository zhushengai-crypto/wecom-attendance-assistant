package cn.daoer.attendanceassistant.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Adds the smallest deterministic delay needed to keep concrete alarms apart. */
public final class ScheduleCollisionPolicy {
    private ScheduleCollisionPolicy() {
    }

    public static List<JitteredOccurrence> resolve(List<JitteredOccurrence> rawOccurrences) {
        List<JitteredOccurrence> sorted = new ArrayList<>();
        if (rawOccurrences != null) {
            sorted.addAll(rawOccurrences);
        }
        Collections.sort(sorted, new Comparator<JitteredOccurrence>() {
            @Override
            public int compare(JitteredOccurrence left, JitteredOccurrence right) {
                int time = Long.compare(left.getTriggerAtMillis(), right.getTriggerAtMillis());
                if (time != 0) {
                    return time;
                }
                int base = Integer.compare(
                        left.getBaseMinuteOfDay(), right.getBaseMinuteOfDay());
                return base != 0
                        ? base
                        : Integer.compare(left.getNominalDateKey(), right.getNominalDateKey());
            }
        });

        List<JitteredOccurrence> result = new ArrayList<>();
        long previousTrigger = Long.MIN_VALUE;
        long minimumGap = ScheduleSpacingPolicy.MINIMUM_SPACING_MINUTES * 60_000L;
        for (JitteredOccurrence raw : sorted) {
            long trigger = raw.getTriggerAtMillis();
            if (previousTrigger != Long.MIN_VALUE && trigger - previousTrigger < minimumGap) {
                trigger = previousTrigger + minimumGap;
            }
            long delayMillis = trigger - raw.getTriggerAtMillis();
            int delayMinutes = (int) ((delayMillis + 59_999L) / 60_000L);
            result.add(new JitteredOccurrence(
                    raw.getNominalDateKey(),
                    raw.getBaseMinuteOfDay(),
                    raw.getOffsetMinutes(),
                    trigger,
                    delayMinutes
            ));
            previousTrigger = trigger;
        }
        return result;
    }
}
