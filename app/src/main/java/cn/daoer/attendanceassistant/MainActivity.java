package cn.daoer.attendanceassistant;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.YearMonth;

import cn.daoer.attendanceassistant.core.AppConfig;
import cn.daoer.attendanceassistant.core.AuditLogStore;
import cn.daoer.attendanceassistant.core.AttendanceScheduler;
import cn.daoer.attendanceassistant.core.DeviceStatus;
import cn.daoer.attendanceassistant.core.DailySchedule;
import cn.daoer.attendanceassistant.core.DailyTime;
import cn.daoer.attendanceassistant.core.RestDayCalendarModel;
import cn.daoer.attendanceassistant.core.RestDaySnapshot;
import cn.daoer.attendanceassistant.core.ScheduleStore;
import cn.daoer.attendanceassistant.ui.UiKit;

public class MainActivity extends Activity {
    private AuditLogStore logs;
    private TextView statusView;
    private TextView scheduleSummary;
    private TextView permissionSummary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        logs = new AuditLogStore(this);
        buildDashboard();
        // Also reconciles an upgraded v0.4 single alarm if the package-replaced
        // broadcast was delayed by the device vendor.
        new AttendanceScheduler(this).rescheduleAll();
        requestNotificationPermission();
    }

    private void buildDashboard() {
        LinearLayout body = UiKit.mountScreen(
                this,
                "考勤辅助",
                "v" + BuildConfig.VERSION_NAME + " · 功能导航",
                false
        );

        LinearLayout statusCard = UiKit.card(this);
        statusCard.addView(UiKit.text(this, "当前状态", 16, UiKit.TEXT_PRIMARY, true));
        statusView = UiKit.text(this, "正在读取…", 14, UiKit.TEXT_SECONDARY, false);
        statusView.setPadding(0, UiKit.dp(this, 8), 0, 0);
        statusCard.addView(statusView);
        body.addView(statusCard);

        body.addView(UiKit.sectionTitle(this, "功能入口"));
        body.addView(UiKit.navigationCard(
                this,
                "定",
                "定时打卡",
                "管理多个打卡时间，并可开启每日随机时间浮动",
                v -> open(ScheduleActivity.class)
        ));
        body.addView(UiKit.navigationCard(
                this,
                "测",
                "测试自动打卡",
                "独立测试链、前置检查和实时阶段状态",
                v -> open(TestActivity.class)
        ));
        body.addView(UiKit.navigationCard(
                this,
                "权",
                "权限与服务",
                "无障碍、悬浮窗、电池设置和值守服务",
                v -> open(PermissionsActivity.class)
        ));
        body.addView(UiKit.navigationCard(
                this,
                "录",
                "运行记录",
                "查看、复制或清空测试与调度日志",
                v -> open(LogsActivity.class)
        ));

        body.addView(UiKit.sectionTitle(this, "状态摘要"));
        LinearLayout summaryCard = UiKit.card(this);
        scheduleSummary = UiKit.text(this, "定时：读取中", 14, UiKit.TEXT_PRIMARY, false);
        permissionSummary = UiKit.text(this, "权限：读取中", 14, UiKit.TEXT_PRIMARY, false);
        permissionSummary.setPadding(0, UiKit.dp(this, 8), 0, 0);
        summaryCard.addView(scheduleSummary);
        summaryCard.addView(permissionSummary);
        body.addView(summaryCard);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboard();
    }

    private void refreshDashboard() {
        boolean active = AppConfig.isAutomationInProgress(this);
        String status = active
                ? "运行中 · " + AppConfig.getRunMode(this) + " · " + AppConfig.getStage(this)
                : "当前没有运行中的任务";
        statusView.setText(status);
        statusView.setTextColor(active ? UiKit.GREEN : UiKit.TEXT_SECONDARY);

        ScheduleStore store = new ScheduleStore(this);
        DailySchedule schedule = store.load();
        RestDaySnapshot restDays = store.loadRestDays();
        boolean exactAlarm = new AttendanceScheduler(this).canScheduleExactAlarms();
        String scheduleText = schedule.getTimes().isEmpty()
                ? "定时：未配置"
                : !schedule.isEnabled()
                ? "定时：总开关已暂停，保留" + schedule.getTimes().size() + "个时间"
                : schedule.activeCount() == 0
                ? "定时：总开关已开启，但所有时间项均已停用"
                : !exactAlarm
                ? "定时：等待精确定时权限，" + schedule.activeCount() + "个时间尚未注册"
                : "定时：已启用" + schedule.activeCount() + "个时间 · " + summarizeTimes(schedule)
                + (schedule.isJitterEnabled()
                ? "\n时间浮动：每天每个时段独立±" + schedule.getJitterMinutes() + "分钟"
                : "\n时间浮动：关闭");
        if (!restDays.isValid()) {
            scheduleText = "定时：休息日数据异常，为避免误打卡已安全暂停";
            scheduleSummary.setTextColor(UiKit.RED);
        } else {
            int currentMonthRestDays = 0;
            YearMonth currentMonth = YearMonth.now();
            for (Integer dateKey : restDays.getDateKeys()) {
                if (currentMonth.equals(YearMonth.from(
                        RestDayCalendarModel.dateFromKey(dateKey)))) {
                    currentMonthRestDays++;
                }
            }
            scheduleText += "\n本月休息日：" + currentMonthRestDays + "天";
            scheduleSummary.setTextColor(UiKit.TEXT_PRIMARY);
        }
        scheduleSummary.setText(scheduleText);

        boolean accessibility = DeviceStatus.isAccessibilityServiceEnabled(this);
        boolean weCom = DeviceStatus.isWeComInstalled(this);
        permissionSummary.setText("企业微信：" + (weCom ? "已安装" : "未安装")
                + "    无障碍：" + (accessibility ? "已开启" : "未开启")
                + "\n精确定时：" + (exactAlarm ? "已开启" : "未开启"));
        permissionSummary.setTextColor(accessibility && weCom && exactAlarm ? UiKit.GREEN : UiKit.RED);
    }

    private String summarizeTimes(DailySchedule schedule) {
        StringBuilder result = new StringBuilder();
        int shown = 0;
        for (DailyTime time : schedule.getTimes()) {
            if (!time.isEnabled()) {
                continue;
            }
            if (shown > 0) {
                result.append("、");
            }
            result.append(time.format());
            shown++;
            if (shown == 6 && schedule.activeCount() > shown) {
                result.append("等");
                break;
            }
        }
        return result.toString();
    }

    private void open(Class<? extends Activity> activityClass) {
        startActivity(new Intent(this, activityClass));
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 3001);
        }
    }
}
