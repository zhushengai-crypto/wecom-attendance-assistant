package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class DeterministicJitterPolicyTest {
    @Test
    public void disabledJitterAlwaysUsesBaseTime() {
        assertEquals(0, DeterministicJitterPolicy.offsetMinutes(
                Long.MIN_VALUE, 2026194, 18 * 60 + 5, false, 5));
    }

    @Test
    public void sameSeedDateAndSlotIsStable() {
        int expected = DeterministicJitterPolicy.offsetMinutes(
                987654321L, 2026194, 18 * 60 + 5, true, 5);
        for (int index = 0; index < 100; index++) {
            assertEquals(expected, DeterministicJitterPolicy.offsetMinutes(
                    987654321L, 2026194, 18 * 60 + 5, true, 5));
        }
    }

    @Test
    public void offsetsStayInsideInclusiveRangeEvenForExtremeSeeds() {
        long[] seeds = {Long.MIN_VALUE, -1L, 0L, 1L, Long.MAX_VALUE};
        for (long seed : seeds) {
            for (int date = 2026001; date <= 2026365; date++) {
                int offset = DeterministicJitterPolicy.offsetMinutes(
                        seed, date, 18 * 60 + 5, true, 30);
                assertTrue(offset >= -30 && offset <= 30);
            }
        }
    }

    @Test
    public void dateAndSlotParticipateInRandomKey() {
        Set<Integer> monthOffsets = new HashSet<>();
        Set<Integer> slotOffsets = new HashSet<>();
        for (int day = 194; day < 225; day++) {
            monthOffsets.add(DeterministicJitterPolicy.offsetMinutes(
                    42L, 2026000 + day, 18 * 60 + 5, true, 5));
        }
        for (int slot : new int[]{8 * 60, 12 * 60, 13 * 60 + 30, 18 * 60 + 5}) {
            slotOffsets.add(DeterministicJitterPolicy.offsetMinutes(
                    42L, 2026194, slot, true, 5));
        }
        assertTrue(monthOffsets.size() > 1);
        assertTrue(slotOffsets.size() > 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void excessiveRangeIsRejected() {
        DeterministicJitterPolicy.offsetMinutes(
                1L, 2026194, 18 * 60 + 5, true, DailySchedule.MAX_JITTER_MINUTES + 1);
    }

    @Test
    public void inclusiveEndpointsAreReachableAtMinimumAndMaximumRange() {
        assertEndpointReachable(1, -1);
        assertEndpointReachable(1, 1);
        assertEndpointReachable(30, -30);
        assertEndpointReachable(30, 30);
    }

    @Test(expected = IllegalArgumentException.class)
    public void zeroRangeIsRejectedWhenJitterIsEnabled() {
        DeterministicJitterPolicy.offsetMinutes(1L, 2026194, 1085, true, 0);
    }

    private void assertEndpointReachable(int radius, int wanted) {
        for (long seed = 0; seed < 1_000_000L; seed++) {
            if (DeterministicJitterPolicy.offsetMinutes(
                    seed, 2026194, 1085, true, radius) == wanted) {
                return;
            }
        }
        throw new AssertionError("endpoint not reachable: " + wanted);
    }
}
