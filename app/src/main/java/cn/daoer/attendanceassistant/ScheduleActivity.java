package cn.daoer.attendanceassistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import cn.daoer.attendanceassistant.core.AttendanceScheduler;
import cn.daoer.attendanceassistant.core.AuditLogStore;
import cn.daoer.attendanceassistant.core.DailySchedule;
import cn.daoer.attendanceassistant.core.DailyTime;
import cn.daoer.attendanceassistant.core.JitteredOccurrence;
import cn.daoer.attendanceassistant.core.RestDayCalendarModel;
import cn.daoer.attendanceassistant.core.RestDaySnapshot;
import cn.daoer.attendanceassistant.core.ScheduleRegistrationResult;
import cn.daoer.attendanceassistant.core.ScheduleStore;
import cn.daoer.attendanceassistant.core.ScheduleSpacingPolicy;
import cn.daoer.attendanceassistant.ui.MonthlyRestCalendarView;
import cn.daoer.attendanceassistant.ui.UiKit;

/** Arbitrary multi-time daily schedule editor; every time owns an independent alarm. */
public class ScheduleActivity extends Activity {
    private static final String STATE_CALENDAR_YEAR = "calendar_year";
    private static final String STATE_CALENDAR_MONTH = "calendar_month";

    private AuditLogStore logs;
    private ScheduleStore store;
    private AttendanceScheduler scheduler;
    private DailySchedule schedule;
    private RestDaySnapshot restDays;
    private CheckBox masterEnabled;
    private CheckBox jitterEnabled;
    private Button jitterRangeButton;
    private TextView jitterNote;
    private MonthlyRestCalendarView restCalendar;
    private TextView restCalendarStatus;
    private Button resetRestDaysButton;
    private LinearLayout timesContainer;
    private TextView statusView;
    private TextView exactAlarmStatus;
    private Button exactAlarmButton;
    private boolean rendering;
    private Boolean lastExactAlarmAccess;
    private Handler calendarRefreshHandler;
    private LocalDate lastCalendarDate;
    private final Runnable midnightCalendarRefresh = new Runnable() {
        @Override
        public void run() {
            if (store == null || restCalendar == null) {
                return;
            }
            LocalDate today = LocalDate.now();
            boolean followingCurrentMonth = lastCalendarDate != null
                    && restCalendar.getDisplayedMonth().equals(
                    YearMonth.from(lastCalendarDate));
            if (followingCurrentMonth) {
                restCalendar.setDisplayedMonth(YearMonth.from(today));
            }
            restDays = store.loadRestDays();
            lastCalendarDate = today;
            renderSchedule();
            scheduleMidnightCalendarRefresh();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        calendarRefreshHandler = new Handler(Looper.getMainLooper());
        logs = new AuditLogStore(this);
        store = new ScheduleStore(this);
        scheduler = new AttendanceScheduler(this);
        schedule = store.load();
        restDays = store.loadRestDays();

        LinearLayout body = UiKit.mountScreen(
                this,
                "定时打卡",
                "多时段 · 随机浮动 · 红色日期对应班次不运行",
                true
        );

        body.addView(UiKit.sectionTitle(this, "每日总开关"));
        LinearLayout masterCard = UiKit.card(this);
        masterEnabled = new CheckBox(this);
        masterEnabled.setText("启用每日多时段自动打卡");
        masterEnabled.setTextSize(16);
        masterCard.addView(masterEnabled);
        TextView masterNote = UiKit.text(
                this,
                "关闭总开关只暂停闹钟，不会删除下面保存的时间。相邻时间至少间隔3分钟。",
                13,
                UiKit.TEXT_SECONDARY,
                false
        );
        masterNote.setPadding(0, UiKit.dp(this, 8), 0, 0);
        masterCard.addView(masterNote);
        body.addView(masterCard);

        body.addView(UiKit.sectionTitle(this, "时间浮动"));
        LinearLayout jitterCard = UiKit.card(this);
        jitterEnabled = new CheckBox(this);
        jitterEnabled.setText("启用随机时间浮动");
        jitterEnabled.setTextSize(16);
        jitterCard.addView(jitterEnabled);
        jitterNote = UiKit.text(this, "", 13, UiKit.TEXT_SECONDARY, false);
        jitterNote.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 8));
        jitterCard.addView(jitterNote);
        jitterRangeButton = UiKit.secondaryButton(this, "设置浮动范围");
        jitterRangeButton.setOnClickListener(v -> showJitterRangeDialog());
        jitterCard.addView(jitterRangeButton);
        body.addView(jitterCard);

        body.addView(UiKit.sectionTitle(this, "休息日月历"));
        LinearLayout restCalendarCard = UiKit.card(this);
        restCalendarCard.setPadding(
                UiKit.dp(this, 8), UiKit.dp(this, 15),
                UiKit.dp(this, 8), UiKit.dp(this, 15));
        restCalendarCard.addView(UiKit.text(
                this,
                "日期默认绿色，表示该基准日按已设时间正常打卡。点击日期变红表示休息，"
                        + "归属该日期的全部班次都会跳过；再次点击恢复绿色。",
                13,
                UiKit.TEXT_SECONDARY,
                false
        ));
        restCalendar = new MonthlyRestCalendarView(this);
        restCalendar.setPadding(0, UiKit.dp(this, 10), 0, 0);
        restCalendar.setOnRestDayChangedListener(this::persistRestDay);
        restCalendar.setOnDisplayedMonthChangedListener(month -> updateRestCalendarStatus());
        if (savedInstanceState != null
                && savedInstanceState.containsKey(STATE_CALENDAR_YEAR)
                && savedInstanceState.containsKey(STATE_CALENDAR_MONTH)) {
            restCalendar.setDisplayedMonth(YearMonth.of(
                    savedInstanceState.getInt(STATE_CALENDAR_YEAR),
                    savedInstanceState.getInt(STATE_CALENDAR_MONTH)));
        }
        restCalendarCard.addView(restCalendar);
        restCalendarStatus = UiKit.text(this, "", 13, UiKit.TEXT_PRIMARY, true);
        restCalendarStatus.setPadding(0, UiKit.dp(this, 10), 0, 0);
        restCalendarCard.addView(restCalendarStatus);
        resetRestDaysButton = UiKit.secondaryButton(this, "重置休息日配置");
        resetRestDaysButton.setTextColor(UiKit.RED);
        resetRestDaysButton.setOnClickListener(v -> confirmResetRestDays());
        restCalendarCard.addView(resetRestDaysButton);
        body.addView(restCalendarCard);

        body.addView(UiKit.sectionTitle(this, "每日打卡时间"));
        Button addButton = UiKit.primaryButton(this, "＋ 添加打卡时间");
        addButton.setOnClickListener(v -> showTimeDialog(null));
        body.addView(addButton);

        timesContainer = new LinearLayout(this);
        timesContainer.setOrientation(LinearLayout.VERTICAL);
        body.addView(timesContainer);

        Button disableAll = UiKit.secondaryButton(this, "暂停全部定时打卡");
        disableAll.setOnClickListener(v -> setMasterEnabled(false));
        body.addView(disableAll);

        body.addView(UiKit.sectionTitle(this, "定时准确性"));
        LinearLayout exactCard = UiKit.card(this);
        exactAlarmStatus = UiKit.text(this, "", 14, UiKit.TEXT_PRIMARY, false);
        exactCard.addView(exactAlarmStatus);
        exactAlarmButton = UiKit.secondaryButton(this, "允许精确定时提醒");
        exactAlarmButton.setOnClickListener(v -> openExactAlarmSettings());
        exactCard.addView(exactAlarmButton);
        body.addView(exactCard);

        body.addView(UiKit.sectionTitle(this, "当前配置"));
        LinearLayout statusCard = UiKit.card(this);
        statusView = UiKit.text(this, "", 14, UiKit.TEXT_PRIMARY, false);
        statusCard.addView(statusView);
        body.addView(statusCard);

        LinearLayout noteCard = UiKit.card(this);
        noteCard.addView(UiKit.text(
                this,
                "每个时间都会调用与“测试自动打卡”完全相同、已经实机验证成功的自动打卡链。"
                        + "请同时允许后台弹出、精确定时，并关闭本应用的电池限制。",
                13,
                UiKit.TEXT_SECONDARY,
                false
        ));
        body.addView(noteCard);

        masterEnabled.setOnCheckedChangeListener((buttonView, checked) -> {
            if (rendering) {
                return;
            }
            if (checked && schedule.getTimes().isEmpty()) {
                Toast.makeText(this, "请先添加至少一个打卡时间", Toast.LENGTH_SHORT).show();
                renderSchedule();
                return;
            }
            if (checked && countIndividuallyEnabledTimes() == 0) {
                Toast.makeText(this, "请先启用至少一个时间项", Toast.LENGTH_SHORT).show();
                renderSchedule();
                return;
            }
            if (checked && !scheduler.canScheduleExactAlarms()) {
                Toast.makeText(this, "请先允许精确定时提醒，否则后台自动打卡无法可靠启动", Toast.LENGTH_LONG).show();
                renderSchedule();
                openExactAlarmSettings();
                return;
            }
            persist(schedule.withEnabled(checked), checked ? "开启全部定时打卡" : "暂停全部定时打卡");
        });
        jitterEnabled.setOnCheckedChangeListener((buttonView, checked) -> {
            if (rendering) {
                return;
            }
            DailySchedule updated = schedule.withJitter(
                    checked, schedule.getJitterMinutes());
            if (checked && !ScheduleSpacingPolicy.isScheduleAllowed(updated)) {
                int required = ScheduleSpacingPolicy.requiredSpacing(
                        true, updated.getJitterMinutes());
                Toast.makeText(this,
                        "当前时间太近：启用±" + updated.getJitterMinutes()
                                + "分钟浮动后，启用项至少需间隔" + required + "分钟",
                        Toast.LENGTH_LONG).show();
                renderSchedule();
                return;
            }
            persist(updated, checked
                    ? "开启随机时间浮动±" + updated.getJitterMinutes() + "分钟"
                    : "关闭随机时间浮动");
        });
        renderSchedule();
        refreshExactAlarmStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store == null) {
            return;
        }
        schedule = store.load();
        restDays = store.loadRestDays();
        renderSchedule();
        boolean exact = scheduler.canScheduleExactAlarms();
        if (lastExactAlarmAccess != null && lastExactAlarmAccess != exact) {
            scheduler.rescheduleAll();
            logs.append(exact
                    ? "用户授予精确定时权限，已重新注册全部时间"
                    : "精确定时权限已关闭，已取消后台定时并等待用户重新授权");
        }
        lastExactAlarmAccess = exact;
        refreshExactAlarmStatus();
        scheduleMidnightCalendarRefresh();
    }

    @Override
    protected void onPause() {
        if (calendarRefreshHandler != null) {
            calendarRefreshHandler.removeCallbacks(midnightCalendarRefresh);
        }
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (restCalendar != null) {
            YearMonth displayed = restCalendar.getDisplayedMonth();
            outState.putInt(STATE_CALENDAR_YEAR, displayed.getYear());
            outState.putInt(STATE_CALENDAR_MONTH, displayed.getMonthValue());
        }
        super.onSaveInstanceState(outState);
    }

    private void renderSchedule() {
        if (timesContainer == null || masterEnabled == null || statusView == null
                || jitterEnabled == null || jitterRangeButton == null) {
            return;
        }
        rendering = true;
        masterEnabled.setChecked(schedule.isEnabled());
        jitterEnabled.setChecked(schedule.isJitterEnabled());
        jitterRangeButton.setText("浮动范围：前后各 "
                + schedule.getJitterMinutes() + " 分钟");
        int requiredSpacing = ScheduleSpacingPolicy.requiredSpacing(
                schedule.isJitterEnabled(), schedule.getJitterMinutes());
        jitterNote.setText(schedule.isJitterEnabled()
                ? "每天、每个基准时段独立生成一个稳定随机时间；应用重启不会重抽。"
                + "当前实际范围为基准时间±" + schedule.getJitterMinutes()
                + "分钟，启用项至少间隔" + requiredSpacing + "分钟。"
                : "关闭时严格按基准时间执行。开启后可设置1～30分钟的前后随机范围。");
        renderRestCalendar();
        timesContainer.removeAllViews();
        if (schedule.getTimes().isEmpty()) {
            LinearLayout emptyCard = UiKit.card(this);
            emptyCard.addView(UiKit.text(
                    this,
                    "尚未添加时间。点击上方按钮，可添加 08:00、12:00、13:30、18:00 等任意数量的时间。",
                    14,
                    UiKit.TEXT_SECONDARY,
                    false
            ));
            timesContainer.addView(emptyCard);
        } else {
            for (DailyTime time : schedule.getTimes()) {
                timesContainer.addView(buildTimeCard(time));
            }
        }
        statusView.setText(buildStatusText());
        statusView.setTextColor(restDays != null && !restDays.isValid()
                ? UiKit.RED
                : schedule.activeCount() > 0 ? UiKit.GREEN : UiKit.TEXT_SECONDARY);
        rendering = false;
    }

    private View buildTimeCard(DailyTime time) {
        LinearLayout card = UiKit.card(this);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView timeView = UiKit.text(this, time.format(), 24, UiKit.PURPLE, true);
        timeView.setContentDescription("编辑打卡时间 " + time.format());
        timeView.setOnClickListener(v -> showTimeDialog(time));
        header.addView(timeView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        CheckBox enabled = new CheckBox(this);
        enabled.setText("启用");
        enabled.setChecked(time.isEnabled());
        enabled.setOnCheckedChangeListener((buttonView, checked) -> {
            if (!rendering) {
                DailyTime replacement = time.withEnabled(checked);
                if (!ScheduleSpacingPolicy.isAllowed(
                        schedule.getTimes(),
                        replacement.getMinuteOfDay(),
                        replacement.isEnabled(),
                        time.getMinuteOfDay(),
                        schedule.isJitterEnabled(),
                        schedule.getJitterMinutes())) {
                    Toast.makeText(this,
                            "启用后随机执行窗口会与其他时间重叠，请先调整基准时间或浮动范围",
                            Toast.LENGTH_LONG).show();
                    renderSchedule();
                    return;
                }
                persist(schedule.replace(time.getMinuteOfDay(), replacement),
                        (checked ? "启用" : "停用") + "时间" + time.format());
            }
        });
        header.addView(enabled);
        card.addView(header);

        TextView identity = UiKit.text(
                this,
                "独立每日闹钟 · " + (time.isEnabled() ? "参与调度" : "当前停用"),
                12,
                time.isEnabled() ? UiKit.GREEN : UiKit.TEXT_SECONDARY,
                false
        );
        identity.setPadding(0, UiKit.dp(this, 4), 0, UiKit.dp(this, 8));
        card.addView(identity);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button edit = UiKit.secondaryButton(this, "编辑时间");
        edit.setOnClickListener(v -> showTimeDialog(time));
        Button delete = UiKit.secondaryButton(this, "删除");
        delete.setTextColor(UiKit.RED);
        delete.setOnClickListener(v -> confirmDelete(time));
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        actionParams.setMargins(0, 0, UiKit.dp(this, 4), 0);
        actions.addView(edit, actionParams);
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        deleteParams.setMargins(UiKit.dp(this, 4), 0, 0, 0);
        actions.addView(delete, deleteParams);
        card.addView(actions);
        return card;
    }

    private void showTimeDialog(DailyTime existing) {
        int hour;
        int minute;
        if (existing != null) {
            hour = existing.getHour();
            minute = existing.getMinute();
        } else if (!schedule.getTimes().isEmpty()) {
            DailyTime last = schedule.getTimes().get(schedule.getTimes().size() - 1);
            int suggested = (last.getMinuteOfDay() + 240) % DailyTime.MINUTES_PER_DAY;
            hour = suggested / 60;
            minute = suggested % 60;
        } else {
            Calendar now = Calendar.getInstance();
            hour = now.get(Calendar.HOUR_OF_DAY);
            minute = now.get(Calendar.MINUTE);
        }

        TimePickerDialog dialog = new TimePickerDialog(
                this,
                (view, hourOfDay, selectedMinute) -> savePickedTime(
                        existing, hourOfDay, selectedMinute),
                hour,
                minute,
                true
        );
        dialog.setTitle(existing == null ? "添加每日打卡时间" : "编辑每日打卡时间");
        dialog.show();
    }

    private void savePickedTime(DailyTime existing, int hour, int minute) {
        DailyTime replacement = DailyTime.of(
                hour,
                minute,
                existing == null || existing.isEnabled()
        );
        Integer excluded = existing == null ? null : existing.getMinuteOfDay();
        if (!ScheduleSpacingPolicy.isAllowed(
                schedule.getTimes(),
                replacement.getMinuteOfDay(),
                replacement.isEnabled(),
                excluded,
                schedule.isJitterEnabled(),
                schedule.getJitterMinutes())) {
            int required = ScheduleSpacingPolicy.requiredSpacing(
                    schedule.isJitterEnabled(), schedule.getJitterMinutes());
            Toast.makeText(this, "为避免任务重叠，当前设置要求启用项至少间隔"
                    + required + "分钟", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            DailySchedule updated;
            if (existing == null) {
                updated = schedule.add(replacement);
            } else {
                updated = schedule.replace(existing.getMinuteOfDay(), replacement);
            }
            persist(updated, (existing == null ? "添加" : "编辑") + "每日时间" + replacement.format());
        } catch (IllegalArgumentException duplicate) {
            Toast.makeText(this, "这个时间已经存在，请选择其他时间", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmDelete(DailyTime time) {
        new AlertDialog.Builder(this)
                .setTitle("删除时间 " + time.format())
                .setMessage("将同时取消这个时间对应的系统闹钟。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> persist(
                        schedule.remove(time.getMinuteOfDay()), "删除每日时间" + time.format()))
                .show();
    }

    private void setMasterEnabled(boolean enabled) {
        if (enabled && (schedule.getTimes().isEmpty() || countIndividuallyEnabledTimes() == 0)) {
            Toast.makeText(this, "请先添加并启用至少一个打卡时间", Toast.LENGTH_SHORT).show();
            return;
        }
        if (enabled && !scheduler.canScheduleExactAlarms()) {
            Toast.makeText(this, "请先允许精确定时提醒", Toast.LENGTH_LONG).show();
            openExactAlarmSettings();
            return;
        }
        persist(schedule.withEnabled(enabled), enabled ? "开启全部定时打卡" : "暂停全部定时打卡");
    }

    private boolean persistRestDay(int nominalDateKey, boolean restDay) {
        if (restDays == null || !restDays.isValid()) {
            Toast.makeText(this, "休息日配置异常，请先重置", Toast.LENGTH_LONG).show();
            return false;
        }
        Set<Integer> updated = new HashSet<>(restDays.getDateKeys());
        if (restDay) {
            updated.add(nominalDateKey);
        } else {
            updated.remove(nominalDateKey);
        }
        try {
            ScheduleRegistrationResult registration =
                    scheduler.saveRestDaysAndReschedule(updated);
            restDays = store.loadRestDays();
            if (!restDays.isValid()) {
                throw new IllegalStateException("rest-day snapshot invalid after save");
            }
            LocalDate date = RestDayCalendarModel.dateFromKey(nominalDateKey);
            logs.append("用户设置" + date + (restDay
                    ? "为休息日，当天全部自动打卡已跳过"
                    : "为正常打卡日，已重新计算当天计划"));
            updateRestCalendarStatus();
            resetRestDaysButton.setVisibility(
                    restDays.getDateKeys().isEmpty() ? View.GONE : View.VISIBLE);
            statusView.setText(buildStatusText());
            statusView.setTextColor(schedule.activeCount() > 0
                    ? UiKit.GREEN : UiKit.TEXT_SECONDARY);
            refreshExactAlarmStatus();
            Toast.makeText(
                    this,
                    registration.isReconciled()
                            ? restDay
                            ? "已设为休息日，该基准日的班次不会自动打卡"
                            : "已恢复正常自动打卡"
                            : "日期已保存，但后台闹钟未完整恢复："
                            + describeRegistration(registration),
                    registration.isReconciled() ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG
            ).show();
            return true;
        } catch (RuntimeException failure) {
            restDays = store.loadRestDays();
            boolean persisted = restDays.isValid()
                    && restDays.getDateKeys().equals(updated);
            if (persisted) {
                updateRestCalendarStatus();
                resetRestDaysButton.setVisibility(
                        restDays.getDateKeys().isEmpty() ? View.GONE : View.VISIBLE);
                statusView.setText(buildStatusText());
            }
            logs.append("休息日设置" + (persisted ? "已保存但重排异常：" : "保存失败：")
                    + failure.getClass().getSimpleName());
            Toast.makeText(
                    this,
                    persisted
                            ? "休息日已保存，但闹钟重排异常；请重新进入本页检查"
                            : "休息日保存失败，已恢复原显示",
                    Toast.LENGTH_LONG
            ).show();
            return persisted;
        }
    }

    private void renderRestCalendar() {
        if (restCalendar == null || restCalendarStatus == null
                || resetRestDaysButton == null || restDays == null) {
            return;
        }
        if (!restDays.isValid()) {
            restCalendar.setVisibility(View.GONE);
            restCalendarStatus.setText("休息日数据异常。为避免误打卡，全部后台定时已安全暂停；请重置后重新选择。");
            restCalendarStatus.setTextColor(UiKit.RED);
            resetRestDaysButton.setVisibility(View.VISIBLE);
            return;
        }
        YearMonth displayedMonth = restCalendar.getDisplayedMonth();
        LocalDate today = LocalDate.now();
        lastCalendarDate = today;
        restCalendar.bind(today, displayedMonth, restDays.getDateKeys());
        restCalendar.setVisibility(View.VISIBLE);
        resetRestDaysButton.setVisibility(
                restDays.getDateKeys().isEmpty() ? View.GONE : View.VISIBLE);
        updateRestCalendarStatus();
    }

    private void updateRestCalendarStatus() {
        if (restCalendarStatus == null || restCalendar == null
                || restDays == null || !restDays.isValid()) {
            return;
        }
        YearMonth displayedMonth = restCalendar.getDisplayedMonth();
        int count = 0;
        for (Integer dateKey : restDays.getDateKeys()) {
            if (displayedMonth.equals(YearMonth.from(
                    RestDayCalendarModel.dateFromKey(dateKey)))) {
                count++;
            }
        }
        restCalendarStatus.setText(displayedMonth.getYear() + "年"
                + displayedMonth.getMonthValue() + "月：已设置" + count
                + "个休息日。休息判断按打卡基准日期执行。\n"
                + "红色日期对应的班次不会启动企业微信；浮动跨午夜仍归属原基准日期。");
        restCalendarStatus.setTextColor(count > 0 ? UiKit.RED : UiKit.GREEN);
    }

    private void confirmResetRestDays() {
        new AlertDialog.Builder(this)
                .setTitle("重置休息日配置")
                .setMessage("将清除全部已标红日期，所有日期恢复为正常自动打卡。是否继续？")
                .setNegativeButton("取消", null)
                .setPositiveButton("清除并重排", (dialog, which) -> {
                    Set<Integer> target = new HashSet<>();
                    try {
                        ScheduleRegistrationResult registration =
                                scheduler.saveRestDaysAndReschedule(target);
                        restDays = store.loadRestDays();
                        logs.append("用户清除全部休息日并重新调度");
                        renderSchedule();
                        Toast.makeText(
                                this,
                                registration.isReconciled()
                                        ? "休息日已清除"
                                        : "休息日已清除，但后台闹钟未完整恢复："
                                        + describeRegistration(registration),
                                registration.isReconciled()
                                        ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG
                        ).show();
                    } catch (RuntimeException failure) {
                        restDays = store.loadRestDays();
                        renderRestCalendar();
                        boolean persisted = restDays.isValid()
                                && restDays.getDateKeys().equals(target);
                        Toast.makeText(
                                this,
                                persisted
                                        ? "休息日已清除，但闹钟重排异常；请重新进入本页检查"
                                        : "重置失败，原休息日未改变",
                                Toast.LENGTH_LONG
                        ).show();
                    }
                })
                .show();
    }

    private String describeRegistration(ScheduleRegistrationResult result) {
        switch (result.getState()) {
            case PERMISSION_REQUIRED:
                return "缺少精确定时权限";
            case REST_DATA_INVALID:
                return "休息日数据异常";
            case SYSTEM_UNAVAILABLE:
                return "系统闹钟服务不可用";
            case PARTIAL_FAILURE:
                return "仅注册" + result.getRegisteredCount() + "/"
                        + result.getExpectedCount() + "个时间";
            default:
                return result.getState().name();
        }
    }

    private void scheduleMidnightCalendarRefresh() {
        if (calendarRefreshHandler == null) {
            return;
        }
        calendarRefreshHandler.removeCallbacks(midnightCalendarRefresh);
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime nextDay = now.toLocalDate().plusDays(1)
                .atStartOfDay(now.getZone()).plusSeconds(1);
        long delayMillis = Math.max(1_000L,
                Duration.between(now, nextDay).toMillis());
        calendarRefreshHandler.postDelayed(midnightCalendarRefresh, delayMillis);
    }

    private void persist(DailySchedule updated, String auditMessage) {
        ScheduleRegistrationResult registration = scheduler.saveAndReschedule(updated);
        schedule = store.load();
        logs.append("用户在多时段定时页操作：" + auditMessage
                + "，总开关=" + schedule.isEnabled()
                + "，时间数=" + schedule.getTimes().size()
                + "，启用数=" + schedule.activeCount());
        renderSchedule();
        Toast.makeText(
                this,
                registration.isReconciled()
                        ? "定时设置已保存并重新调度"
                        : "设置已保存，但后台闹钟未完整恢复："
                        + describeRegistration(registration),
                registration.isReconciled() ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG
        ).show();
    }

    private String buildStatusText() {
        if (restDays != null && !restDays.isValid()) {
            return "休息日数据异常，为避免误打卡已暂停全部后台定时；请在上方重置休息日配置。";
        }
        if (schedule.getTimes().isEmpty()) {
            return "未配置任何每日打卡时间";
        }
        StringBuilder values = new StringBuilder();
        for (DailyTime time : schedule.getTimes()) {
            if (values.length() > 0) {
                values.append("、");
            }
            values.append(time.format());
            if (!time.isEnabled()) {
                values.append("（停用）");
            }
        }
        String state = schedule.isEnabled()
                ? schedule.activeCount() == 0
                ? "总开关已开启，但没有启用的时间"
                : scheduler.canScheduleExactAlarms()
                ? "已启用"
                : "等待精确定时权限，尚未注册系统闹钟"
                : "已暂停";
        String nextLine = "下一次实际执行：无";
        if (schedule.isEnabled() && schedule.activeCount() > 0
                && !scheduler.canScheduleExactAlarms()) {
            nextLine = "下一次实际执行：尚未注册（请先允许精确定时）";
        } else {
            JitteredOccurrence occurrence = scheduler.getNextOccurrence();
            if (occurrence != null) {
                String next = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                        .format(new Date(occurrence.getTriggerAtMillis()));
                if (schedule.isJitterEnabled()) {
                    DailyTime base = schedule.find(occurrence.getBaseMinuteOfDay());
                    next += "（基准" + (base == null ? "?" : base.format())
                            + "，浮动" + formatOffset(occurrence.getOffsetMinutes()) + "分钟"
                            + (occurrence.getSafetyDelayMinutes() > 0
                            ? "，冲突保护延迟" + occurrence.getSafetyDelayMinutes() + "分钟" : "")
                            + "）";
                }
                nextLine = "下一次实际执行：" + next;
            }
        }
        String jitterState = schedule.isJitterEnabled()
                ? "已开启±" + schedule.getJitterMinutes() + "分钟"
                : "已关闭";
        int currentMonthRestDays = 0;
        if (restDays != null && restDays.isValid()) {
            YearMonth currentMonth = YearMonth.now();
            for (Integer dateKey : restDays.getDateKeys()) {
                if (currentMonth.equals(YearMonth.from(
                        RestDayCalendarModel.dateFromKey(dateKey)))) {
                    currentMonthRestDays++;
                }
            }
        }
        return state + " · 已配置" + schedule.getTimes().size() + "个时间 · 当前启用"
                + schedule.activeCount() + "个\n" + values
                + "\n时间浮动：" + jitterState
                + "\n本月休息日：" + currentMonthRestDays + "天\n" + nextLine;
    }

    private void showJitterRangeDialog() {
        NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(1);
        picker.setMaxValue(DailySchedule.MAX_JITTER_MINUTES);
        picker.setValue(schedule.getJitterMinutes());
        picker.setWrapSelectorWheel(false);
        new AlertDialog.Builder(this)
                .setTitle("设置前后浮动分钟数")
                .setMessage("例如基准18:05、浮动5分钟，实际范围为18:00～18:10。")
                .setView(picker)
                .setPositiveButton("保存", (dialog, which) -> {
                    int minutes = picker.getValue();
                    DailySchedule updated = schedule.withJitter(
                            schedule.isJitterEnabled(), minutes);
                    if (updated.isJitterEnabled()
                            && !ScheduleSpacingPolicy.isScheduleAllowed(updated)) {
                        int required = ScheduleSpacingPolicy.requiredSpacing(
                                true, minutes);
                        Toast.makeText(this,
                                "不能使用该范围：启用的基准时间至少需间隔"
                                        + required + "分钟",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    persist(updated, "设置随机时间浮动为±" + minutes + "分钟");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String formatOffset(int value) {
        return value > 0 ? "+" + value : String.valueOf(value);
    }

    private void refreshExactAlarmStatus() {
        if (exactAlarmStatus == null) {
            return;
        }
        boolean exact = scheduler.canScheduleExactAlarms();
        exactAlarmStatus.setText(exact
                ? "精确定时权限：已允许"
                : "精确定时权限：未允许。Android 12 及以上不会注册后台自动打卡，请点击下方按钮开启。");
        exactAlarmStatus.setTextColor(exact ? UiKit.GREEN : UiKit.RED);
        exactAlarmButton.setVisibility(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exact ? View.VISIBLE : View.GONE);
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Toast.makeText(this, "当前系统不需要单独授予精确定时权限", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            logs.append("用户从多时段定时页打开精确定时权限设置");
        } catch (RuntimeException unavailable) {
            Intent fallback = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            fallback.setData(Uri.parse("package:" + getPackageName()));
            startActivity(fallback);
        }
    }

    private int countIndividuallyEnabledTimes() {
        int count = 0;
        for (DailyTime time : schedule.getTimes()) {
            if (time.isEnabled()) {
                count++;
            }
        }
        return count;
    }
}
