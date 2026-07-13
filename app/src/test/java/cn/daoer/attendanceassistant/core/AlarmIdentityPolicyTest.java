package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class AlarmIdentityPolicyTest {
    @Test
    public void everyMinuteHasAStableCollisionFreeRequestCode() {
        Set<Integer> values = new HashSet<>();
        for (int minute = 0; minute < DailyTime.MINUTES_PER_DAY; minute++) {
            assertTrue(values.add(AlarmIdentityPolicy.requestCode(minute)));
            assertEquals(AlarmIdentityPolicy.requestCode(minute),
                    AlarmIdentityPolicy.requestCode(minute));
        }
        assertEquals(DailyTime.MINUTES_PER_DAY, values.size());
    }

    @Test
    public void legacySingletonIdentityIsSeparate() {
        assertTrue(AlarmIdentityPolicy.LEGACY_REQUEST_CODE
                != AlarmIdentityPolicy.requestCode(0));
    }
}
