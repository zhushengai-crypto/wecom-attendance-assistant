package cn.daoer.attendanceassistant.service;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.ViewConfiguration;

import cn.daoer.attendanceassistant.automation.WeComAttendanceNavigator;
import cn.daoer.attendanceassistant.core.AppConfig;
import cn.daoer.attendanceassistant.core.AuditLogStore;

public class AttendanceAccessibilityService extends AccessibilityService
        implements WeComAttendanceNavigator.AutomationCallback {
    private static final long RUN_TIMEOUT_MS = 45000L;
    private static final long VERIFY_INTERVAL_MS = 700L;

    private AuditLogStore logs;
    private WeComAttendanceNavigator navigator;
    private boolean inRun;
    private boolean successConfirmed;
    private long activeRunId;
    private String activeRunMode = "UNKNOWN";
    private long activeRequestId;
    private long lastScanDiagnosticAt;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SharedPreferences.OnSharedPreferenceChangeListener sessionListener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override
                public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            ensureSessionStarted();
                        }
                    });
                }
            };

    private final Runnable watchdogRunnable = new Runnable() {
        @Override
        public void run() {
            if (AppConfig.isRunActive(AttendanceAccessibilityService.this, activeRunId)) {
                boolean persisted = AppConfig.stopAutomation(
                        AttendanceAccessibilityService.this, activeRunId);
                AppConfig.setStage(AttendanceAccessibilityService.this, "TIMEOUT");
                inRun = false;
                successConfirmed = false;
                handler.removeCallbacks(verifyRunnable);
                handler.removeCallbacks(finishRunnable);
                logs.append(runPrefix()
                        + " 阶段=超时；45秒内未取得可靠成功证据，停止自动操作，保持企业微信当前页面；状态落盘="
                        + persisted);
            }
        }
    };

    private final Runnable verifyRunnable = new Runnable() {
        @Override
        public void run() {
            if (!inRun
                    || !AppConfig.isRunActive(AttendanceAccessibilityService.this, activeRunId)) {
                return;
            }
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) {
                logScanDiagnostic("阶段=扫描；当前无可读取页面，继续等待，不返回桌面");
            } else if (root.getPackageName() == null
                    || !AppConfig.DEFAULT_TARGET_PACKAGE.contentEquals(root.getPackageName())) {
                logScanDiagnostic("阶段=扫描；前台不是企业微信，忽略本次页面，不返回桌面");
            } else {
                navigator.navigate(root);
            }
            handler.postDelayed(this, VERIFY_INTERVAL_MS);
        }
    };

    private final Runnable finishRunnable = new Runnable() {
        @Override
        public void run() {
            // HOME has exactly one guarded exit: a persisted active run plus a
            // success state confirmed by the two-signal state machine.
            if (!successConfirmed
                    || !AppConfig.isRunActive(AttendanceAccessibilityService.this, activeRunId)) {
                logs.append(runPrefix() + " 阶段=结束保护；成功状态不完整，拒绝返回桌面");
                return;
            }
            boolean persisted = AppConfig.stopAutomation(
                    AttendanceAccessibilityService.this, activeRunId);
            if (!persisted) {
                logs.append(runPrefix() + " 阶段=结束保护；状态落盘失败，拒绝返回桌面");
                return;
            }
            inRun = false;
            handler.removeCallbacks(watchdogRunnable);
            handler.removeCallbacks(verifyRunnable);
            AppConfig.setStage(AttendanceAccessibilityService.this, "COMPLETED");
            logs.append(runPrefix() + " 阶段=完成；成功证据已确认并落盘，现在返回桌面");
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        logs = new AuditLogStore(this);
        navigator = new WeComAttendanceNavigator(logs, this);
        AppConfig.registerSessionListener(this, sessionListener);
        logs.append("无障碍服务已创建");
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        logs.append("无障碍服务已连接，手势能力已启用");
        ensureSessionStarted();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        ensureSessionStarted();
        if (event == null || event.getPackageName() == null) {
            return;
        }

        if (!AppConfig.isAutomationInProgress(this)) {
            if (inRun) {
                inRun = false;
                handler.removeCallbacks(watchdogRunnable);
                handler.removeCallbacks(verifyRunnable);
                handler.removeCallbacks(finishRunnable);
                logs.append(runPrefix() + " 阶段=停止；持久化运行状态已关闭");
            }
            return;
        }

        String packageName = event.getPackageName().toString();
        if (!AppConfig.DEFAULT_TARGET_PACKAGE.equals(packageName)) {
            return;
        }

        if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            navigator.observeTransientEvidence(event.getText());
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence className = event.getClassName();
            logs.append(runPrefix() + " 企业微信页面="
                    + (className == null ? "unknown" : className));
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            logs.append(runPrefix() + " 无法读取企业微信节点树，本次事件不执行点击");
            return;
        }
        navigator.navigate(root);
    }

    @Override
    public boolean onNavigationTapRequested(
            String label,
            Rect bounds,
            String nodeDescription
    ) {
        if (!inRun
                || !AppConfig.isRunActive(this, activeRunId)
                || bounds == null
                || bounds.isEmpty()) {
            return false;
        }
        final long callbackRunId = activeRunId;
        float x = bounds.exactCenterX();
        float y = bounds.exactCenterY();
        Path path = new Path();
        path.moveTo(x, y);
        // Some older OEM builds accept a move-only path but generate no real
        // touch. A sub-pixel stroke still behaves as a tap while guaranteeing
        // a non-empty motion path.
        path.lineTo(x + 1f, y + 1f);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(
                        path,
                        0L,
                        Math.max(100L, ViewConfiguration.getTapTimeout())
                ))
                .build();
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                if (!AppConfig.isRunActive(
                        AttendanceAccessibilityService.this, callbackRunId)) {
                    return;
                }
                logs.append(runPrefix() + " step=NAVIGATION_TAP_COMPLETED result=PASS；"
                        + label + " @(" + Math.round(x) + "," + Math.round(y) + ")");
                handler.removeCallbacks(verifyRunnable);
                handler.postDelayed(verifyRunnable, 400L);
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                if (AppConfig.isRunActive(
                        AttendanceAccessibilityService.this, callbackRunId)) {
                    logs.append(runPrefix() + " step=NAVIGATION_TAP_CANCELLED result=FAIL；" + label);
                }
            }
        }, null);
        AppConfig.setStage(this, accepted ? "NAVIGATION_TAP_ACCEPTED" : "NAVIGATION_TAP_REJECTED");
        logs.append(runPrefix() + " step=NAVIGATION_TAP_REQUEST result="
                + (accepted ? "PASS" : "FAIL") + "；" + nodeDescription
                + "，center=(" + Math.round(x) + "," + Math.round(y) + ")");
        return accepted;
    }

    @Override
    public boolean onPunchRequested(String buttonText, Rect bounds, String nodeDescription) {
        if (!inRun
                || !AppConfig.isRunActive(this, activeRunId)
                || successConfirmed
                || bounds == null
                || bounds.isEmpty()) {
            return false;
        }
        final long callbackRunId = activeRunId;
        float x = bounds.exactCenterX();
        float y = bounds.exactCenterY();
        Path path = new Path();
        path.moveTo(x, y);
        path.lineTo(x + 1f, y + 1f);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(
                        path,
                        0L,
                        Math.max(100L, ViewConfiguration.getTapTimeout())
                ))
                .build();
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                if (!AppConfig.isRunActive(
                        AttendanceAccessibilityService.this, callbackRunId)) {
                    return;
                }
                navigator.onPunchGestureCompleted();
                AppConfig.setStage(AttendanceAccessibilityService.this, "GESTURE_COMPLETED");
                logs.append(runPrefix() + " step=GESTURE_COMPLETED result=PASS；普通上下班打卡手势已执行："
                        + buttonText + " @(" + Math.round(x) + "," + Math.round(y) + ")");
                handler.removeCallbacks(verifyRunnable);
                handler.postDelayed(verifyRunnable, VERIFY_INTERVAL_MS);
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                if (!AppConfig.isRunActive(
                        AttendanceAccessibilityService.this, callbackRunId)) {
                    return;
                }
                navigator.onPunchGestureCancelled();
                AppConfig.setStage(AttendanceAccessibilityService.this, "GESTURE_CANCELLED");
                logs.append(runPrefix() + " step=GESTURE_CANCELLED result=FAIL；系统取消手势，不返回桌面");
            }
        }, null);
        AppConfig.setStage(this, accepted ? "GESTURE_ACCEPTED" : "GESTURE_REJECTED");
        logs.append(runPrefix() + " step=GESTURE_REQUEST result=" + (accepted ? "PASS" : "FAIL")
                + "；仅点击普通上下班按钮；"
                + nodeDescription + "；系统受理=" + accepted);
        return accepted;
    }

    @Override
    public void onPunchNodeActionAccepted(String buttonText, String nodeDescription) {
        if (!inRun
                || !AppConfig.isRunActive(this, activeRunId)
                || successConfirmed) {
            return;
        }
        AppConfig.setStage(this, "NODE_CLICK_COMPLETED");
        logs.append(runPrefix()
                + " step=NODE_CLICK_COMPLETED result=PASS；执行可点击父节点ACTION_CLICK："
                + buttonText + "；" + nodeDescription);
        handler.removeCallbacks(verifyRunnable);
        handler.postDelayed(verifyRunnable, VERIFY_INTERVAL_MS);
    }

    @Override
    public void onFinished(String evidence) {
        if (successConfirmed || !AppConfig.isRunActive(this, activeRunId)) {
            return;
        }
        successConfirmed = true;
        AppConfig.setStage(this, "SUCCESS_CONFIRMED");
        logs.append(runPrefix() + " step=SUCCESS_CONFIRMED result=PASS；新成功证据=" + evidence
                + "，原打卡按钮已消失且证据稳定；2秒后返回桌面");
        handler.removeCallbacks(finishRunnable);
        handler.postDelayed(finishRunnable, 2000L);
    }

    @Override
    public void onInterrupt() {
        if (logs != null) {
            logs.append(runPrefix() + " 无障碍服务被系统中断；不执行返回桌面");
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        AppConfig.unregisterSessionListener(this, sessionListener);
        if (logs != null) {
            logs.append(runPrefix() + " 无障碍服务被销毁");
        }
        super.onDestroy();
    }

    private void logScanDiagnostic(String message) {
        long now = System.currentTimeMillis();
        if (now - lastScanDiagnosticAt >= 5000L) {
            lastScanDiagnosticAt = now;
            logs.append(runPrefix() + " " + message);
        }
    }

    private void ensureSessionStarted() {
        if (!AppConfig.isAutomationInProgress(this)) {
            return;
        }
        long runId = AppConfig.getRunId(this);
        if (inRun && activeRunId == runId) {
            return;
        }

        handler.removeCallbacks(watchdogRunnable);
        handler.removeCallbacks(verifyRunnable);
        handler.removeCallbacks(finishRunnable);
        inRun = true;
        successConfirmed = false;
        activeRunId = runId;
        activeRunMode = AppConfig.getRunMode(this);
        activeRequestId = AppConfig.getRequestId(this);
        navigator.setRunLabel(runPrefix());
        navigator.reset();
        AppConfig.setStage(this, "ACCESSIBILITY_LISTENING");
        lastScanDiagnosticAt = 0L;

        long elapsed = Math.max(0L, System.currentTimeMillis() - AppConfig.getRunStartedAt(this));
        long remaining = Math.max(1000L, RUN_TIMEOUT_MS - elapsed);
        handler.postDelayed(watchdogRunnable, remaining);
        handler.postDelayed(verifyRunnable, 300L);
        logs.append(runPrefix() + " step=ACCESSIBILITY_LISTENING result=PASS；"
                + "测试会话由持久化状态直接唤醒扫描，不依赖首个页面事件；剩余超时=" + remaining + "ms");
    }

    private String runPrefix() {
        return activeRunMode + " request=" + activeRequestId + " run=" + activeRunId;
    }
}
