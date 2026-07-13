package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

public class ScheduleSpacingPolicyTest {
    @Test
    public void adjacentTimesUnderThreeMinutesAreRejected() {
        assertFalse(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(8, 0, true)), 8 * 60 + 2, null));
        assertTrue(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(8, 0, true)), 8 * 60 + 3, null));
    }

    @Test
    public void spacingWrapsAcrossMidnight() {
        assertFalse(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(23, 59, true)), 1, null));
        assertTrue(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(23, 59, true)), 2, null));
    }

    @Test
    public void editingExcludesOriginalSlot() {
        int original = 8 * 60;
        assertTrue(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(8, 0, true)), original, original));
    }

    @Test
    public void jitterWindowsRequireTwiceRadiusPlusAutomationGap() {
        assertTrue(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(8, 0, true)),
                8 * 60 + 23, true, null, true, 10));
        assertFalse(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(8, 0, true)),
                8 * 60 + 22, true, null, true, 10));
    }

    @Test
    public void jitterSpacingUsesCircularMidnightDistance() {
        assertTrue(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(23, 55, true)),
                18, true, null, true, 10));
        assertFalse(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(23, 55, true)),
                17, true, null, true, 10));
    }

    @Test
    public void disabledItemsDoNotReserveRandomWindow() {
        assertTrue(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(8, 0, false)),
                8 * 60 + 1, true, null, true, 10));
        assertTrue(ScheduleSpacingPolicy.isAllowed(
                Arrays.asList(DailyTime.of(8, 0, true)),
                8 * 60 + 1, false, null, true, 10));
    }

    @Test
    public void wholeScheduleValidationHandlesManyTimesAndDisabledItems() {
        DailySchedule valid = new DailySchedule(true, Arrays.asList(
                DailyTime.of(8, 0, true),
                DailyTime.of(12, 0, true),
                DailyTime.of(13, 30, false),
                DailyTime.of(18, 0, true),
                DailyTime.of(21, 0, true)
        ), true, 10);
        assertTrue(ScheduleSpacingPolicy.isScheduleAllowed(valid));

        DailySchedule invalid = valid.add(DailyTime.of(8, 22, true));
        assertFalse(ScheduleSpacingPolicy.isScheduleAllowed(invalid));
    }
}
