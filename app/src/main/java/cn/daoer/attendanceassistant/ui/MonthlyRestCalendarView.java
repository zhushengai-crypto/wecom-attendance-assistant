package cn.daoer.attendanceassistant.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;

import cn.daoer.attendanceassistant.core.RestDayCalendarModel;

/**
 * Compact, programmatic monthly editor: green means normal punch, red means rest.
 * A single tap changes the date immediately; no per-date dialog or save button.
 */
public final class MonthlyRestCalendarView extends LinearLayout {
    public interface OnRestDayChangedListener {
        boolean onRestDayChanged(int nominalDateKey, boolean restDay);
    }

    public interface OnDisplayedMonthChangedListener {
        void onDisplayedMonthChanged(YearMonth displayedMonth);
    }

    private static final int WORK_BACKGROUND = Color.rgb(226, 245, 235);
    private static final int WORK_TEXT = Color.rgb(16, 101, 59);
    private static final int REST_BACKGROUND = Color.rgb(252, 229, 232);
    private static final int REST_TEXT = Color.rgb(155, 35, 51);
    private static final int TODAY_STROKE = UiKit.PURPLE;

    private final TextView monthTitle;
    private final LinearLayout calendarRows;
    private RestDayCalendarModel model;
    private OnRestDayChangedListener listener;
    private OnDisplayedMonthChangedListener monthChangedListener;

    public MonthlyRestCalendarView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        model = new RestDayCalendarModel(
                LocalDate.now(), YearMonth.now(), Collections.emptySet());

        LinearLayout navigation = new LinearLayout(context);
        navigation.setOrientation(HORIZONTAL);
        navigation.setGravity(Gravity.CENTER_VERTICAL);

        Button previous = compactButton("上月", "显示上一个月");
        previous.setOnClickListener(v -> {
            model.showPreviousMonth();
            render();
            notifyDisplayedMonthChanged();
        });
        navigation.addView(previous, fixedWidthParams(64));

        monthTitle = UiKit.text(context, "", 18, UiKit.TEXT_PRIMARY, true);
        monthTitle.setGravity(Gravity.CENTER);
        monthTitle.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        navigation.addView(monthTitle, new LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button today = compactButton("今天", "返回今天所在月份");
        today.setOnClickListener(v -> {
            model.showCurrentMonth();
            render();
            notifyDisplayedMonthChanged();
        });
        navigation.addView(today, fixedWidthParams(58));

        Button next = compactButton("下月", "显示下一个月");
        next.setOnClickListener(v -> {
            model.showNextMonth();
            render();
            notifyDisplayedMonthChanged();
        });
        navigation.addView(next, fixedWidthParams(64));
        addView(navigation);

        addView(buildWeekdayHeader());

        calendarRows = new LinearLayout(context);
        calendarRows.setOrientation(VERTICAL);
        addView(calendarRows, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView legend = UiKit.text(
                context,
                "绿色“班”：正常打卡    红色“休”：该基准日不打卡\n"
                        + "浮动跨午夜仍按原基准日期判断；过去日期仅供查看",
                12,
                UiKit.TEXT_SECONDARY,
                false
        );
        legend.setPadding(0, UiKit.dp(context, 8), 0, 0);
        legend.setContentDescription(
                "图例。绿色班表示该基准日正常自动打卡，红色休表示归属该基准日的班次不打卡。"
                        + "浮动跨午夜仍按原基准日期判断。过去日期只能查看，不能修改。");
        addView(legend);
        render();
    }

    /** Replaces all view state, useful when an Activity resumes after midnight. */
    public void bind(
            LocalDate today,
            YearMonth visibleMonth,
            Collection<Integer> restDayKeys
    ) {
        model = new RestDayCalendarModel(today, visibleMonth, restDayKeys);
        render();
    }

    /** Refreshes persisted dates without moving away from the currently viewed month. */
    public void setRestDayKeys(Collection<Integer> restDayKeys) {
        model.replaceRestDays(restDayKeys);
        render();
    }

    /** Stable Activity-facing name; calling it again also rolls back an optimistic tap. */
    public void setRestDateKeys(Set<Integer> restDateKeys) {
        setRestDayKeys(restDateKeys);
    }

    public Set<Integer> getRestDayKeys() {
        return model.getRestDayKeys();
    }

    public YearMonth getVisibleMonth() {
        return model.getVisibleMonth();
    }

    public YearMonth getDisplayedMonth() {
        return getVisibleMonth();
    }

    public void showMonth(YearMonth month) {
        model.showMonth(month);
        render();
    }

    public void setDisplayedMonth(YearMonth month) {
        showMonth(month);
    }

    public void setOnRestDayChangedListener(OnRestDayChangedListener listener) {
        this.listener = listener;
    }

    public void setOnDisplayedMonthChangedListener(
            OnDisplayedMonthChangedListener listener
    ) {
        this.monthChangedListener = listener;
    }

    private void render() {
        YearMonth month = model.getVisibleMonth();
        monthTitle.setText(month.getYear() + "年" + month.getMonthValue() + "月");
        monthTitle.setContentDescription(
                "当前显示" + month.getYear() + "年" + month.getMonthValue() + "月");
        calendarRows.removeAllViews();

        int leadingBlanks = month.atDay(1).getDayOfWeek().getValue() - 1;
        int occupied = leadingBlanks + month.lengthOfMonth();
        int weekCount = (occupied + 6) / 7;
        int day = 1;
        for (int week = 0; week < weekCount; week++) {
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(HORIZONTAL);
            for (int column = 0; column < 7; column++) {
                int position = week * 7 + column;
                if (position < leadingBlanks || day > month.lengthOfMonth()) {
                    row.addView(new View(getContext()), dayCellParams());
                } else {
                    row.addView(buildDayButton(month.atDay(day)), dayCellParams());
                    day++;
                }
            }
            calendarRows.addView(row, new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private Button buildDayButton(LocalDate date) {
        RestDayCalendarModel.DayState state = model.stateOf(date);
        boolean restDay = state == RestDayCalendarModel.DayState.REST;
        boolean today = model.isToday(date);
        boolean editable = model.isEditable(date);

        Button button = new Button(getContext());
        button.setAllCaps(false);
        String stateMark = restDay ? "休" : "班";
        button.setText(today
                ? date.getDayOfMonth() + "今\n" + stateMark
                : date.getDayOfMonth() + "\n" + stateMark);
        button.setTextSize(12);
        button.setTextColor(restDay ? REST_TEXT : WORK_TEXT);
        button.setTypeface(Typeface.DEFAULT, today ? Typeface.BOLD : Typeface.NORMAL);
        button.setGravity(Gravity.CENTER);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(UiKit.dp(getContext(), 48));
        button.setMinimumHeight(UiKit.dp(getContext(), 48));
        button.setPadding(0, 0, 0, 0);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            button.setBackgroundTintList(null);
        }
        button.setBackground(dayBackground(
                restDay ? REST_BACKGROUND : WORK_BACKGROUND,
                today
        ));
        button.setActivated(restDay);
        button.setEnabled(editable);
        button.setAlpha(editable ? 1f : 0.48f);

        String stateText = restDay ? "休息，不自动打卡" : "正常自动打卡";
        String todayText = today ? "，今天" : "";
        String actionText = editable
                ? (restDay ? "，双击恢复正常打卡" : "，双击设为休息")
                : "，过去日期，不可修改";
        button.setContentDescription(formatDateForAccessibility(date)
                + todayText + "，" + stateText + actionText);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            button.setStateDescription(stateText);
        }
        if (editable) {
            button.setOnClickListener(v -> {
                RestDayCalendarModel.DayState newState = model.toggle(date);
                boolean nowRest = newState == RestDayCalendarModel.DayState.REST;
                boolean persisted = true;
                if (listener != null) {
                    persisted = listener.onRestDayChanged(
                            RestDayCalendarModel.dateKey(date), nowRest);
                }
                if (!persisted) {
                    model.setRestDay(date, !nowRest);
                    announceForAccessibility("保存失败，日期状态没有改变");
                    render();
                    return;
                }
                announceForAccessibility(date.getMonthValue() + "月"
                        + date.getDayOfMonth() + "日状态已保存为"
                        + (nowRest ? "休息班次" : "正常班次，请同时确认页面定时状态"));
                render();
            });
        }
        return button;
    }

    private LinearLayout buildWeekdayHeader() {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        for (DayOfWeek day : DayOfWeek.values()) {
            TextView value = UiKit.text(
                    getContext(),
                    day.getDisplayName(TextStyle.SHORT, Locale.CHINA),
                    12,
                    UiKit.TEXT_SECONDARY,
                    true
            );
            value.setGravity(Gravity.CENTER);
            value.setContentDescription(day.getDisplayName(TextStyle.FULL, Locale.CHINA));
            row.addView(value, new LayoutParams(
                    0, UiKit.dp(getContext(), 34), 1));
        }
        return row;
    }

    private Button compactButton(String text, String description) {
        Button button = new Button(getContext());
        button.setAllCaps(false);
        button.setText(text);
        button.setTextSize(13);
        button.setTextColor(UiKit.PURPLE);
        button.setContentDescription(description);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(UiKit.dp(getContext(), 48));
        button.setPadding(0, 0, 0, 0);
        return button;
    }

    private LayoutParams fixedWidthParams(int widthDp) {
        return new LayoutParams(
                UiKit.dp(getContext(), widthDp), UiKit.dp(getContext(), 48));
    }

    private LayoutParams dayCellParams() {
        LayoutParams params = new LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        int margin = UiKit.dp(getContext(), 1);
        params.setMargins(margin, margin, margin, margin);
        return params;
    }

    private GradientDrawable dayBackground(int color, boolean today) {
        GradientDrawable drawable = UiKit.rounded(color, UiKit.dp(getContext(), 9));
        if (today) {
            drawable.setStroke(UiKit.dp(getContext(), 2), TODAY_STROKE);
        }
        return drawable;
    }

    private String formatDateForAccessibility(LocalDate date) {
        return date.getYear() + "年" + date.getMonthValue() + "月"
                + date.getDayOfMonth() + "日，"
                + date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.CHINA);
    }

    private void notifyDisplayedMonthChanged() {
        if (monthChangedListener != null) {
            monthChangedListener.onDisplayedMonthChanged(model.getVisibleMonth());
        }
    }
}
