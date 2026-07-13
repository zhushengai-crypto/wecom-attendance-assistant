package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class DailyScheduleTest {
    @Test
    public void valuesAreSortedAndDefensivelyCopied() {
        List<DailyTime> input = new ArrayList<>(Arrays.asList(
                DailyTime.of(18, 0, true),
                DailyTime.of(8, 10, true),
                DailyTime.of(12, 0, false)
        ));
        DailySchedule schedule = new DailySchedule(true, input);
        input.clear();
        assertEquals("08:10", schedule.getTimes().get(0).format());
        assertEquals("12:00", schedule.getTimes().get(1).format());
        assertEquals("18:00", schedule.getTimes().get(2).format());
        assertEquals(2, schedule.activeCount());
    }

    @Test(expected = IllegalArgumentException.class)
    public void duplicateTimeIsRejected() {
        new DailySchedule(true, Arrays.asList(
                DailyTime.of(8, 10, true),
                DailyTime.of(8, 10, false)
        ));
    }

    @Test
    public void addEditToggleAndRemovePreserveOtherTimes() {
        DailySchedule schedule = DailySchedule.empty()
                .withJitter(true, 10)
                .add(DailyTime.of(8, 10, true))
                .add(DailyTime.of(18, 0, true))
                .withEnabled(true);
        assertEquals(2, schedule.activeCount());

        schedule = schedule.replace(8 * 60 + 10, DailyTime.of(8, 30, false));
        assertNull(schedule.find(8 * 60 + 10));
        assertNotNull(schedule.find(8 * 60 + 30));
        assertEquals(1, schedule.activeCount());
        assertTrue(schedule.isJitterEnabled());
        assertEquals(10, schedule.getJitterMinutes());

        schedule = schedule.remove(18 * 60);
        assertEquals(1, schedule.getTimes().size());
        assertTrue(schedule.isEnabled());
        schedule = schedule.remove(8 * 60 + 30);
        assertFalse(schedule.isEnabled());
        assertTrue(schedule.isJitterEnabled());
        assertEquals(10, schedule.getJitterMinutes());
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidJitterRangeIsRejected() {
        DailySchedule.empty().withJitter(true, DailySchedule.MAX_JITTER_MINUTES + 1);
    }
}
