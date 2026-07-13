package cn.daoer.attendanceassistant.core;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

/**
 * Plans a complete batch before filtering past or consumed items. Keeping those
 * items as collision anchors makes a delayed occurrence stable across reschedule.
 */
public final class SchedulePlanPolicy {
    public interface ConsumptionLookup {
        boolean isConsumed(int baseMinuteOfDay, int nominalDateKey);
    }

    private static final int BASE_LOOKAHEAD_DAYS = OccurrenceLedger.MAX_TOKENS + 2;

    private SchedulePlanPolicy() {
    }

    public static List<JitteredOccurrence> upcoming(
            DailySchedule schedule,
            long jitterSeed,
            long nowMillis,
            TimeZone timeZone,
            ConsumptionLookup consumptionLookup
    ) {
        return upcoming(
                schedule,
                jitterSeed,
                nowMillis,
                timeZone,
                consumptionLookup,
                Collections.emptySet()
        );
    }

    public static List<JitteredOccurrence> upcoming(
            DailySchedule schedule,
            long jitterSeed,
            long nowMillis,
            TimeZone timeZone,
            ConsumptionLookup consumptionLookup,
            Set<Integer> restDateKeys
    ) {
        List<JitteredOccurrence> empty = new ArrayList<>();
        if (schedule == null || !schedule.isEnabled() || schedule.activeCount() == 0) {
            return empty;
        }
        Set<Integer> excludedDates = restDateKeys == null
                ? Collections.emptySet()
                : new HashSet<>(restDateKeys);
        TimeZone zoneValue = timeZone == null ? TimeZone.getDefault() : timeZone;
        ZoneId zone = zoneValue.toZoneId();
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();

        List<JitteredOccurrence> rawBatch = new ArrayList<>();
        int lookaheadDays = BASE_LOOKAHEAD_DAYS + excludedDates.size();
        for (DailyTime time : schedule.getTimes()) {
            if (!time.isEnabled()) {
                continue;
            }
            for (int dayOffset = -1; dayOffset <= lookaheadDays; dayOffset++) {
                int nominalDateKey = JitteredOccurrencePolicy.dateKey(
                        today.plusDays(dayOffset));
                // A rest-day occurrence does not exist at all. Removing it before
                // collision resolution prevents a disabled day from becoming a
                // ghost anchor that delays a real work-day occurrence.
                if (excludedDates.contains(nominalDateKey)) {
                    continue;
                }
                rawBatch.add(JitteredOccurrencePolicy.occurrenceForNominalDate(
                        time.getMinuteOfDay(),
                        nominalDateKey,
                        zoneValue,
                        schedule.isJitterEnabled(),
                        schedule.getJitterMinutes(),
                        jitterSeed
                ));
            }
        }

        List<JitteredOccurrence> resolved = ScheduleCollisionPolicy.resolve(rawBatch);
        List<JitteredOccurrence> result = new ArrayList<>();
        Set<Integer> selectedBaseTimes = new HashSet<>();
        for (JitteredOccurrence occurrence : resolved) {
            if (occurrence.getTriggerAtMillis() <= nowMillis
                    || selectedBaseTimes.contains(occurrence.getBaseMinuteOfDay())) {
                continue;
            }
            if (consumptionLookup != null && consumptionLookup.isConsumed(
                    occurrence.getBaseMinuteOfDay(), occurrence.getNominalDateKey())) {
                continue;
            }
            result.add(occurrence);
            selectedBaseTimes.add(occurrence.getBaseMinuteOfDay());
            if (selectedBaseTimes.size() == schedule.activeCount()) {
                break;
            }
        }
        if (selectedBaseTimes.size() != schedule.activeCount()) {
            throw new IllegalStateException("unable to plan every enabled daily occurrence");
        }
        return result;
    }
}
