package cn.daoer.attendanceassistant.core;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Strict deterministic representation of nominal dates that must not run. */
public final class RestDayCodec {
    public static final int MAX_REST_DAYS = 2_000;

    private RestDayCodec() {
    }

    public static String encode(Set<Integer> values) {
        if (values == null) {
            throw new IllegalArgumentException("rest dates are required");
        }
        List<Integer> sorted = new ArrayList<>();
        sorted.addAll(values);
        if (sorted.size() > MAX_REST_DAYS) {
            throw new IllegalArgumentException("too many rest dates");
        }
        Collections.sort(sorted);
        StringBuilder result = new StringBuilder();
        Integer previous = null;
        for (Integer value : sorted) {
            if (value == null || !isValidDateKey(value)
                    || (previous != null && previous.equals(value))) {
                throw new IllegalArgumentException("invalid or duplicate rest date: " + value);
            }
            if (result.length() > 0) {
                result.append(';');
            }
            result.append(value);
            previous = value;
        }
        return result.toString();
    }

    public static Set<Integer> decode(String encoded) {
        if (encoded == null) {
            throw new IllegalArgumentException("encoded rest dates are required");
        }
        if (encoded.trim().isEmpty()) {
            return Collections.emptySet();
        }
        String[] entries = encoded.split(";", -1);
        if (entries.length > MAX_REST_DAYS) {
            throw new IllegalArgumentException("too many rest dates");
        }
        Set<Integer> result = new LinkedHashSet<>();
        for (String entry : entries) {
            final int dateKey;
            try {
                dateKey = Integer.parseInt(entry);
            } catch (NumberFormatException invalidNumber) {
                throw new IllegalArgumentException("invalid rest date: " + entry, invalidNumber);
            }
            if (!isValidDateKey(dateKey) || !result.add(dateKey)) {
                throw new IllegalArgumentException("invalid or duplicate rest date: " + entry);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    public static boolean isValidDateKey(int dateKey) {
        int year = dateKey / 1000;
        int dayOfYear = dateKey % 1000;
        if (year < 1970 || year > 9999 || dayOfYear < 1) {
            return false;
        }
        try {
            LocalDate.ofYearDay(year, dayOfYear);
            return true;
        } catch (DateTimeException invalidDate) {
            return false;
        }
    }
}
