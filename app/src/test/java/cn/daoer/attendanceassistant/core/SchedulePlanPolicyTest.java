package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.time.LocalDate;

import org.junit.Test;

public class SchedulePlanPolicyTest {
    private static final TimeZone SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");

    @Test
    public void consumedAnchorKeepsLaterCollisionDelayAfterReschedule() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(8, 0, true),
                DailyTime.of(8, 1, true)
        ));
        Set<String> consumed = new HashSet<>();
        SchedulePlanPolicy.ConsumptionLookup lookup = (base, date) ->
                consumed.contains(base + "@" + date);

        List<JitteredOccurrence> initial = SchedulePlanPolicy.upcoming(
                schedule, 1L, time(SHANGHAI, 2026, Calendar.JULY, 13, 7, 59, 0),
                SHANGHAI, lookup);
        assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 13, 8, 0, 0),
                find(initial, 8 * 60).getTriggerAtMillis());
        assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 13, 8, 3, 0),
                find(initial, 8 * 60 + 1).getTriggerAtMillis());

        consumed.add((8 * 60) + "@2026194");
        for (int second : new int[]{30, 90}) {
            List<JitteredOccurrence> replanned = SchedulePlanPolicy.upcoming(
                    schedule, 1L,
                    time(SHANGHAI, 2026, Calendar.JULY, 13, 8, 0, second),
                    SHANGHAI, lookup);
            JitteredOccurrence later = find(replanned, 8 * 60 + 1);
            assertEquals(2026194, later.getNominalDateKey());
            assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 13, 8, 3, 0),
                    later.getTriggerAtMillis());
        }
    }

    @Test
    public void dstDelayedOccurrenceSurvivesReplanAfterRawTime() {
        TimeZone newYork = TimeZone.getTimeZone("America/New_York");
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(2, 30, true),
                DailyTime.of(3, 30, true)
        ));
        long now = time(newYork, 2026, Calendar.MARCH, 8, 3, 31, 0);
        List<JitteredOccurrence> planned = SchedulePlanPolicy.upcoming(
                schedule, 1L, now, newYork, (base, date) -> false);
        JitteredOccurrence later = find(planned, 3 * 60 + 30);
        assertEquals(2026067, later.getNominalDateKey());
        assertEquals(time(newYork, 2026, Calendar.MARCH, 8, 3, 33, 0),
                later.getTriggerAtMillis());
        assertEquals(3, later.getSafetyDelayMinutes());
    }

    @Test
    public void restDayRemovesEverySlotAndRestoringItKeepsStableJitter() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(8, 0, true),
                DailyTime.of(12, 0, true),
                DailyTime.of(13, 30, true),
                DailyTime.of(18, 5, true)
        ), true, 5);
        int restDate = 2026195;
        Set<Integer> restDays = new HashSet<>(Arrays.asList(restDate));
        long now = time(SHANGHAI, 2026, Calendar.JULY, 14, 0, 0, 0);

        List<JitteredOccurrence> skipped = SchedulePlanPolicy.upcoming(
                schedule, 778899L, now, SHANGHAI, (base, date) -> false, restDays);
        assertEquals(4, skipped.size());
        for (JitteredOccurrence occurrence : skipped) {
            assertEquals(2026196, occurrence.getNominalDateKey());
        }

        List<JitteredOccurrence> restored = SchedulePlanPolicy.upcoming(
                schedule, 778899L, now, SHANGHAI,
                (base, date) -> false, new HashSet<>());
        assertEquals(4, restored.size());
        for (JitteredOccurrence occurrence : restored) {
            assertEquals(restDate, occurrence.getNominalDateKey());
            JitteredOccurrence expected = JitteredOccurrencePolicy.occurrenceForNominalDate(
                    occurrence.getBaseMinuteOfDay(), restDate, SHANGHAI,
                    true, 5, 778899L);
            assertEquals(expected.getOffsetMinutes(), occurrence.getOffsetMinutes());
        }
    }

    @Test
    public void moreThanSixtySixConsecutiveRestDaysStillFindsNextWorkDay() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(9, 0, true)
        ));
        LocalDate firstRest = LocalDate.of(2026, 7, 14);
        Set<Integer> restDays = new HashSet<>();
        for (int offset = 0; offset < 100; offset++) {
            restDays.add(JitteredOccurrencePolicy.dateKey(firstRest.plusDays(offset)));
        }

        List<JitteredOccurrence> planned = SchedulePlanPolicy.upcoming(
                schedule,
                1L,
                time(SHANGHAI, 2026, Calendar.JULY, 14, 0, 0, 0),
                SHANGHAI,
                (base, date) -> false,
                restDays
        );
        assertEquals(JitteredOccurrencePolicy.dateKey(firstRest.plusDays(100)),
                planned.get(0).getNominalDateKey());
    }

    @Test
    public void restOccurrenceIsRemovedBeforeCollisionResolution() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(0, 0, true),
                DailyTime.of(23, 59, true)
        ));
        Set<Integer> restDays = new HashSet<>(Arrays.asList(2026194));
        long midnight = time(SHANGHAI, 2026, Calendar.JULY, 14, 0, 0, 0);

        List<JitteredOccurrence> planned = SchedulePlanPolicy.upcoming(
                schedule, 1L, midnight - 60_000L, SHANGHAI,
                (base, date) -> false, restDays);
        JitteredOccurrence workMidnight = find(planned, 0);
        assertEquals(2026195, workMidnight.getNominalDateKey());
        assertEquals(midnight, workMidnight.getTriggerAtMillis());
        assertEquals(0, workMidnight.getSafetyDelayMinutes());
    }

    @Test
    public void crossMidnightRestDecisionUsesNominalDateInBothDirections() {
        int earlyBase = 5;
        int restNominalDate = 2026195;
        long negativeSeed = seedForOffset(restNominalDate, earlyBase, 10, -10);
        DailySchedule earlySchedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(0, 5, true)
        ), true, 10);
        List<JitteredOccurrence> skipped = SchedulePlanPolicy.upcoming(
                earlySchedule,
                negativeSeed,
                time(SHANGHAI, 2026, Calendar.JULY, 13, 23, 50, 0),
                SHANGHAI,
                (base, date) -> false,
                new HashSet<>(Arrays.asList(restNominalDate))
        );
        assertEquals(2026196, skipped.get(0).getNominalDateKey());

        int lateBase = 23 * 60 + 55;
        int workingNominalDate = 2026194;
        long positiveSeed = seedForOffset(workingNominalDate, lateBase, 10, 10);
        DailySchedule lateSchedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(23, 55, true)
        ), true, 10);
        List<JitteredOccurrence> allowed = SchedulePlanPolicy.upcoming(
                lateSchedule,
                positiveSeed,
                time(SHANGHAI, 2026, Calendar.JULY, 13, 23, 50, 0),
                SHANGHAI,
                (base, date) -> false,
                new HashSet<>(Arrays.asList(2026195))
        );
        assertEquals(workingNominalDate, allowed.get(0).getNominalDateKey());
        assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 14, 0, 5, 0),
                allowed.get(0).getTriggerAtMillis());
    }

    @Test
    public void springDstNormalizationCannotResurrectRestDayOccurrences() {
        TimeZone newYork = TimeZone.getTimeZone("America/New_York");
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(2, 30, true),
                DailyTime.of(3, 30, true)
        ));
        Set<Integer> restDays = new HashSet<>(Arrays.asList(2026067));

        List<JitteredOccurrence> planned = SchedulePlanPolicy.upcoming(
                schedule,
                1L,
                time(newYork, 2026, Calendar.MARCH, 8, 0, 0, 0),
                newYork,
                (base, date) -> false,
                restDays
        );
        assertEquals(2, planned.size());
        assertEquals(2026068, find(planned, 2 * 60 + 30).getNominalDateKey());
        assertEquals(2026068, find(planned, 3 * 60 + 30).getNominalDateKey());
    }

    private JitteredOccurrence find(List<JitteredOccurrence> values, int baseMinute) {
        for (JitteredOccurrence value : values) {
            if (value.getBaseMinuteOfDay() == baseMinute) {
                return value;
            }
        }
        assertNotNull("missing base minute " + baseMinute, null);
        return null;
    }

    private long time(
            TimeZone zone,
            int year,
            int month,
            int day,
            int hour,
            int minute,
            int second
    ) {
        Calendar value = Calendar.getInstance(zone);
        value.clear();
        value.set(year, month, day, hour, minute, second);
        return value.getTimeInMillis();
    }

    private long seedForOffset(int dateKey, int baseMinute, int radius, int wanted) {
        for (long seed = 0; seed < 100_000L; seed++) {
            if (DeterministicJitterPolicy.offsetMinutes(
                    seed, dateKey, baseMinute, true, radius) == wanted) {
                return seed;
            }
        }
        throw new AssertionError("no seed found");
    }
}
