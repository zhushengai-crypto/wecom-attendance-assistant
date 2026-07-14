package cn.daoer.attendanceassistant.core;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure state model for the monthly rest-day editor.
 *
 * <p>Every date is a working day unless its nominal-date key is present in the
 * rest-day set. Keys deliberately use the scheduler's existing yyyyDDD format,
 * so an occurrence can be filtered directly with {@code getNominalDateKey()}.
 * Past dates remain visible for audit purposes but cannot be changed.</p>
 */
public final class RestDayCalendarModel {
    public enum DayState {
        WORKING,
        REST
    }

    private final LocalDate today;
    private final Set<Integer> restDayKeys = new HashSet<>();
    private YearMonth visibleMonth;

    public RestDayCalendarModel(
            LocalDate today,
            YearMonth visibleMonth,
            Collection<Integer> restDayKeys
    ) {
        if (today == null) {
            throw new IllegalArgumentException("today is required");
        }
        this.today = today;
        this.visibleMonth = visibleMonth == null ? YearMonth.from(today) : visibleMonth;
        replaceRestDays(restDayKeys);
    }

    public LocalDate getToday() {
        return today;
    }

    public YearMonth getVisibleMonth() {
        return visibleMonth;
    }

    public void showMonth(YearMonth month) {
        if (month == null) {
            throw new IllegalArgumentException("month is required");
        }
        visibleMonth = month;
    }

    public void showPreviousMonth() {
        visibleMonth = visibleMonth.minusMonths(1);
    }

    public void showNextMonth() {
        visibleMonth = visibleMonth.plusMonths(1);
    }

    public void showCurrentMonth() {
        visibleMonth = YearMonth.from(today);
    }

    public boolean isToday(LocalDate date) {
        return today.equals(requireDate(date));
    }

    public boolean isEditable(LocalDate date) {
        return !requireDate(date).isBefore(today);
    }

    public DayState stateOf(LocalDate date) {
        return restDayKeys.contains(dateKey(requireDate(date)))
                ? DayState.REST
                : DayState.WORKING;
    }

    /**
     * Sets a date to rest/working and returns whether the stored state changed.
     * Past dates are read-only and are rejected instead of silently changing.
     */
    public boolean setRestDay(LocalDate date, boolean restDay) {
        LocalDate value = requireDate(date);
        if (!isEditable(value)) {
            throw new IllegalArgumentException("past dates are read-only: " + value);
        }
        int key = dateKey(value);
        return restDay ? restDayKeys.add(key) : restDayKeys.remove(key);
    }

    public DayState toggle(LocalDate date) {
        LocalDate value = requireDate(date);
        boolean makeRest = stateOf(value) != DayState.REST;
        setRestDay(value, makeRest);
        return makeRest ? DayState.REST : DayState.WORKING;
    }

    public void replaceRestDays(Collection<Integer> keys) {
        Set<Integer> validated = new HashSet<>();
        if (keys != null) {
            for (Integer key : keys) {
                if (key == null) {
                    throw new IllegalArgumentException("rest-day key cannot be null");
                }
                dateFromKey(key);
                validated.add(key);
            }
        }
        restDayKeys.clear();
        restDayKeys.addAll(validated);
    }

    public Set<Integer> getRestDayKeys() {
        return Collections.unmodifiableSet(new HashSet<>(restDayKeys));
    }

    public List<LocalDate> visibleDates() {
        List<LocalDate> result = new ArrayList<>();
        for (int day = 1; day <= visibleMonth.lengthOfMonth(); day++) {
            result.add(visibleMonth.atDay(day));
        }
        return Collections.unmodifiableList(result);
    }

    public static int dateKey(LocalDate date) {
        return JitteredOccurrencePolicy.dateKey(requireDate(date));
    }

    public static LocalDate dateFromKey(int dateKey) {
        int year = dateKey / 1000;
        int dayOfYear = dateKey % 1000;
        try {
            return LocalDate.ofYearDay(year, dayOfYear);
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("invalid rest-day key: " + dateKey, invalid);
        }
    }

    private static LocalDate requireDate(LocalDate date) {
        if (date == null) {
            throw new IllegalArgumentException("date is required");
        }
        return date;
    }
}
