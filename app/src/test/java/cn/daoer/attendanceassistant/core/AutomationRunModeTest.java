package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

public class AutomationRunModeTest {
    @Test
    public void testAndScheduledModesAreDistinct() {
        assertNotEquals(AutomationRunMode.TEST, AutomationRunMode.SCHEDULED);
        assertNotEquals(AppConfig.ACTION_RUN_TEST, AppConfig.ACTION_RUN_ASSIST);
    }

    @Test
    public void explicitTestModeIsPreserved() {
        assertEquals(AutomationRunMode.TEST, AutomationRunMode.normalize(AutomationRunMode.TEST));
    }

    @Test
    public void missingModeNeverBecomesTest() {
        assertEquals(AutomationRunMode.SCHEDULED, AutomationRunMode.normalize(null));
    }
}
