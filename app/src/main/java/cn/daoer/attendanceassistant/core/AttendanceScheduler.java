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
import java.util.Set;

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

    public ScheduleRegistrationResult saveAndReschedule(DailySchedule schedule) {
        DailySchedule previous = store.load();
        // Persist the new revision first. Any old broadcast already queued by
        // the system will then fail envelope validation even before cancellation.
        store.save(schedule);
        AlarmManager manager = alarmManager();
        if (manager != null) {
            cancelLegacy(manager);
            cancelEntries(manager, previous);
        }
        return scheduleAll(schedule);
    }

    public ScheduleRegistrationResult saveRestDaysAndReschedule(Set<Integer> restDateKeys) {
        store.saveRestDays(restDateKeys);
        return scheduleAll(store.load());
    }

    public void rescheduleAll() {
        scheduleAll(store.load());
    }

    public void scheduleNext(int minuteOfDay) {
        DailySchedule schedule = store.load();
        RestDaySnapshot restDays = store.loadRestDays();
        DailyTime time = schedule.find(minuteOfDay);
        AlarmManager manager = alarmManager();
        if (manager == null) {
            logs.append("调度失败：系统 AlarmManager 不可用");
            return;
        }
        cancelEntry(manager, minuteOfDay);
        if (!restDays.isValid()) {
            logs.append("休息日配置损坏，已停止注册自动打卡，请在定时页面重置休息日");
            return;
        }
        if (schedule.isEnabled() && time != null && time.isEnabled()) {
            long now = System.currentTimeMillis();
            long seed = store.getOrCreateJitterSeed();
            JitteredOccurrence occurrence = findOccurrence(
                    planUpcoming(schedule, now, seed, restDays.getDateKeys()), minuteOfDay);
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
                    store.getRevision(),
                    restDays.getDateKeys()
            );
        }
    }

    /** Returns the same concrete occurrence that AlarmManager will receive. */
    public JitteredOccurrence getNextOccurrence() {
        DailySchedule schedule = store.load();
        RestDaySnapshot restDays = store.loadRestDays();
        if (!schedule.isEnabled() || schedule.activeCount() == 0) {
            return null;
        }
        if (!restDays.isValid()) {
            return null;
        }
        long now = System.currentTimeMillis();
        long seed = store.getOrCreateJitterSeed();
        List<JitteredOccurrence> planned = planUpcoming(
                schedule, now, seed, restDays.getDateKeys());
        return planned.isEmpty() ? null : planned.get(0);
    }

    public boolean canScheduleExactAlarms() {
        AlarmManager manager = alarmManager();
        return manager != null
                && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || manager.canScheduleExactAlarms());
    }

    private ScheduleRegistrationResult scheduleAll(DailySchedule schedule) {
        AlarmManager manager = alarmManager();
        if (manager == null) {
            logs.append("调度失败：系统 AlarmManager 不可用");
            return new ScheduleRegistrationResult(
                    ScheduleRegistrationResult.State.SYSTEM_UNAVAILABLE,
                    schedule.isEnabled() ? schedule.activeCount() : 0,
                    0);
        }
        cancelLegacy(manager);
        RestDaySnapshot restDays = store.loadRestDays();
        long now = System.currentTimeMillis();
        long seed = schedule.isEnabled() && schedule.activeCount() > 0
                ? store.getOrCreateJitterSeed()
                : 0L;
        long revision = store.getRevision();
        for (DailyTime time : schedule.getTimes()) {
            cancelEntry(manager, time.getMinuteOfDay());
        }
        boolean exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || manager.canScheduleExactAlarms();
        int registeredCount = 0;
        if (restDays.isValid() && schedule.isEnabled()
                && schedule.activeCount() > 0 && exactAllowed) {
            for (JitteredOccurrence occurrence : planUpcoming(
                    schedule, now, seed, restDays.getDateKeys())) {
                DailyTime time = schedule.find(occurrence.getBaseMinuteOfDay());
                if (time != null && time.isEnabled()) {
                    if (scheduleEntry(
                            manager,
                            schedule,
                            time,
                            occurrence,
                            seed,
                            revision,
                            restDays.getDateKeys())) {
                        registeredCount++;
                    }
                }
            }
        }
        if (!restDays.isValid()) {
            logs.append("休息日配置损坏，为避免误打卡已停止全部自动定时");
            return new ScheduleRegistrationResult(
                    ScheduleRegistrationResult.State.REST_DATA_INVALID,
                    schedule.isEnabled() ? schedule.activeCount() : 0,
                    0);
        } else if (!schedule.isEnabled()) {
            logs.append("已关闭全部每日定时打卡，保留时间列表");
            return new ScheduleRegistrationResult(
                    ScheduleRegistrationResult.State.INACTIVE, 0, 0);
        } else if (schedule.activeCount() == 0) {
            logs.append("定时总开关已开启，但没有启用的时间项");
            return new ScheduleRegistrationResult(
                    ScheduleRegistrationResult.State.INACTIVE, 0, 0);
        } else if (!exactAllowed) {
            logs.append("未获得精确定时权限，Android 12+不注册后台自动打卡；请在权限页面开启后重试");
            return new ScheduleRegistrationResult(
                    ScheduleRegistrationResult.State.PERMISSION_REQUIRED,
                    schedule.activeCount(),
                    0);
        } else {
            ScheduleRegistrationResult.State state = registeredCount == schedule.activeCount()
                    ? ScheduleRegistrationResult.State.COMPLETE
                    : ScheduleRegistrationResult.State.PARTIAL_FAILURE;
            logs.append((state == ScheduleRegistrationResult.State.COMPLETE
                    ? "已恢复全部每日定时打卡，共"
                    : "定时闹钟仅部分注册，成功")
                    + registeredCount + "/" + schedule.activeCount() + "个时间"
                    + (schedule.isJitterEnabled()
                    ? "，随机浮动±" + schedule.getJitterMinutes() + "分钟" : "")
                    + "，已跳过" + restDays.getDateKeys().size() + "个休息日期");
            return new ScheduleRegistrationResult(
                    state, schedule.activeCount(), registeredCount);
        }
    }

    private boolean scheduleEntry(
            AlarmManager manager,
            DailySchedule schedule,
            DailyTime time,
            JitteredOccurrence occurrence,
            long seed,
            long revision,
            Set<Integer> restDateKeys
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && !manager.canScheduleExactAlarms()) {
            logs.append("时间" + time.format() + "未注册：缺少精确定时权限");
            return false;
        }
        long triggerAt = occurrence.getTriggerAtMillis();
        long fingerprint = ScheduleFingerprintPolicy.fingerprint(
                schedule, seed, revision, restDateKeys);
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
            return false;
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
        return true;
    }

    private List<JitteredOccurrence> planUpcoming(
            DailySchedule schedule,
            long nowMillis,
            long seed,
            Set<Integer> restDateKeys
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
                },
                restDateKeys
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
