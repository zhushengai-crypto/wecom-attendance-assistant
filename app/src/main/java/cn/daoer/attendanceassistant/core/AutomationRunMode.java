package cn.daoer.attendanceassistant.core;

public final class AutomationRunMode {
    public static final String TEST = "TEST";
    public static final String SCHEDULED = "SCHEDULED";

    private AutomationRunMode() {
    }

    public static String normalize(String value) {
        return TEST.equals(value) ? TEST : SCHEDULED;
    }
}
