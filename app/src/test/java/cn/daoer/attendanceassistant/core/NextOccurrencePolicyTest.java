package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Calendar;
import java.util.TimeZone;

import org.junit.Test;

public class NextOccurrencePolicyTest {
    private static final TimeZone SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");

    @Test
    public void futureTimeUsesToday() {
        long now = time(2026, Calendar.JULY, 13, 7, 0, 0);
        long expected = time(2026, Calendar.JULY, 13, 8, 10, 0);
        assertEquals(expected, NextOccurrencePolicy.nextTriggerMillis(8 * 60 + 10, now, SHANGHAI));
    }

    @Test
    public void equalOrPastMinuteRollsToTomorrow() {
        long equal = time(2026, Calendar.JULY, 13, 8, 10, 0);
        long expected = time(2026, Calendar.JULY, 14, 8, 10, 0);
        assertEquals(expected, NextOccurrencePolicy.nextTriggerMillis(8 * 60 + 10, equal, SHANGHAI));

        long after = time(2026, Calendar.JULY, 13, 8, 10, 30);
        assertEquals(expected, NextOccurrencePolicy.nextTriggerMillis(8 * 60 + 10, after, SHANGHAI));
    }

    @Test
    public void scheduleChoosesNearestOfFourDailyTimes() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(8, 10, true),
                DailyTime.of(12, 0, true),
                DailyTime.of(13, 30, true),
                DailyTime.of(18, 0, true)
        ));
        long now = time(2026, Calendar.JULY, 13, 12, 5, 0);
        assertEquals(time(2026, Calendar.JULY, 13, 13, 30, 0),
                schedule.nextTriggerMillis(now, SHANGHAI));
    }

    @Test
    public void dstGapDoesNotShiftFollowingNormalDay() {
        TimeZone newYork = TimeZone.getTimeZone("America/New_York");
        Calendar now = Calendar.getInstance(newYork);
        now.clear();
        now.set(2026, Calendar.MARCH, 8, 4, 0, 0);
        Calendar expected = Calendar.getInstance(newYork);
        expected.clear();
        expected.set(2026, Calendar.MARCH, 9, 2, 30, 0);
        assertEquals(expected.getTimeInMillis(), NextOccurrencePolicy.nextTriggerMillis(
                2 * 60 + 30, now.getTimeInMillis(), newYork));
    }

    private long time(int year, int month, int day, int hour, int minute, int second) {
        Calendar value = Calendar.getInstance(SHANGHAI);
        value.clear();
        value.set(year, month, day, hour, minute, second);
        return value.getTimeInMillis();
    }
}
