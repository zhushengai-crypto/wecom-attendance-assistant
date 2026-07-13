package cn.daoer.attendanceassistant.automation;

public final class AttendanceResultPolicy {
    private static final String[] SUCCESS_TEXTS = {
            "打卡成功",
            "今日已打卡",
            "打卡完成",
            "已打卡",
            "今日打卡已完成",
            "今日打卡已完成，好好休息",
            "上班·正常",
            "下班·正常",
            "上班自动打卡·正常",
            "下班自动打卡·正常",
            "上班正常",
            "下班正常",
            "上班 正常",
            "下班 正常"
    };

    private AttendanceResultPolicy() {
    }

    public static String[] successTexts() {
        return SUCCESS_TEXTS.clone();
    }

    public static boolean isSuccessLabel(String value) {
        String text = value == null ? "" : value.trim();
        for (String candidate : SUCCESS_TEXTS) {
            if (text.equals(candidate) || text.contains(candidate)) {
                return true;
            }
        }
        return false;
    }
}
