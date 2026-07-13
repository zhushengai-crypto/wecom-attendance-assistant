package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OccurrenceTokenPolicyTest {
    @Test
    public void sameBaseAndNominalDayIsStoredOnlyOnce() {
        String stored = OccurrenceTokenPolicy.add("", 1085, 2026194, 64);
        assertTrue(OccurrenceTokenPolicy.contains(stored, 1085, 2026194));
        assertEquals(stored, OccurrenceTokenPolicy.add(stored, 1085, 2026194, 64));
    }

    @Test
    public void differentBaseOrNominalDayRemainsIndependent() {
        String stored = OccurrenceTokenPolicy.add("", 1085, 2026194, 64);
        stored = OccurrenceTokenPolicy.add(stored, 480, 2026194, 64);
        stored = OccurrenceTokenPolicy.add(stored, 1085, 2026195, 64);
        assertTrue(OccurrenceTokenPolicy.contains(stored, 1085, 2026194));
        assertTrue(OccurrenceTokenPolicy.contains(stored, 480, 2026194));
        assertTrue(OccurrenceTokenPolicy.contains(stored, 1085, 2026195));
        assertFalse(OccurrenceTokenPolicy.contains(stored, 480, 2026195));
    }

    @Test
    public void boundedHistoryKeepsNewestTokens() {
        String stored = "";
        for (int day = 1; day <= 65; day++) {
            stored = OccurrenceTokenPolicy.add(stored, 1085, 2026000 + day, 64);
        }
        assertTrue(OccurrenceTokenPolicy.contains(stored, 1085, 2026065));
        assertFalse(OccurrenceTokenPolicy.contains(stored, 1085, 2026001));
        assertEquals(64, stored.split(";").length);
    }

    @Test
    public void nominalIdentitySurvivesActualMidnightCrossing() {
        String stored = OccurrenceTokenPolicy.add("", 5, 2026195, 64);
        assertTrue(OccurrenceTokenPolicy.contains(stored, 5, 2026195));
        assertFalse(OccurrenceTokenPolicy.contains(stored, 5, 2026194));
    }
}
