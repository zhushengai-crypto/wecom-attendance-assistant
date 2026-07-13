package cn.daoer.attendanceassistant.automation;

/** Pure text policy separating normal punch buttons from attendance tabs. */
public final class AttendanceTargetPolicy {
    private static final String[] NORMAL_PUNCH_PREFIXES = {
            "上班打卡",
            "下班打卡",
            "更新打卡"
    };

    private AttendanceTargetPolicy() {
    }

    public static boolean isNormalPunchLabel(String value) {
        String text = value == null ? "" : value.trim().replaceAll("\\s+", "");
        for (String prefix : NORMAL_PUNCH_PREFIXES) {
            if (text.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
