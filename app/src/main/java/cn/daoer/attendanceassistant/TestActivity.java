package cn.daoer.attendanceassistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import cn.daoer.attendanceassistant.core.AppConfig;
import cn.daoer.attendanceassistant.core.AuditLogStore;
import cn.daoer.attendanceassistant.core.AutomationRunMode;
import cn.daoer.attendanceassistant.core.DeviceStatus;
import cn.daoer.attendanceassistant.service.AttendanceForegroundService;
import cn.daoer.attendanceassistant.ui.UiKit;

public class TestActivity extends Activity {
    private AuditLogStore logs;
    private TextView statusView;
    private TextView preflightView;
    private Button testButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        logs = new AuditLogStore(this);

        LinearLayout body = UiKit.mountScreen(
                this,
                "测试自动打卡",
                "独立 TEST 链 · 不与定时任务混用",
                true
        );

        body.addView(UiKit.sectionTitle(this, "测试状态"));
        LinearLayout statusCard = UiKit.card(this);
        statusView = UiKit.text(this, "当前没有测试任务", 16, UiKit.TEXT_PRIMARY, true);
        preflightView = UiKit.text(this, "", 13, UiKit.TEXT_SECONDARY, false);
        preflightView.setPadding(0, UiKit.dp(this, 8), 0, 0);
        statusCard.addView(statusView);
        statusCard.addView(preflightView);
        body.addView(statusCard);

        testButton = UiKit.primaryButton(this, "开始测试自动打卡");
        testButton.setOnClickListener(v -> startTest());
        body.addView(testButton);

        Button accessibilityButton = UiKit.secondaryButton(this, "打开无障碍设置");
        accessibilityButton.setOnClickListener(
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        body.addView(accessibilityButton);

        Button logsButton = UiKit.secondaryButton(this, "查看本次运行记录");
        logsButton.setOnClickListener(v -> startActivity(new Intent(this, LogsActivity.class)));
        body.addView(logsButton);

        body.addView(UiKit.sectionTitle(this, "测试链步骤"));
        LinearLayout chainCard = UiKit.card(this);
        chainCard.addView(UiKit.text(
                this,
                "1. 前置检查\n2. 启动前台服务\n3. 唤醒并打开企业微信\n"
                        + "4. 进入工作台和打卡应用\n5. 识别普通打卡按钮坐标\n"
                        + "6. 模拟点击并确认结果",
                14,
                UiKit.TEXT_PRIMARY,
                false
        ));
        body.addView(chainCard);

        LinearLayout warningCard = UiKit.card(this);
        warningCard.addView(UiKit.text(
                this,
                "未确认成功时不会返回桌面；失败原因、按钮文字和点击坐标会写入运行记录。",
                13,
                UiKit.TEXT_SECONDARY,
                false
        ));
        body.addView(warningCard);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
    }

    private void startTest() {
        long requestId = System.currentTimeMillis();
        if (!DeviceStatus.isAccessibilityServiceEnabled(this)) {
            logs.append("TEST request=" + requestId
                    + " step=PRECHECK result=FAIL：无障碍服务未启用");
            Toast.makeText(this, "请先启用考勤辅助无障碍服务", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            return;
        }
        if (!DeviceStatus.isWeComInstalled(this)) {
            logs.append("TEST request=" + requestId
                    + " step=PRECHECK result=FAIL：未安装企业微信");
            Toast.makeText(this, "未检测到企业微信", Toast.LENGTH_LONG).show();
            return;
        }
        if (AppConfig.isAutomationInProgress(this)) {
            AppConfig.stopAutomation(this);
            logs.append("TEST request=" + requestId + " step=PRECHECK：已终止上一条未完成流程");
        }

        Intent intent = new Intent(this, AttendanceForegroundService.class);
        intent.setAction(AppConfig.ACTION_RUN_TEST);
        intent.putExtra(AppConfig.EXTRA_RUN_MODE, AutomationRunMode.TEST);
        intent.putExtra(AppConfig.EXTRA_REQUEST_ID, requestId);
        logs.append("TEST request=" + requestId
                + " step=BUTTON result=PASS：用户从测试页面启动，版本=" + BuildConfig.VERSION_NAME);

        testButton.setEnabled(false);
        testButton.setText("测试链运行中…");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        Toast.makeText(this, "测试链已启动", Toast.LENGTH_SHORT).show();
        refreshState();
    }

    private void refreshState() {
        boolean accessibility = DeviceStatus.isAccessibilityServiceEnabled(this);
        boolean weCom = DeviceStatus.isWeComInstalled(this);
        preflightView.setText("企业微信：" + (weCom ? "已安装" : "未安装")
                + "\n无障碍服务：" + (accessibility ? "已开启" : "未开启"));
        preflightView.setTextColor(accessibility && weCom ? UiKit.GREEN : UiKit.RED);

        boolean active = AppConfig.isAutomationInProgress(this)
                && AutomationRunMode.TEST.equals(AppConfig.getRunMode(this));
        if (active) {
            statusView.setText("运行中 · " + AppConfig.getStage(this)
                    + "\nrequest=" + AppConfig.getRequestId(this));
            statusView.setTextColor(UiKit.GREEN);
            testButton.setEnabled(false);
            testButton.setText("测试链运行中…");
        } else {
            statusView.setText("当前没有运行中的测试任务");
            statusView.setTextColor(UiKit.TEXT_PRIMARY);
            testButton.setEnabled(true);
            testButton.setText("开始测试自动打卡");
        }
    }
}
