package cn.daoer.attendanceassistant.core;

import java.util.Calendar;
import java.util.TimeZone;

/** Calendar-based next-day calculation that remains correct across DST and timezone changes. */
public final class NextOccurrencePolicy {
    private NextOccurrencePolicy() {
    }

    public static long nextTriggerMillis(int minuteOfDay, long nowMillis, TimeZone timeZone) {
        if (minuteOfDay < 0 || minuteOfDay >= DailyTime.MINUTES_PER_DAY) {
            throw new IllegalArgumentException("minuteOfDay out of range: " + minuteOfDay);
        }
        TimeZone zone = timeZone == null ? TimeZone.getDefault() : timeZone;
        Calendar localDate = Calendar.getInstance(zone);
        localDate.setTimeInMillis(nowMillis);
        // Build each candidate again from its local date. This prevents a DST
        // gap normalization (02:30 -> 03:30) from drifting the following day.
        for (int dayOffset = 0; dayOffset <= 2; dayOffset++) {
            Calendar date = (Calendar) localDate.clone();
            date.set(Calendar.HOUR_OF_DAY, 12);
            date.set(Calendar.MINUTE, 0);
            date.set(Calendar.SECOND, 0);
            date.set(Calendar.MILLISECOND, 0);
            date.add(Calendar.DAY_OF_YEAR, dayOffset);

            Calendar candidate = Calendar.getInstance(zone);
            candidate.clear();
            candidate.set(
                    date.get(Calendar.YEAR),
                    date.get(Calendar.MONTH),
                    date.get(Calendar.DAY_OF_MONTH),
                    minuteOfDay / 60,
                    minuteOfDay % 60,
                    0
            );
            if (candidate.getTimeInMillis() > nowMillis) {
                return candidate.getTimeInMillis();
            }
        }
        throw new IllegalStateException("unable to compute next daily occurrence");
    }
}
