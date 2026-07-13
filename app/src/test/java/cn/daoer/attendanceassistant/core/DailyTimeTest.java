package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DailyTimeTest {
    @Test
    public void boundariesAndFormattingAreStable() {
        DailyTime first = DailyTime.of(0, 0, true);
        DailyTime last = DailyTime.of(23, 59, false);
        assertEquals(0, first.getMinuteOfDay());
        assertEquals("00:00", first.format());
        assertEquals(1439, last.getMinuteOfDay());
        assertEquals("23:59", last.format());
        assertTrue(first.isEnabled());
        assertFalse(last.isEnabled());
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidHourIsRejected() {
        DailyTime.of(24, 0, true);
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeMinuteOfDayIsRejected() {
        new DailyTime(-1, true);
    }
}
