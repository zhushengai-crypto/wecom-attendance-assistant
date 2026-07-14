package cn.daoer.attendanceassistant.core;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Immutable validated rest-day configuration loaded from persistent storage. */
public final class RestDaySnapshot {
    private final boolean valid;
    private final Set<Integer> dateKeys;

    private RestDaySnapshot(boolean valid, Set<Integer> dateKeys) {
        this.valid = valid;
        this.dateKeys = Collections.unmodifiableSet(new LinkedHashSet<>(dateKeys));
    }

    public static RestDaySnapshot valid(Set<Integer> dateKeys) {
        Set<Integer> copy = dateKeys == null
                ? Collections.emptySet()
                : new LinkedHashSet<>(dateKeys);
        // Round-trip through the strict codec so callers cannot construct a
        // snapshot containing an impossible or unbounded nominal date set.
        return new RestDaySnapshot(true, RestDayCodec.decode(RestDayCodec.encode(copy)));
    }

    public static RestDaySnapshot invalid() {
        return new RestDaySnapshot(false, Collections.emptySet());
    }

    public boolean isValid() {
        return valid;
    }

    public boolean isRestDay(int nominalDateKey) {
        return valid && dateKeys.contains(nominalDateKey);
    }

    public Set<Integer> getDateKeys() {
        return dateKeys;
    }
}
