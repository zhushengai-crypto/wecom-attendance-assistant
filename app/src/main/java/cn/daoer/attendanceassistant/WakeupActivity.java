package cn.daoer.attendanceassistant;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;

import cn.daoer.attendanceassistant.core.AppConfig;
import cn.daoer.attendanceassistant.core.AutomationRunMode;
import cn.daoer.attendanceassistant.core.AuditLogStore;

public class WakeupActivity extends Activity {
    private AuditLogStore logs;
    private String runMode = AutomationRunMode.SCHEDULED;
    private long requestId;
    private boolean launched;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable launchRunnable = new Runnable() {
        @Override
        public void run() {
            launchTargetApp();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        logs = new AuditLogStore(this);
        readRequest(getIntent());
        logs.append(runMode + " request=" + requestId
                + " step=WAKEUP_ACTIVITY result=PASS：点亮屏幕并请求解锁");

        // Apply window flags to show when locked and turn screen on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null) {
                km.requestDismissKeyguard(this, null);
            }
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Give the screen and system a short moment to turn on and unlock
        handler.removeCallbacks(launchRunnable);
        handler.postDelayed(launchRunnable, 800L);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        readRequest(intent);
        launched = false;
        handler.removeCallbacks(launchRunnable);
        handler.postDelayed(launchRunnable, 800L);
        logs.append(runMode + " request=" + requestId
                + " step=WAKEUP_NEW_INTENT result=PASS");
    }

    private void launchTargetApp() {
        if (launched) {
            return;
        }
        launched = true;
        PackageManager packageManager = getPackageManager();
        Intent launchIntent = packageManager.getLaunchIntentForPackage(AppConfig.DEFAULT_TARGET_PACKAGE);
        if (launchIntent == null) {
            logs.append(runMode + " request=" + requestId
                    + " step=WECOM_LAUNCH result=FAIL：未安装企业微信");
            finish();
            return;
        }
        // Persist the run before launching WeCom so an OEM process restart
        // cannot silently lose the automation state.
        long runId = AppConfig.startAutomation(this, runMode, requestId);
        logs.append(runMode + " request=" + requestId + " run=" + runId
                + " step=SESSION_START result=PASS：准备打开企业微信");
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(launchIntent);
        logs.append(runMode + " request=" + requestId + " run=" + runId
                + " step=WECOM_LAUNCH result=PASS：已拉起企业微信，等待无障碍测试链");
        finish();
    }

    private void readRequest(Intent intent) {
        if (intent == null) {
            runMode = AutomationRunMode.SCHEDULED;
            requestId = System.currentTimeMillis();
            return;
        }
        runMode = AutomationRunMode.normalize(intent.getStringExtra(AppConfig.EXTRA_RUN_MODE));
        requestId = intent.getLongExtra(AppConfig.EXTRA_REQUEST_ID, System.currentTimeMillis());
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(launchRunnable);
        super.onDestroy();
    }
}
