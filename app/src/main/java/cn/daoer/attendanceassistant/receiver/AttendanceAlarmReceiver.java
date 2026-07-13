package cn.daoer.attendanceassistant.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import cn.daoer.attendanceassistant.core.AlarmIdentityPolicy;
import cn.daoer.attendanceassistant.core.AlarmEnvelopePolicy;
import cn.daoer.attendanceassistant.core.AppConfig;
import cn.daoer.attendanceassistant.core.AttendanceScheduler;
import cn.daoer.attendanceassistant.core.AuditLogStore;
import cn.daoer.attendanceassistant.core.AutomationRunMode;
import cn.daoer.attendanceassistant.core.DailySchedule;
import cn.daoer.attendanceassistant.core.DailyTime;
import cn.daoer.attendanceassistant.core.OccurrenceLedger;
import cn.daoer.attendanceassistant.core.RestDaySnapshot;
import cn.daoer.attendanceassistant.core.ScheduleStore;
import cn.daoer.attendanceassistant.service.AttendanceForegroundService;

/** Validates a time slot, rearms it for tomorrow, then starts the proven automation chain. */
public class AttendanceAlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        AuditLogStore logs = new AuditLogStore(context);
        int minuteOfDay = intent == null
                ? -1
                : intent.getIntExtra(AppConfig.EXTRA_MINUTE_OF_DAY, -1);
        int nominalDateKey = intent == null
                ? -1
                : intent.getIntExtra(AppConfig.EXTRA_NOMINAL_DATE_KEY, -1);
        int jitterOffset = intent == null
                ? Integer.MIN_VALUE
                : intent.getIntExtra(
                        AppConfig.EXTRA_JITTER_OFFSET_MINUTES, Integer.MIN_VALUE);
        long effectiveTriggerAt = intent == null
                ? -1L
                : intent.getLongExtra(AppConfig.EXTRA_EFFECTIVE_TRIGGER_AT, -1L);
        int safetyDelay = intent == null
                ? -1
                : intent.getIntExtra(AppConfig.EXTRA_SAFETY_DELAY_MINUTES, -1);
        long fingerprint = intent == null
                ? 0L
                : intent.getLongExtra(AppConfig.EXTRA_SCHEDULE_FINGERPRINT, 0L);
        String expectedAction = minuteOfDay >= 0 && minuteOfDay < DailyTime.MINUTES_PER_DAY
                ? AlarmIdentityPolicy.action(minuteOfDay)
                : "";
        if (intent == null || !expectedAction.equals(intent.getAction())) {
            logs.append("忽略无效或旧版定时广播：action="
                    + (intent == null ? "null" : intent.getAction())
                    + "，minuteOfDay=" + minuteOfDay);
            return;
        }

        ScheduleStore store = new ScheduleStore(context);
        DailySchedule schedule = store.load();
        DailyTime time = schedule.find(minuteOfDay);
        if (!schedule.isEnabled() || time == null || !time.isEnabled()) {
            logs.append("忽略已删除或停用的定时广播：minuteOfDay=" + minuteOfDay);
            return;
        }

        AttendanceScheduler scheduler = new AttendanceScheduler(context);
        RestDaySnapshot restDays = store.loadRestDays();
        if (!restDays.isValid()) {
            logs.append("休息日配置损坏，为避免误打卡已拒绝本次定时广播");
            scheduler.scheduleNext(minuteOfDay);
            return;
        }
        if (restDays.isRestDay(nominalDateKey)) {
            logs.append("归属日" + nominalDateKey
                    + "已设为休息日，本次不自动打卡，并重排到下一正常日期");
            scheduler.scheduleNext(minuteOfDay);
            return;
        }
        long seed = store.getOrCreateJitterSeed();
        long receivedAt = System.currentTimeMillis();
        if (!AlarmEnvelopePolicy.isValid(
                schedule,
                minuteOfDay,
                nominalDateKey,
                jitterOffset,
                safetyDelay,
                effectiveTriggerAt,
                fingerprint,
                seed,
                store.getRevision(),
                receivedAt,
                null,
                restDays.getDateKeys()
        )) {
            logs.append("忽略过期或不匹配的定时广播：基准=" + time.format()
                    + "，归属日=" + nominalDateKey + "，浮动=" + jitterOffset
                    + "，安全延迟=" + safetyDelay);
            scheduler.scheduleNext(minuteOfDay);
            return;
        }

        OccurrenceLedger ledger = new OccurrenceLedger(context);
        try {
            if (!ledger.markConsumed(minuteOfDay, nominalDateKey)) {
                logs.append("忽略已经执行过的定时广播：基准=" + time.format()
                        + "，归属日=" + nominalDateKey);
                scheduler.scheduleNext(minuteOfDay);
                return;
            }
        } catch (RuntimeException ledgerFailure) {
            logs.append("无法记录本次定时执行，为避免重复打卡已停止："
                    + ledgerFailure.getClass().getSimpleName());
            // This one-shot alarm has already fired. Rearm the next occurrence
            // even when fail-closed storage prevents today's automation.
            scheduler.scheduleNext(minuteOfDay);
            return;
        }
        // Rearm first so a later service-launch failure cannot lose tomorrow's run.
        scheduler.scheduleNext(minuteOfDay);

        if (AppConfig.isAutomationInProgress(context)) {
            logs.append("时间" + time.format()
                    + "到达，但已有自动打卡任务运行；本次不覆盖活动会话，下一次已重排");
            return;
        }

        long requestId = receivedAt;
        logs.append("每日基准时间" + time.format() + "到达，本次浮动"
                + (jitterOffset > 0 ? "+" : "") + jitterOffset
                + "分钟" + (safetyDelay > 0 ? "，冲突保护延迟" + safetyDelay + "分钟" : "")
                + "，准备启动自动打卡，request=" + requestId);
        Intent serviceIntent = new Intent(context, AttendanceForegroundService.class);
        serviceIntent.setAction(AppConfig.ACTION_RUN_ASSIST);
        serviceIntent.putExtra(AppConfig.EXTRA_RUN_MODE, AutomationRunMode.SCHEDULED);
        serviceIntent.putExtra(AppConfig.EXTRA_REQUEST_ID, requestId);
        serviceIntent.putExtra(AppConfig.EXTRA_MINUTE_OF_DAY, minuteOfDay);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
        } catch (RuntimeException launchFailure) {
            logs.append("每日时间" + time.format() + "启动前台服务失败："
                    + launchFailure.getClass().getSimpleName());
        }
    }
}
