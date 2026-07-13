package cn.daoer.attendanceassistant.core;

import android.content.Context;
import android.content.SharedPreferences;

public final class AppConfig {
    public static final String DEFAULT_TARGET_PACKAGE = "com.tencent.wework";
    public static final String ACTION_RUN_ASSIST = "cn.daoer.attendanceassistant.action.RUN_ASSIST";
    public static final String ACTION_RUN_TEST = "cn.daoer.attendanceassistant.action.RUN_TEST";
    public static final String ACTION_RESCHEDULE = "cn.daoer.attendanceassistant.action.RESCHEDULE";
    public static final String EXTRA_RUN_MODE = "run_mode";
    public static final String EXTRA_REQUEST_ID = "request_id";
    public static final String EXTRA_MINUTE_OF_DAY = "minute_of_day";
    public static final String EXTRA_NOMINAL_DATE_KEY = "nominal_date_key";
    public static final String EXTRA_JITTER_OFFSET_MINUTES = "jitter_offset_minutes";
    public static final String EXTRA_EFFECTIVE_TRIGGER_AT = "effective_trigger_at";
    public static final String EXTRA_SAFETY_DELAY_MINUTES = "safety_delay_minutes";
    public static final String EXTRA_SCHEDULE_FINGERPRINT = "schedule_fingerprint";
    public static final String CHANNEL_STATUS = "attendance_status";
    public static final int NOTIFICATION_STATUS_ID = 1001;

    private static final String PREFS = "automation_session";
    private static final String KEY_ACTIVE = "active";
    private static final String KEY_RUN_ID = "run_id";
    private static final String KEY_STARTED_AT = "started_at";
    private static final String KEY_RUN_MODE = "run_mode";
    private static final String KEY_REQUEST_ID = "request_id";
    private static final String KEY_STAGE = "stage";

    public static long startAutomation(Context context, String runMode, long requestId) {
        long runId = System.currentTimeMillis();
        preferences(context).edit()
                .putBoolean(KEY_ACTIVE, true)
                .putLong(KEY_RUN_ID, runId)
                .putLong(KEY_STARTED_AT, runId)
                .putString(KEY_RUN_MODE, AutomationRunMode.normalize(runMode))
                .putLong(KEY_REQUEST_ID, requestId)
                .putString(KEY_STAGE, "SESSION_STARTED")
                .commit();
        return runId;
    }

    public static boolean isAutomationInProgress(Context context) {
        return preferences(context).getBoolean(KEY_ACTIVE, false);
    }

    public static boolean isRunActive(Context context, long expectedRunId) {
        SharedPreferences prefs = preferences(context);
        return prefs.getBoolean(KEY_ACTIVE, false)
                && prefs.getLong(KEY_RUN_ID, 0L) == expectedRunId;
    }

    public static long getRunId(Context context) {
        return preferences(context).getLong(KEY_RUN_ID, 0L);
    }

    public static long getRunStartedAt(Context context) {
        return preferences(context).getLong(KEY_STARTED_AT, 0L);
    }

    public static String getRunMode(Context context) {
        return AutomationRunMode.normalize(preferences(context)
                .getString(KEY_RUN_MODE, AutomationRunMode.SCHEDULED));
    }

    public static long getRequestId(Context context) {
        return preferences(context).getLong(KEY_REQUEST_ID, 0L);
    }

    public static boolean setStage(Context context, String stage) {
        return preferences(context).edit().putString(KEY_STAGE, stage).commit();
    }

    public static String getStage(Context context) {
        return preferences(context).getString(KEY_STAGE, "IDLE");
    }

    public static boolean stopAutomation(Context context) {
        return preferences(context).edit().putBoolean(KEY_ACTIVE, false).commit();
    }

    public static boolean stopAutomation(Context context, long expectedRunId) {
        SharedPreferences prefs = preferences(context);
        if (!prefs.getBoolean(KEY_ACTIVE, false)
                || prefs.getLong(KEY_RUN_ID, 0L) != expectedRunId) {
            return false;
        }
        return prefs.edit().putBoolean(KEY_ACTIVE, false).commit();
    }

    public static void registerSessionListener(
            Context context,
            SharedPreferences.OnSharedPreferenceChangeListener listener
    ) {
        preferences(context).registerOnSharedPreferenceChangeListener(listener);
    }

    public static void unregisterSessionListener(
            Context context,
            SharedPreferences.OnSharedPreferenceChangeListener listener
    ) {
        preferences(context).unregisterOnSharedPreferenceChangeListener(listener);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private AppConfig() {
    }
}
