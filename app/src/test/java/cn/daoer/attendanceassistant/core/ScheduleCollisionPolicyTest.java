package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import org.junit.Test;

public class ScheduleCollisionPolicyTest {
    @Test
    public void normalSeparatedOccurrencesRemainUnchanged() {
        JitteredOccurrence first = new JitteredOccurrence(2026194, 480, 0, 1_000_000L);
        JitteredOccurrence second = new JitteredOccurrence(2026194, 720, 0, 2_000_000L);
        List<JitteredOccurrence> resolved = ScheduleCollisionPolicy.resolve(
                Arrays.asList(second, first));
        assertEquals(first.getTriggerAtMillis(), resolved.get(0).getTriggerAtMillis());
        assertEquals(second.getTriggerAtMillis(), resolved.get(1).getTriggerAtMillis());
        assertEquals(0, resolved.get(1).getSafetyDelayMinutes());
    }

    @Test
    public void simultaneousConcreteAlarmsReceiveDeterministicThreeMinuteGap() {
        long trigger = 1_000_000L;
        JitteredOccurrence earlierBase = new JitteredOccurrence(
                2026194, 150, 0, trigger);
        JitteredOccurrence laterBase = new JitteredOccurrence(
                2026194, 210, 0, trigger);
        List<JitteredOccurrence> resolved = ScheduleCollisionPolicy.resolve(
                Arrays.asList(laterBase, earlierBase));
        assertEquals(150, resolved.get(0).getBaseMinuteOfDay());
        assertEquals(trigger, resolved.get(0).getTriggerAtMillis());
        assertEquals(trigger + 3 * 60_000L, resolved.get(1).getTriggerAtMillis());
        assertEquals(3, resolved.get(1).getSafetyDelayMinutes());
    }

    @Test
    public void springDstNormalizationCannotLeaveTwoAlarmsAtSameInstant() {
        TimeZone newYork = TimeZone.getTimeZone("America/New_York");
        JitteredOccurrence gapSlot = JitteredOccurrencePolicy.occurrenceForNominalDate(
                2 * 60 + 30, 2026067, newYork, false, 5, 1L);
        JitteredOccurrence normalSlot = JitteredOccurrencePolicy.occurrenceForNominalDate(
                3 * 60 + 30, 2026067, newYork, false, 5, 1L);
        assertEquals(gapSlot.getTriggerAtMillis(), normalSlot.getTriggerAtMillis());

        List<JitteredOccurrence> resolved = ScheduleCollisionPolicy.resolve(
                Arrays.asList(gapSlot, normalSlot));
        assertTrue(resolved.get(1).getTriggerAtMillis()
                - resolved.get(0).getTriggerAtMillis()
                >= ScheduleSpacingPolicy.MINIMUM_SPACING_MINUTES * 60_000L);
    }

    @Test
    public void chainedCollisionsRemainSeparated() {
        long trigger = time(2026, Calendar.JULY, 13, 8, 0);
        List<JitteredOccurrence> resolved = ScheduleCollisionPolicy.resolve(Arrays.asList(
                new JitteredOccurrence(2026194, 480, 0, trigger),
                new JitteredOccurrence(2026194, 500, 0, trigger + 60_000L),
                new JitteredOccurrence(2026194, 520, 0, trigger + 2 * 60_000L)
        ));
        assertEquals(trigger + 3 * 60_000L, resolved.get(1).getTriggerAtMillis());
        assertEquals(trigger + 6 * 60_000L, resolved.get(2).getTriggerAtMillis());
        assertEquals(4, resolved.get(2).getSafetyDelayMinutes());
    }

    private long time(int year, int month, int day, int hour, int minute) {
        Calendar value = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        value.clear();
        value.set(year, month, day, hour, minute, 0);
        return value.getTimeInMillis();
    }
}
