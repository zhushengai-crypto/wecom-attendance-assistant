package cn.daoer.attendanceassistant.automation;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AttendanceResultPolicyTest {
    @Test
    public void manualSuccessScreenLabelsAreAccepted() {
        assertTrue(AttendanceResultPolicy.isSuccessLabel("下班·正常"));
        assertTrue(AttendanceResultPolicy.isSuccessLabel("上班·正常"));
        assertTrue(AttendanceResultPolicy.isSuccessLabel("本次下班正常"));
        assertTrue(AttendanceResultPolicy.isSuccessLabel("今日打卡已完成，好好休息"));
        assertTrue(AttendanceResultPolicy.isSuccessLabel("上班自动打卡·正常"));
    }

    @Test
    public void ReadyAndPunchLabelsAreNotSuccess() {
        assertFalse(AttendanceResultPolicy.isSuccessLabel("你已在打卡范围内"));
        assertFalse(AttendanceResultPolicy.isSuccessLabel("上班打卡 07:58"));
    }
}
