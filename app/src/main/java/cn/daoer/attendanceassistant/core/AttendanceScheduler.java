package cn.daoer.attendanceassistant.core;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import cn.daoer.attendanceassistant.receiver.AttendanceAlarmReceiver;

/** Registers one independent rolling daily alarm for every enabled base time slot. */
public class AttendanceScheduler {
    private final Context context;
    private final AuditLogStore logs;
    private final ScheduleStore store;
    private final OccurrenceLedger ledger;

    public AttendanceScheduler(Context context) {
        this.context = context.getApplicationContext();
        this.logs = new AuditLogStore(context);
        this.store = new ScheduleStore(context);
        this.ledger = new OccurrenceLedger(context);
    }

    public void saveAndReschedule(DailySchedule schedule) {
        DailySchedule previous = store.load();
        AlarmManager manager = alarmManager();
        if (manager != null) {
            cancelLegacy(manager);
            cancelEntries(manager, previous);
        }
        store.save(schedule);
        scheduleAll(schedule);
    }

    public void rescheduleAll() {
        scheduleAll(store.load());
    }

    public void scheduleNext(int minuteOfDay) {
        DailySchedule schedule = store.load();
        DailyTime time = schedule.find(minuteOfDay);
        AlarmManager manager = alarmManager();
        if (manager == null) {
            logs.append("调度失败：系统 AlarmManager 不可用");
            return;
        }
        cancelEntry(manager, minuteOfDay);
        if (schedule.isEnabled() && time != null && time.isEnabled()) {
            long now = System.currentTimeMillis();
            long seed = store.getOrCreateJitterSeed();
            JitteredOccurrence occurrence = findOccurrence(
                    planUpcoming(schedule, now, seed), minuteOfDay);
            if (occurrence == null) {
                logs.append("时间" + time.format() + "无法计算下一次计划，未注册");
                return;
            }
            scheduleEntry(
                    manager,
                    schedule,
                    time,
                    occurrence,
                    seed,
                    store.getRevision()
            );
        }
    }

    /** Returns the same concrete occurrence that AlarmManager will receive. */
    public JitteredOccurrence getNextOccurrence() {
        DailySchedule schedule = store.load();
        if (!schedule.isEnabled() || schedule.activeCount() == 0) {
            return null;
        }
        long now = System.currentTimeMillis();
        long seed = store.getOrCreateJitterSeed();
        List<JitteredOccurrence> planned = planUpcoming(schedule, now, seed);
        return planned.isEmpty() ? null : planned.get(0);
    }

    public boolean canScheduleExactAlarms() {
        AlarmManager manager = alarmManager();
        return manager != null
                && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || manager.canScheduleExactAlarms());
    }

    private void scheduleAll(DailySchedule schedule) {
        AlarmManager manager = alarmManager();
        if (manager == null) {
            logs.append("调度失败：系统 AlarmManager 不可用");
            return;
        }
        cancelLegacy(manager);
        long now = System.currentTimeMillis();
        long seed = schedule.isEnabled() && schedule.activeCount() > 0
                ? store.getOrCreateJitterSeed()
                : 0L;
        long revision = store.getRevision();
        for (DailyTime time : schedule.getTimes()) {
            cancelEntry(manager, time.getMinuteOfDay());
        }
        if (schedule.isEnabled() && schedule.activeCount() > 0) {
            for (JitteredOccurrence occurrence : planUpcoming(schedule, now, seed)) {
                DailyTime time = schedule.find(occurrence.getBaseMinuteOfDay());
                if (time != null && time.isEnabled()) {
                    scheduleEntry(manager, schedule, time, occurrence, seed, revision);
                }
            }
        }
        if (!schedule.isEnabled()) {
            logs.append("已关闭全部每日定时打卡，保留时间列表");
        } else if (schedule.activeCount() == 0) {
            logs.append("定时总开关已开启，但没有启用的时间项");
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && !manager.canScheduleExactAlarms()) {
            logs.append("未获得精确定时权限，Android 12+不注册后台自动打卡；请在权限页面开启后重试");
        } else {
            logs.append("已恢复全部每日定时打卡，共" + schedule.activeCount() + "个时间"
                    + (schedule.isJitterEnabled()
                    ? "，随机浮动±" + schedule.getJitterMinutes() + "分钟" : ""));
        }
    }

    private void scheduleEntry(
            AlarmManager manager,
            DailySchedule schedule,
            DailyTime time,
            JitteredOccurrence occurrence,
            long seed,
            long revision
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && !manager.canScheduleExactAlarms()) {
            logs.append("时间" + time.format() + "未注册：缺少精确定时权限");
            return;
        }
        long triggerAt = occurrence.getTriggerAtMillis();
        long fingerprint = ScheduleFingerprintPolicy.fingerprint(
                schedule, seed, revision);
        PendingIntent pendingIntent = pendingIntent(
                time.getMinuteOfDay(), occurrence, fingerprint);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
            } else {
                manager.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
            }
        } catch (SecurityException securityException) {
            logs.append("时间" + time.format() + "精确定时被系统拒绝，本次未注册；请检查系统权限");
            return;
        }
        String jitterText = schedule.isJitterEnabled()
                ? "，本次浮动" + formatOffset(occurrence.getOffsetMinutes()) + "分钟"
                : "";
        String safetyText = occurrence.getSafetyDelayMinutes() > 0
                ? "，DST/冲突保护延迟" + occurrence.getSafetyDelayMinutes() + "分钟"
                : "";
        logs.append("已设置每日打卡基准时间" + time.format() + jitterText
                + safetyText
                + "，实际执行=" + formatDate(triggerAt)
                + "，requestCode=" + AlarmIdentityPolicy.requestCode(time.getMinuteOfDay()));
    }

    private List<JitteredOccurrence> planUpcoming(
            DailySchedule schedule,
            long nowMillis,
            long seed
    ) {
        return SchedulePlanPolicy.upcoming(
                schedule,
                seed,
                nowMillis,
                null,
                new SchedulePlanPolicy.ConsumptionLookup() {
                    @Override
                    public boolean isConsumed(int baseMinuteOfDay, int nominalDateKey) {
                        return ledger.isConsumed(baseMinuteOfDay, nominalDateKey);
                    }
                }
        );
    }

    private JitteredOccurrence findOccurrence(
            List<JitteredOccurrence> occurrences,
            int baseMinuteOfDay
    ) {
        for (JitteredOccurrence occurrence : occurrences) {
            if (occurrence.getBaseMinuteOfDay() == baseMinuteOfDay) {
                return occurrence;
            }
        }
        return null;
    }

    private void cancelEntries(AlarmManager manager, DailySchedule schedule) {
        for (DailyTime time : schedule.getTimes()) {
            cancelEntry(manager, time.getMinuteOfDay());
        }
    }

    private void cancelEntry(AlarmManager manager, int minuteOfDay) {
        manager.cancel(pendingIntent(minuteOfDay, null, 0L));
    }

    private void cancelLegacy(AlarmManager manager) {
        Intent intent = new Intent(context, AttendanceAlarmReceiver.class);
        intent.setAction(AppConfig.ACTION_RUN_ASSIST);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent legacy = PendingIntent.getBroadcast(
                context, AlarmIdentityPolicy.LEGACY_REQUEST_CODE, intent, flags);
        manager.cancel(legacy);
    }

    private PendingIntent pendingIntent(
            int minuteOfDay,
            JitteredOccurrence occurrence,
            long fingerprint
    ) {
        Intent intent = new Intent(context, AttendanceAlarmReceiver.class);
        intent.setAction(AlarmIdentityPolicy.action(minuteOfDay));
        intent.putExtra(AppConfig.EXTRA_MINUTE_OF_DAY, minuteOfDay);
        if (occurrence != null) {
            intent.putExtra(AppConfig.EXTRA_NOMINAL_DATE_KEY, occurrence.getNominalDateKey());
            intent.putExtra(AppConfig.EXTRA_JITTER_OFFSET_MINUTES, occurrence.getOffsetMinutes());
            intent.putExtra(AppConfig.EXTRA_EFFECTIVE_TRIGGER_AT, occurrence.getTriggerAtMillis());
            intent.putExtra(
                    AppConfig.EXTRA_SAFETY_DELAY_MINUTES,
                    occurrence.getSafetyDelayMinutes());
            intent.putExtra(AppConfig.EXTRA_SCHEDULE_FINGERPRINT, fingerprint);
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(
                context,
                AlarmIdentityPolicy.requestCode(minuteOfDay),
                intent,
                flags
        );
    }

    private AlarmManager alarmManager() {
        return (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    private String formatDate(long value) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(value));
    }

    private String formatOffset(int value) {
        return value > 0 ? "+" + value : String.valueOf(value);
    }
}
