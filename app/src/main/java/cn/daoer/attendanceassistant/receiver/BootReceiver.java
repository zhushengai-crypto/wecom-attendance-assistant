package cn.daoer.attendanceassistant.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import cn.daoer.attendanceassistant.core.AttendanceScheduler;
import cn.daoer.attendanceassistant.core.AuditLogStore;

/** Restores every enabled daily alarm after boot, clock changes, permission changes or upgrades. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        new AttendanceScheduler(context).rescheduleAll();
        new AuditLogStore(context).append("系统事件后已恢复全部每日打卡时间："
                + (intent == null ? "unknown" : intent.getAction()));
    }
}
