package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import org.junit.Test;

public class RestDayCalendarModelTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 7, 13);

    @Test
    public void datesDefaultToWorkingAndUseSchedulerDateKey() {
        RestDayCalendarModel model = model(Collections.emptySet());
        LocalDate date = LocalDate.of(2026, 7, 14);

        assertEquals(RestDayCalendarModel.DayState.WORKING, model.stateOf(date));
        assertEquals(JitteredOccurrencePolicy.dateKey(date),
                RestDayCalendarModel.dateKey(date));
        assertEquals(2026195, RestDayCalendarModel.dateKey(date));
    }

    @Test
    public void oneTapMakesRestAndSecondTapRestoresWorking() {
        RestDayCalendarModel model = model(Collections.emptySet());
        LocalDate tomorrow = TODAY.plusDays(1);

        assertEquals(RestDayCalendarModel.DayState.REST, model.toggle(tomorrow));
        assertTrue(model.getRestDayKeys().contains(
                RestDayCalendarModel.dateKey(tomorrow)));

        assertEquals(RestDayCalendarModel.DayState.WORKING, model.toggle(tomorrow));
        assertFalse(model.getRestDayKeys().contains(
                RestDayCalendarModel.dateKey(tomorrow)));
    }

    @Test
    public void todayIsEditableButPastDatesAreReadOnly() {
        RestDayCalendarModel model = model(Collections.emptySet());

        assertTrue(model.isEditable(TODAY));
        assertFalse(model.isEditable(TODAY.minusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> model.toggle(TODAY.minusDays(1)));
    }

    @Test
    public void storedPastRestDayRemainsVisibleForAudit() {
        LocalDate yesterday = TODAY.minusDays(1);
        RestDayCalendarModel model = model(Collections.singleton(
                RestDayCalendarModel.dateKey(yesterday)));

        assertEquals(RestDayCalendarModel.DayState.REST, model.stateOf(yesterday));
        assertFalse(model.isEditable(yesterday));
    }

    @Test
    public void monthNavigationCrossesYearAndReturnsToToday() {
        RestDayCalendarModel model = new RestDayCalendarModel(
                TODAY, YearMonth.of(2026, 1), Collections.emptySet());

        model.showPreviousMonth();
        assertEquals(YearMonth.of(2025, 12), model.getVisibleMonth());
        model.showNextMonth();
        model.showNextMonth();
        assertEquals(YearMonth.of(2026, 2), model.getVisibleMonth());
        model.showCurrentMonth();
        assertEquals(YearMonth.of(2026, 7), model.getVisibleMonth());
    }

    @Test
    public void visibleDatesCoverLeapMonthAndSnapshotIsDefensive() {
        LocalDate rest = LocalDate.of(2028, 2, 29);
        RestDayCalendarModel model = new RestDayCalendarModel(
                TODAY,
                YearMonth.of(2028, 2),
                Arrays.asList(RestDayCalendarModel.dateKey(rest))
        );

        assertEquals(29, model.visibleDates().size());
        assertEquals(rest, model.visibleDates().get(28));
        Set<Integer> snapshot = model.getRestDayKeys();
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        assertEquals(RestDayCalendarModel.DayState.REST, model.stateOf(rest));
    }

    @Test
    public void invalidPersistedKeyIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> model(Collections.singleton(2026367)));
    }

    private RestDayCalendarModel model(Set<Integer> restDays) {
        return new RestDayCalendarModel(
                TODAY, YearMonth.from(TODAY), restDays);
    }
}
