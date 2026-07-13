package cn.daoer.attendanceassistant.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.IBinder;

import cn.daoer.attendanceassistant.MainActivity;
import cn.daoer.attendanceassistant.WakeupActivity;
import cn.daoer.attendanceassistant.core.AppConfig;
import cn.daoer.attendanceassistant.core.AutomationRunMode;
import cn.daoer.attendanceassistant.core.AuditLogStore;

public class AttendanceForegroundService extends Service {
    private AuditLogStore logs;

    @Override
    public void onCreate() {
        super.onCreate();
        logs = new AuditLogStore(this);
        ensureChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        boolean isTest = intent != null && AppConfig.ACTION_RUN_TEST.equals(intent.getAction());
        startForeground(
                AppConfig.NOTIFICATION_STATUS_ID,
                buildNotification(isTest ? "测试自动打卡运行中" : "考勤辅助正在值守")
        );
        if (intent != null && AppConfig.ACTION_RUN_TEST.equals(intent.getAction())) {
            long requestId = intent.getLongExtra(AppConfig.EXTRA_REQUEST_ID, System.currentTimeMillis());
            logs.append("TEST request=" + requestId + " step=FOREGROUND_SERVICE result=PASS");
            openTargetApp(AutomationRunMode.TEST, requestId);
        } else if (intent != null && AppConfig.ACTION_RUN_ASSIST.equals(intent.getAction())) {
            long requestId = intent.getLongExtra(AppConfig.EXTRA_REQUEST_ID, System.currentTimeMillis());
            logs.append("SCHEDULED request=" + requestId + " step=FOREGROUND_SERVICE result=PASS");
            openTargetApp(AutomationRunMode.SCHEDULED, requestId);
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void openTargetApp(String runMode, long requestId) {
        Intent intent = new Intent(this, WakeupActivity.class);
        intent.putExtra(AppConfig.EXTRA_RUN_MODE, runMode);
        intent.putExtra(AppConfig.EXTRA_REQUEST_ID, requestId);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        logs.append(runMode + " request=" + requestId
                + " step=WAKEUP_DISPATCH result=PASS：已触发唤醒中继");
    }

    private Notification buildNotification(String text) {
        Intent mainIntent = new Intent(this, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, mainIntent, flags);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, AppConfig.CHANNEL_STATUS)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("考勤辅助")
                .setContentText(text)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                AppConfig.CHANNEL_STATUS,
                "考勤辅助状态",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }
}
