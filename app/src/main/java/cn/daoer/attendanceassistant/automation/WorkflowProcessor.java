package cn.daoer.attendanceassistant.automation;

import android.view.accessibility.AccessibilityNodeInfo;

public interface WorkflowProcessor {
    boolean canHandle(String packageName, String className);

    ProcessorResult inspect(AccessibilityNodeInfo root);
}
