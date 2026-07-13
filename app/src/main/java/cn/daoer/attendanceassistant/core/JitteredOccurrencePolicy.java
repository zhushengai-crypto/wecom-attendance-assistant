package cn.daoer.attendanceassistant.core;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.TimeZone;

/** Date/DST-safe occurrence calculation for daily schedules with optional jitter. */
public final class JitteredOccurrencePolicy {
    private JitteredOccurrencePolicy() {
    }

    public static JitteredOccurrence nextOccurrence(
            int baseMinuteOfDay,
            long nowMillis,
            TimeZone timeZone,
            boolean jitterEnabled,
            int radiusMinutes,
            long seed
    ) {
        validateBaseMinute(baseMinuteOfDay);
        TimeZone zoneValue = timeZone == null ? TimeZone.getDefault() : timeZone;
        ZoneId zone = zoneValue.toZoneId();
        LocalDate localDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();

        JitteredOccurrence best = null;
        // Yesterday is required when a late nominal slot jitters across midnight.
        // Tomorrow is required when an early nominal slot jitters into tonight.
        for (int dayOffset = -1; dayOffset <= 3; dayOffset++) {
            LocalDate nominalDate = localDate.plusDays(dayOffset);
            int dateKey = dateKey(nominalDate);
            JitteredOccurrence candidate = occurrenceForNominalDate(
                    baseMinuteOfDay,
                    dateKey,
                    zoneValue,
                    jitterEnabled,
                    radiusMinutes,
                    seed
            );
            if (candidate.getTriggerAtMillis() > nowMillis
                    && (best == null
                    || candidate.getTriggerAtMillis() < best.getTriggerAtMillis())) {
                best = candidate;
            }
        }
        if (best == null) {
            throw new IllegalStateException("unable to compute next jittered occurrence");
        }
        return best;
    }

    public static JitteredOccurrence occurrenceForNominalDate(
            int baseMinuteOfDay,
            int nominalDateKey,
            TimeZone timeZone,
            boolean jitterEnabled,
            int radiusMinutes,
            long seed
    ) {
        validateBaseMinute(baseMinuteOfDay);
        TimeZone zoneValue = timeZone == null ? TimeZone.getDefault() : timeZone;
        int year = nominalDateKey / 1000;
        int dayOfYear = nominalDateKey % 1000;
        LocalDate nominalDate = LocalDate.ofYearDay(year, dayOfYear);

        int offset = DeterministicJitterPolicy.offsetMinutes(
                seed,
                nominalDateKey,
                baseMinuteOfDay,
                jitterEnabled,
                radiusMinutes
        );
        LocalDateTime effectiveLocalTime = nominalDate
                .atTime(baseMinuteOfDay / 60, baseMinuteOfDay % 60)
                .plusMinutes(offset);
        ZonedDateTime effective = effectiveLocalTime
                .atZone(zoneValue.toZoneId())
                .withEarlierOffsetAtOverlap();
        return new JitteredOccurrence(
                nominalDateKey,
                baseMinuteOfDay,
                offset,
                effective.toInstant().toEpochMilli()
        );
    }

    public static int dateKey(Calendar calendar) {
        return calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR);
    }

    public static int dateKey(LocalDate date) {
        return date.getYear() * 1000 + date.getDayOfYear();
    }

    private static void validateBaseMinute(int baseMinuteOfDay) {
        if (baseMinuteOfDay < 0 || baseMinuteOfDay >= DailyTime.MINUTES_PER_DAY) {
            throw new IllegalArgumentException("baseMinuteOfDay out of range: " + baseMinuteOfDay);
        }
    }
}
