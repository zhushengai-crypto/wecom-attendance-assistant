package cn.daoer.attendanceassistant.automation;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AttendanceTargetPolicyTest {
    @Test
    public void ordinaryPunchButtonsAreAllowed() {
        assertTrue(AttendanceTargetPolicy.isNormalPunchLabel("上班打卡"));
        assertTrue(AttendanceTargetPolicy.isNormalPunchLabel("下班打卡 08:31"));
        assertTrue(AttendanceTargetPolicy.isNormalPunchLabel("下班打卡08:31"));
        assertTrue(AttendanceTargetPolicy.isNormalPunchLabel("更新打卡\n09:15"));
    }

    @Test
    public void tabsAndOutsidePunchAreRejected() {
        assertFalse(AttendanceTargetPolicy.isNormalPunchLabel("上下班打卡"));
        assertFalse(AttendanceTargetPolicy.isNormalPunchLabel("外出打卡"));
        assertFalse(AttendanceTargetPolicy.isNormalPunchLabel("外出打卡 08:31"));
        assertFalse(AttendanceTargetPolicy.isNormalPunchLabel("考勤打卡"));
    }
}
