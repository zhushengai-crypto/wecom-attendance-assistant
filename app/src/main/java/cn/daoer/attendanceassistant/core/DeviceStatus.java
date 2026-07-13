package cn.daoer.attendanceassistant.core;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;

import java.util.List;

import cn.daoer.attendanceassistant.service.AttendanceAccessibilityService;

public final class DeviceStatus {
    private DeviceStatus() {
    }

    public static boolean isAccessibilityServiceEnabled(Context context) {
        AccessibilityManager manager = (AccessibilityManager) context.getSystemService(
                Context.ACCESSIBILITY_SERVICE);
        if (manager == null || !manager.isEnabled()) {
            return false;
        }
        ComponentName expected = new ComponentName(context, AttendanceAccessibilityService.class);
        List<AccessibilityServiceInfo> enabled = manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
        for (AccessibilityServiceInfo service : enabled) {
            ComponentName actual = ComponentName.unflattenFromString(service.getId());
            if (expected.equals(actual)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isWeComInstalled(Context context) {
        return context.getPackageManager().getLaunchIntentForPackage(
                AppConfig.DEFAULT_TARGET_PACKAGE) != null;
    }

    public static boolean canDrawOverlays(Context context) {
        return android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M
                || Settings.canDrawOverlays(context);
    }
}
