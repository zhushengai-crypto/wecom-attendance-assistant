package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class ScheduleCodecTest {
    @Test
    public void encodingIsSortedAndRoundTripsEnabledState() {
        List<DailyTime> values = Arrays.asList(
                DailyTime.of(18, 0, true),
                DailyTime.of(8, 10, true),
                DailyTime.of(12, 0, false)
        );
        String encoded = ScheduleCodec.encode(values);
        assertEquals("490:1;720:0;1080:1", encoded);
        List<DailyTime> decoded = ScheduleCodec.decode(encoded);
        assertEquals(3, decoded.size());
        assertTrue(decoded.get(0).isEnabled());
        assertFalse(decoded.get(1).isEnabled());
    }

    @Test
    public void emptyListRoundTripsWithoutInventingLegacyTime() {
        assertEquals("", ScheduleCodec.encode(Collections.emptyList()));
        assertTrue(ScheduleCodec.decode("").isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void malformedTokenFailsWholeDecode() {
        ScheduleCodec.decode("480:1;bad;1080:1");
    }

    @Test(expected = IllegalArgumentException.class)
    public void outOfRangeMinuteFailsWholeDecode() {
        ScheduleCodec.decode("1440:1");
    }
}
