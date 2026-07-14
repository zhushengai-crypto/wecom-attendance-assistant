package cn.daoer.attendanceassistant.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Detects alarms left over from an older schedule or jitter configuration. */
public final class ScheduleFingerprintPolicy {
    private static final long FNV_OFFSET = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    private ScheduleFingerprintPolicy() {
    }

    public static long fingerprint(DailySchedule schedule, long jitterSeed, long revision) {
        return fingerprint(schedule, jitterSeed, revision, Collections.emptySet());
    }

    public static long fingerprint(
            DailySchedule schedule,
            long jitterSeed,
            long revision,
            Set<Integer> restDateKeys
    ) {
        long hash = FNV_OFFSET;
        hash = add(hash, schedule.isEnabled() ? 1 : 0);
        hash = add(hash, schedule.isJitterEnabled() ? 1 : 0);
        hash = add(hash, schedule.getJitterMinutes());
        hash = add(hash, jitterSeed);
        hash = add(hash, revision);
        for (DailyTime time : schedule.getTimes()) {
            hash = add(hash, time.getMinuteOfDay());
            hash = add(hash, time.isEnabled() ? 1 : 0);
        }
        List<Integer> sortedRestDates = new ArrayList<>();
        if (restDateKeys != null) {
            sortedRestDates.addAll(restDateKeys);
        }
        Collections.sort(sortedRestDates);
        hash = add(hash, sortedRestDates.size());
        for (Integer dateKey : sortedRestDates) {
            if (dateKey == null || !RestDayCodec.isValidDateKey(dateKey)) {
                throw new IllegalArgumentException("invalid rest date in fingerprint");
            }
            hash = add(hash, dateKey);
        }
        return hash;
    }

    private static long add(long hash, long value) {
        for (int index = 0; index < Long.BYTES; index++) {
            hash ^= value & 0xffL;
            hash *= FNV_PRIME;
            value >>>= 8;
        }
        return hash;
    }
}
