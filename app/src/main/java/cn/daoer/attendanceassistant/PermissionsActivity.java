package cn.daoer.attendanceassistant;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import cn.daoer.attendanceassistant.core.AuditLogStore;
import cn.daoer.attendanceassistant.core.AttendanceScheduler;
import cn.daoer.attendanceassistant.core.DeviceStatus;
import cn.daoer.attendanceassistant.service.AttendanceForegroundService;
import cn.daoer.attendanceassistant.ui.UiKit;

public class PermissionsActivity extends Activity {
    private AuditLogStore logs;
    private TextView statusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        logs = new AuditLogStore(this);

        LinearLayout body = UiKit.mountScreen(
                this,
                "权限与服务",
                "集中检查运行所需的系统设置",
                true
        );

        body.addView(UiKit.sectionTitle(this, "权限状态"));
        LinearLayout statusCard = UiKit.card(this);
        statusView = UiKit.text(this, "", 14, UiKit.TEXT_PRIMARY, false);
        statusCard.addView(statusView);
        body.addView(statusCard);

        Button accessibility = UiKit.primaryButton(this, "打开无障碍设置");
        accessibility.setOnClickListener(
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        body.addView(accessibility);

        Button overlay = UiKit.secondaryButton(this, "悬浮窗 / 后台弹出权限");
        overlay.setOnClickListener(v -> openOverlaySettings());
        body.addView(overlay);

        Button exactAlarm = UiKit.secondaryButton(this, "精确定时提醒权限");
        exactAlarm.setOnClickListener(v -> openExactAlarmSettings());
        body.addView(exactAlarm);

        Button battery = UiKit.secondaryButton(this, "电池优化与应用设置");
        battery.setOnClickListener(v -> openApplicationSettings());
        body.addView(battery);

        Button watch = UiKit.secondaryButton(this, "启动前台值守服务");
        watch.setOnClickListener(v -> startWatchService());
        body.addView(watch);

        body.addView(UiKit.sectionTitle(this, "说明"));
        LinearLayout noteCard = UiKit.card(this);
        noteCard.addView(UiKit.text(
                this,
                "测试自动打卡至少需要：已安装企业微信、无障碍服务开启。"
                        + "定时自动打卡在 Android 12 及以上还必须允许精确定时。"
                        + "部分系统还需要允许后台弹出和关闭电池限制。",
                13,
                UiKit.TEXT_SECONDARY,
                false
        ));
        body.addView(noteCard);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        boolean weCom = DeviceStatus.isWeComInstalled(this);
        boolean accessibility = DeviceStatus.isAccessibilityServiceEnabled(this);
        boolean overlay = DeviceStatus.canDrawOverlays(this);
        boolean exactAlarm = new AttendanceScheduler(this).canScheduleExactAlarms();
        statusView.setText("企业微信：" + state(weCom)
                + "\n无障碍服务：" + state(accessibility)
                + "\n悬浮窗权限：" + state(overlay)
                + "\n精确定时权限：" + state(exactAlarm));
        statusView.setTextColor(weCom && accessibility && exactAlarm ? UiKit.GREEN : UiKit.RED);
    }

    private String state(boolean enabled) {
        return enabled ? "已就绪" : "未就绪";
    }

    private void openOverlaySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivity(intent);
            logs.append("用户从权限页面打开悬浮窗设置");
        }
    }

    private void openApplicationSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
        logs.append("用户从权限页面打开应用详情与电池设置");
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Toast.makeText(this, "当前系统不需要单独授予精确定时权限", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            logs.append("用户从权限页面打开精确定时设置");
        } catch (RuntimeException unavailable) {
            openApplicationSettings();
        }
    }

    private void startWatchService() {
        Intent intent = new Intent(this, AttendanceForegroundService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        logs.append("用户从权限页面启动前台值守服务");
        Toast.makeText(this, "值守服务已启动", Toast.LENGTH_SHORT).show();
    }
}
