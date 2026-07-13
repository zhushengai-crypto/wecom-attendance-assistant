package cn.daoer.attendanceassistant.core;

/** Stable alarm identity: one collision-free PendingIntent per minute of the day. */
public final class AlarmIdentityPolicy {
    public static final int LEGACY_REQUEST_CODE = 2201;
    private static final int REQUEST_CODE_BASE = 4000;

    private AlarmIdentityPolicy() {
    }

    public static int requestCode(int minuteOfDay) {
        if (minuteOfDay < 0 || minuteOfDay >= DailyTime.MINUTES_PER_DAY) {
            throw new IllegalArgumentException("minuteOfDay out of range: " + minuteOfDay);
        }
        return REQUEST_CODE_BASE + minuteOfDay;
    }

    public static String action(int minuteOfDay) {
        return AppConfig.ACTION_RUN_ASSIST + ".daily." + minuteOfDay;
    }
}
