package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;

import java.util.Calendar;
import java.util.TimeZone;

import org.junit.Test;

public class JitteredOccurrencePolicyTest {
    private static final TimeZone SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");

    @Test
    public void disabledModeMatchesBaseDailyTime() {
        long now = time(SHANGHAI, 2026, Calendar.JULY, 13, 17, 0);
        JitteredOccurrence occurrence = JitteredOccurrencePolicy.nextOccurrence(
                18 * 60 + 5, now, SHANGHAI, false, 5, 123L);
        assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 13, 18, 5),
                occurrence.getTriggerAtMillis());
        assertEquals(0, occurrence.getOffsetMinutes());
    }

    @Test
    public void tomorrowEarlySlotCanJitterIntoTonight() {
        int base = 5;
        int tomorrowKey = 2026195;
        long seed = seedForOffset(tomorrowKey, base, 10, -10);
        long now = time(SHANGHAI, 2026, Calendar.JULY, 13, 23, 50);
        JitteredOccurrence occurrence = JitteredOccurrencePolicy.nextOccurrence(
                base, now, SHANGHAI, true, 10, seed);
        assertEquals(tomorrowKey, occurrence.getNominalDateKey());
        assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 13, 23, 55),
                occurrence.getTriggerAtMillis());
    }

    @Test
    public void yesterdayLateSlotCanJitterIntoToday() {
        int base = 23 * 60 + 55;
        int yesterdayKey = 2026194;
        long seed = seedForOffset(yesterdayKey, base, 10, 10);
        long now = time(SHANGHAI, 2026, Calendar.JULY, 14, 0, 1);
        JitteredOccurrence occurrence = JitteredOccurrencePolicy.nextOccurrence(
                base, now, SHANGHAI, true, 10, seed);
        assertEquals(yesterdayKey, occurrence.getNominalDateKey());
        assertEquals(time(SHANGHAI, 2026, Calendar.JULY, 14, 0, 5),
                occurrence.getTriggerAtMillis());
    }

    @Test
    public void exactTriggerIsConsumedAndRollsToNextNominalDay() {
        int base = 18 * 60 + 5;
        long seed = 55L;
        JitteredOccurrence today = JitteredOccurrencePolicy.occurrenceForNominalDate(
                base, 2026194, SHANGHAI, true, 5, seed);
        JitteredOccurrence next = JitteredOccurrencePolicy.nextOccurrence(
                base, today.getTriggerAtMillis(), SHANGHAI, true, 5, seed);
        assertEquals(2026195, next.getNominalDateKey());
    }

    @Test
    public void dstGapNormalizesOnlyThatNominalOccurrence() {
        TimeZone newYork = TimeZone.getTimeZone("America/New_York");
        JitteredOccurrence gap = JitteredOccurrencePolicy.occurrenceForNominalDate(
                2 * 60 + 30, 2026067, newYork, false, 5, 1L);
        assertEquals(time(newYork, 2026, Calendar.MARCH, 8, 3, 30),
                gap.getTriggerAtMillis());
        JitteredOccurrence normal = JitteredOccurrencePolicy.occurrenceForNominalDate(
                2 * 60 + 30, 2026068, newYork, false, 5, 1L);
        assertEquals(time(newYork, 2026, Calendar.MARCH, 9, 2, 30),
                normal.getTriggerAtMillis());
    }

    @Test
    public void crossYearOccurrenceKeepsCorrectNominalDate() {
        long now = time(SHANGHAI, 2026, Calendar.DECEMBER, 31, 23, 59);
        JitteredOccurrence next = JitteredOccurrencePolicy.nextOccurrence(
                5, now, SHANGHAI, false, 5, 1L);
        assertEquals(2027001, next.getNominalDateKey());
        assertEquals(time(SHANGHAI, 2027, Calendar.JANUARY, 1, 0, 5),
                next.getTriggerAtMillis());
    }

    @Test
    public void earlyNewYearSlotCanJitterIntoPreviousYear() {
        int base = 5;
        int nominalDate = 2027001;
        long seed = seedForOffset(nominalDate, base, 10, -10);
        JitteredOccurrence occurrence = JitteredOccurrencePolicy.occurrenceForNominalDate(
                base, nominalDate, SHANGHAI, true, 10, seed);
        assertEquals(nominalDate, occurrence.getNominalDateKey());
        assertEquals(time(SHANGHAI, 2026, Calendar.DECEMBER, 31, 23, 55),
                occurrence.getTriggerAtMillis());
    }

    private long seedForOffset(int dateKey, int baseMinute, int radius, int wanted) {
        for (long seed = 0; seed < 100_000L; seed++) {
            if (DeterministicJitterPolicy.offsetMinutes(
                    seed, dateKey, baseMinute, true, radius) == wanted) {
                return seed;
            }
        }
        throw new AssertionError("no deterministic seed found for offset " + wanted);
    }

    private long time(TimeZone zone, int year, int month, int day, int hour, int minute) {
        Calendar value = Calendar.getInstance(zone);
        value.clear();
        value.set(year, month, day, hour, minute, 0);
        return value.getTimeInMillis();
    }
}
