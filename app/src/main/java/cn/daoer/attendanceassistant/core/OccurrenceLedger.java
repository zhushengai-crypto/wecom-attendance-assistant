package cn.daoer.attendanceassistant.core;

import android.content.Context;
import android.content.SharedPreferences;

/** Prevents the same nominal daily slot from running twice after a clock rollback. */
public final class OccurrenceLedger {
    private static final String PREFS = "delivered_schedule_occurrences";
    private static final String KEY_TOKENS = "tokens";
    public static final int MAX_TOKENS = 64;

    private final SharedPreferences preferences;

    public OccurrenceLedger(Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized boolean isConsumed(int baseMinuteOfDay, int nominalDateKey) {
        String stored = preferences.getString(KEY_TOKENS, "");
        return OccurrenceTokenPolicy.contains(stored, baseMinuteOfDay, nominalDateKey);
    }

    /** Returns false when this occurrence was already consumed. */
    public synchronized boolean markConsumed(int baseMinuteOfDay, int nominalDateKey) {
        String stored = preferences.getString(KEY_TOKENS, "");
        if (OccurrenceTokenPolicy.contains(stored, baseMinuteOfDay, nominalDateKey)) {
            return false;
        }
        String updated = OccurrenceTokenPolicy.add(
                stored, baseMinuteOfDay, nominalDateKey, MAX_TOKENS);
        if (!preferences.edit().putString(KEY_TOKENS, updated.toString()).commit()) {
            throw new IllegalStateException("unable to persist delivered occurrence");
        }
        return true;
    }

}
