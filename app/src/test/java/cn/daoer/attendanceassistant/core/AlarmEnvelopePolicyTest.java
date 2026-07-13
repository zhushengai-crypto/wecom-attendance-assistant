package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TimeZone;

import org.junit.Test;

public class AlarmEnvelopePolicyTest {
    private static final TimeZone SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");
    private static final int BASE = 18 * 60 + 5;
    private static final long SEED = 778899L;
    private static final long REVISION = 12L;

    @Test
    public void validCurrentEnvelopeIsAccepted() {
        DailySchedule schedule = schedule(true, 5);
        JitteredOccurrence occurrence = occurrence(schedule);
        assertTrue(valid(schedule, occurrence, REVISION,
                occurrence.getTriggerAtMillis() + 2 * 60_000L));
    }

    @Test
    public void changedRangeOrRevisionRejectsOldAlarm() {
        DailySchedule original = schedule(true, 5);
        JitteredOccurrence occurrence = occurrence(original);
        assertFalse(valid(schedule(true, 10), occurrence, REVISION,
                occurrence.getTriggerAtMillis()));
        assertFalse(AlarmEnvelopePolicy.isValid(
                original,
                BASE,
                occurrence.getNominalDateKey(),
                occurrence.getOffsetMinutes(),
                0,
                occurrence.getTriggerAtMillis(),
                ScheduleFingerprintPolicy.fingerprint(original, SEED, REVISION),
                SEED,
                REVISION + 1,
                occurrence.getTriggerAtMillis(),
                SHANGHAI));
    }

    @Test
    public void disabledRandomRejectsOldNonZeroOffsetEnvelope() {
        DailySchedule randomized = schedule(true, 5);
        JitteredOccurrence occurrence = occurrence(randomized);
        DailySchedule fixed = schedule(false, 5);
        assertFalse(valid(fixed, occurrence, REVISION,
                occurrence.getTriggerAtMillis()));
    }

    @Test
    public void earlyOrVeryLateDeliveryIsRejected() {
        DailySchedule schedule = schedule(true, 5);
        JitteredOccurrence occurrence = occurrence(schedule);
        assertFalse(valid(schedule, occurrence, REVISION,
                occurrence.getTriggerAtMillis() - 1));
        assertFalse(valid(schedule, occurrence, REVISION,
                occurrence.getTriggerAtMillis() + AlarmEnvelopePolicy.MAX_LATE_MILLIS + 1));
    }

    @Test
    public void masterOffDisabledSlotAndDeletedSlotAreRejected() {
        DailySchedule active = schedule(true, 5);
        JitteredOccurrence occurrence = occurrence(active);
        DailySchedule masterOff = active.withEnabled(false);
        assertFalse(valid(masterOff, occurrence, REVISION, occurrence.getTriggerAtMillis()));

        DailySchedule disabledSlot = active.replace(
                BASE, DailyTime.of(18, 5, false));
        assertFalse(valid(disabledSlot, occurrence, REVISION, occurrence.getTriggerAtMillis()));

        DailySchedule deletedSlot = active.remove(BASE).withEnabled(true);
        assertFalse(valid(deletedSlot, occurrence, REVISION, occurrence.getTriggerAtMillis()));
    }

    @Test
    public void crossMidnightEnvelopeUsesNominalDateNotWallClockDate() {
        int base = 5;
        int nominalDate = 2026195;
        long crossSeed = seedForOffset(nominalDate, base, 10, -10);
        DailySchedule schedule = new DailySchedule(
                true, Arrays.asList(DailyTime.of(0, 5, true)), true, 10);
        JitteredOccurrence occurrence = JitteredOccurrencePolicy.occurrenceForNominalDate(
                base, nominalDate, SHANGHAI, true, 10, crossSeed);
        long fingerprint = ScheduleFingerprintPolicy.fingerprint(
                schedule, crossSeed, REVISION);
        assertTrue(AlarmEnvelopePolicy.isValid(
                schedule,
                base,
                nominalDate,
                -10,
                0,
                occurrence.getTriggerAtMillis(),
                fingerprint,
                crossSeed,
                REVISION,
                occurrence.getTriggerAtMillis(),
                SHANGHAI));
    }

    @Test
    public void nominalRestDateRejectsCrossMidnightEnvelope() {
        int base = 5;
        int nominalDate = 2026195;
        long crossSeed = seedForOffset(nominalDate, base, 10, -10);
        DailySchedule schedule = new DailySchedule(
                true, Arrays.asList(DailyTime.of(0, 5, true)), true, 10);
        JitteredOccurrence occurrence = JitteredOccurrencePolicy.occurrenceForNominalDate(
                base, nominalDate, SHANGHAI, true, 10, crossSeed);
        Set<Integer> restDays = Collections.singleton(nominalDate);
        long fingerprint = ScheduleFingerprintPolicy.fingerprint(
                schedule, crossSeed, REVISION, restDays);

        assertFalse(AlarmEnvelopePolicy.isValid(
                schedule,
                base,
                nominalDate,
                -10,
                0,
                occurrence.getTriggerAtMillis(),
                fingerprint,
                crossSeed,
                REVISION,
                occurrence.getTriggerAtMillis(),
                SHANGHAI,
                restDays));
    }

    @Test
    public void tamperedOffsetTriggerOrNominalDateIsRejected() {
        DailySchedule schedule = schedule(true, 5);
        JitteredOccurrence occurrence = occurrence(schedule);
        long fingerprint = ScheduleFingerprintPolicy.fingerprint(schedule, SEED, REVISION);
        assertFalse(AlarmEnvelopePolicy.isValid(schedule, BASE,
                occurrence.getNominalDateKey(), occurrence.getOffsetMinutes() + 1, 0,
                occurrence.getTriggerAtMillis(), fingerprint, SEED, REVISION,
                occurrence.getTriggerAtMillis(), SHANGHAI));
        assertFalse(AlarmEnvelopePolicy.isValid(schedule, BASE,
                occurrence.getNominalDateKey(), occurrence.getOffsetMinutes(), 0,
                occurrence.getTriggerAtMillis() + 60_000L, fingerprint, SEED, REVISION,
                occurrence.getTriggerAtMillis(), SHANGHAI));
        assertFalse(AlarmEnvelopePolicy.isValid(schedule, BASE,
                2026195, occurrence.getOffsetMinutes(), 0, occurrence.getTriggerAtMillis(),
                fingerprint, SEED, REVISION, occurrence.getTriggerAtMillis(), SHANGHAI));
    }

    @Test
    public void boundedCollisionSafetyDelayIsAcceptedAndTamperingIsRejected() {
        DailySchedule schedule = new DailySchedule(true, Arrays.asList(
                DailyTime.of(18, 5, true),
                DailyTime.of(20, 0, true)
        ), true, 5);
        JitteredOccurrence raw = JitteredOccurrencePolicy.occurrenceForNominalDate(
                BASE, 2026194, SHANGHAI, true, 5, SEED);
        JitteredOccurrence delayed = new JitteredOccurrence(
                raw.getNominalDateKey(), raw.getBaseMinuteOfDay(), raw.getOffsetMinutes(),
                raw.getTriggerAtMillis() + 3 * 60_000L, 3);
        long fingerprint = ScheduleFingerprintPolicy.fingerprint(schedule, SEED, REVISION);
        assertTrue(AlarmEnvelopePolicy.isValid(
                schedule, BASE, delayed.getNominalDateKey(), delayed.getOffsetMinutes(), 3,
                delayed.getTriggerAtMillis(), fingerprint, SEED, REVISION,
                delayed.getTriggerAtMillis(), SHANGHAI));
        assertFalse(AlarmEnvelopePolicy.isValid(
                schedule, BASE, delayed.getNominalDateKey(), delayed.getOffsetMinutes(), 4,
                delayed.getTriggerAtMillis(), fingerprint, SEED, REVISION,
                delayed.getTriggerAtMillis(), SHANGHAI));
    }

    private boolean valid(
            DailySchedule schedule,
            JitteredOccurrence occurrence,
            long revision,
            long receivedAt
    ) {
        return AlarmEnvelopePolicy.isValid(
                schedule,
                BASE,
                occurrence.getNominalDateKey(),
                occurrence.getOffsetMinutes(),
                occurrence.getSafetyDelayMinutes(),
                occurrence.getTriggerAtMillis(),
                ScheduleFingerprintPolicy.fingerprint(schedule, SEED, REVISION),
                SEED,
                revision,
                receivedAt,
                SHANGHAI
        );
    }

    private JitteredOccurrence occurrence(DailySchedule schedule) {
        return JitteredOccurrencePolicy.occurrenceForNominalDate(
                BASE,
                2026194,
                SHANGHAI,
                schedule.isJitterEnabled(),
                schedule.getJitterMinutes(),
                SEED
        );
    }

    private DailySchedule schedule(boolean jitter, int radius) {
        return new DailySchedule(true,
                Arrays.asList(DailyTime.of(18, 5, true)), jitter, radius);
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
