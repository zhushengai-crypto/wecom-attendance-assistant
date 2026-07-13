package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import java.util.Arrays;

import org.junit.Test;

public class ScheduleMigrationPolicyTest {
    @Test
    public void validLegacySingletonMigratesExactlyOnceAsOneTime() {
        DailySchedule schedule = ScheduleMigrationPolicy.fromLegacy(
                true, true, 8, 10);
        assertEquals(1, schedule.getTimes().size());
        assertEquals("08:10", schedule.getTimes().get(0).format());
        assertEquals(1, schedule.activeCount());
    }

    @Test
    public void absentOrInvalidLegacyDataFailsSafeDisabled() {
        assertFalse(ScheduleMigrationPolicy.fromLegacy(false, true, 8, 10).isEnabled());
        assertFalse(ScheduleMigrationPolicy.fromLegacy(true, true, 25, 10).isEnabled());
    }

    @Test
    public void downgradeChoosesFirstEnabledItemNotFirstListItem() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(8, 0, false),
                DailyTime.of(9, 0, true)
        ));
        assertEquals("09:00", ScheduleMigrationPolicy
                .firstIndividuallyEnabledTime(schedule).format());
        assertNull(ScheduleMigrationPolicy.firstIndividuallyEnabledTime(
                new DailySchedule(true, Arrays.asList(DailyTime.of(8, 0, false)))));
    }
}
