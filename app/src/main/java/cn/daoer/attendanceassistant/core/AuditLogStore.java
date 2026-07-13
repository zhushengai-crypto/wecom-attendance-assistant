package cn.daoer.attendanceassistant.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AuditLogStore {
    private static final String TAG = "AttendanceAssist";
    private static final Object WRITE_LOCK = new Object();
    private static final String PREFS = "audit_logs";
    private static final String KEY_TEXT = "text";
    private static final int MAX_LENGTH = 12000;

    private final SharedPreferences preferences;
    private final File logFile;
    private final SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);

    public AuditLogStore(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        File directory = context.getApplicationContext().getExternalFilesDir(null);
        if (directory == null) {
            directory = context.getApplicationContext().getFilesDir();
        }
        logFile = new File(directory, "attendance-assistant.log");
    }

    public void append(String message) {
        String line = formatter.format(new Date()) + "  " + message + "\n";
        Log.i(TAG, message);
        synchronized (WRITE_LOCK) {
            String existing = preferences.getString(KEY_TEXT, "");
            String next = line + existing;
            if (next.length() > MAX_LENGTH) {
                next = next.substring(0, MAX_LENGTH);
            }
            preferences.edit().putString(KEY_TEXT, next).commit();
            appendToFile(line);
        }
    }

    public String read() {
        return preferences.getString(KEY_TEXT, "暂无日志");
    }

    public void clear() {
        synchronized (WRITE_LOCK) {
            preferences.edit().remove(KEY_TEXT).commit();
            if (logFile.exists() && !logFile.delete()) {
                Log.w(TAG, "Unable to delete diagnostic log file");
            }
        }
    }

    public String getLogFilePath() {
        return logFile.getAbsolutePath();
    }

    private void appendToFile(String line) {
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(logFile, true), "UTF-8")) {
            writer.write(line);
            writer.flush();
        } catch (IOException error) {
            Log.e(TAG, "Unable to persist diagnostic log", error);
        }
    }
}
