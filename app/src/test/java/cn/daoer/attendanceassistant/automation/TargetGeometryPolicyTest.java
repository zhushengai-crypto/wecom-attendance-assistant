package cn.daoer.attendanceassistant.automation;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TargetGeometryPolicyTest {
    @Test
    public void centralPunchButtonIsAllowed() {
        assertTrue(TargetGeometryPolicy.isSafePunchCenter(360, 700, 0, 0, 720, 1280));
    }

    @Test
    public void topAttendanceTabIsRejected() {
        assertFalse(TargetGeometryPolicy.isSafePunchCenter(360, 120, 0, 0, 720, 1280));
    }

    @Test
    public void offscreenCoordinateIsRejected() {
        assertFalse(TargetGeometryPolicy.isSafePunchCenter(900, 700, 0, 0, 720, 1280));
    }
}
