package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SchedulePersistencePolicyTest {
    @Test
    public void schemaTwoSnapshotPreservesTimesAndDefaultsJitterOff() {
        DailySchedule schedule = SchedulePersistencePolicy.restore(
                true, "480:1;720:0;1085:1", true, null);
        assertTrue(schedule.isEnabled());
        assertEquals(3, schedule.getTimes().size());
        assertTrue(schedule.find(480).isEnabled());
        assertFalse(schedule.find(720).isEnabled());
        assertFalse(schedule.isJitterEnabled());
        assertEquals(DailySchedule.DEFAULT_JITTER_MINUTES, schedule.getJitterMinutes());
    }

    @Test
    public void invalidJitterOnlyDisablesJitterAndKeepsSchedule() {
        DailySchedule schedule = SchedulePersistencePolicy.restore(
                true, "480:1;1085:1", true, 999);
        assertTrue(schedule.isEnabled());
        assertEquals(2, schedule.getTimes().size());
        assertFalse(schedule.isJitterEnabled());
    }

    @Test
    public void schemaMarkerMakesEmptyV2AuthoritativeOverLegacy() {
        assertFalse(SchedulePersistencePolicy.shouldMigrateLegacy(true, false));
        DailySchedule schedule = SchedulePersistencePolicy.restore(
                false, "", false, null);
        assertTrue(schedule.getTimes().isEmpty());
    }

    @Test
    public void missingSchemaUsesLegacyMigration() {
        assertTrue(SchedulePersistencePolicy.shouldMigrateLegacy(false, false));
    }

    @Test
    public void missingModernPrefsAfterPriorMigrationFailsClosed() {
        assertFalse(SchedulePersistencePolicy.shouldMigrateLegacy(false, true));
    }

    @Test
    public void validV3JitterRestoresEnabledAndExactRange() {
        DailySchedule enabled = SchedulePersistencePolicy.restore(
                true, "480:1;1085:1", true, 10);
        assertTrue(enabled.isJitterEnabled());
        assertEquals(10, enabled.getJitterMinutes());

        DailySchedule disabled = SchedulePersistencePolicy.restore(
                true, "480:1;1085:1", false, 10);
        assertFalse(disabled.isJitterEnabled());
        assertEquals(10, disabled.getJitterMinutes());
    }
}
