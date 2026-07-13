package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

import org.junit.Test;

public class SchedulePlanPolicyTest {
    private static final TimeZone SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");

    @Test
    public void consumedAnchorKeepsLaterCollisionDelayAfterReschedule() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(8, 0, true),
                DailyTime.of(8, 1, true)
        ));
        Set<String> consumed = new HashSet<>();
        SchedulePlanPolicy.ConsumptionLookup lookup = (base, date) ->
                consumed.contains(base + "@" + date);

        List<JitteredOccurrence> initial = SchedulePlanPolicy.upcoming(
                schedule, 1L, time(SHANGHAI, 2026, Calendar.JULY, 13, 7, 59, 0),
                SHANGHAI, lookup);
        assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 13, 8, 0, 0),
                find(initial, 8 * 60).getTriggerAtMillis());
        assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 13, 8, 3, 0),
                find(initial, 8 * 60 + 1).getTriggerAtMillis());

        consumed.add((8 * 60) + "@2026194");
        for (int second : new int[]{30, 90}) {
            List<JitteredOccurrence> replanned = SchedulePlanPolicy.upcoming(
                    schedule, 1L,
                    time(SHANGHAI, 2026, Calendar.JULY, 13, 8, 0, second),
                    SHANGHAI, lookup);
            JitteredOccurrence later = find(replanned, 8 * 60 + 1);
            assertEquals(2026194, later.getNominalDateKey());
            assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 13, 8, 3, 0),
                    later.getTriggerAtMillis());
        }
    }

    @Test
    public void dstDelayedOccurrenceSurvivesReplanAfterRawTime() {
        TimeZone newYork = TimeZone.getTimeZone("America/New_York");
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(2, 30, true),
                DailyTime.of(3, 30, true)
        ));
        long now = time(newYork, 2026, Calendar.MARCH, 8, 3, 31, 0);
        List<JitteredOccurrence> planned = SchedulePlanPolicy.upcoming(
                schedule, 1L, now, newYork, (base, date) -> false);
        JitteredOccurrence later = find(planned, 3 * 60 + 30);
        assertEquals(2026067, later.getNominalDateKey());
        assertEquals(time(newYork, 2026, Calendar.MARCH, 8, 3, 33, 0),
                later.getTriggerAtMillis());
        assertEquals(3, later.getSafetyDelayMinutes());
    }

    private JitteredOccurrence find(List<JitteredOccurrence> values, int baseMinute) {
        for (JitteredOccurrence value : values) {
            if (value.getBaseMinuteOfDay() == baseMinute) {
                return value;
            }
        }
        assertNotNull("missing base minute " + baseMinute, null);
        return null;
    }

    private long time(
            TimeZone zone,
            int year,
            int month,
            int day,
            int hour,
            int minute,
            int second
    ) {
        Calendar value = Calendar.getInstance(zone);
        value.clear();
        value.set(year, month, day, hour, minute, second);
        return value.getTimeInMillis();
    }
}
