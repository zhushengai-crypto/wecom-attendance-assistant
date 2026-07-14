package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.Test;

public class ScheduleFingerprintPolicyTest {
    @Test
    public void restDatesAreOrderIndependentButChangeOldAlarmFingerprint() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(8, 0, true),
                DailyTime.of(18, 5, true)
        ), true, 5);
        Set<Integer> firstOrder = new LinkedHashSet<>(Arrays.asList(2026195, 2026200));
        Set<Integer> secondOrder = new LinkedHashSet<>(Arrays.asList(2026200, 2026195));

        long withRest = ScheduleFingerprintPolicy.fingerprint(
                schedule, 99L, 12L, firstOrder);
        assertEquals(withRest, ScheduleFingerprintPolicy.fingerprint(
                schedule, 99L, 12L, secondOrder));
        assertNotEquals(withRest, ScheduleFingerprintPolicy.fingerprint(
                schedule, 99L, 12L, new LinkedHashSet<>()));
        assertNotEquals(withRest, ScheduleFingerprintPolicy.fingerprint(
                schedule, 99L, 13L, firstOrder));
    }
}
