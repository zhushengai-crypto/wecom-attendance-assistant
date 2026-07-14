package cn.daoer.attendanceassistant.core;

/** Pure fail-closed restoration of the persisted rest-day calendar. */
public final class RestDayPersistencePolicy {
    private RestDayPersistencePolicy() {
    }

    public static RestDaySnapshot restore(String encodedDates) {
        try {
            return RestDaySnapshot.valid(RestDayCodec.decode(encodedDates));
        } catch (RuntimeException invalidData) {
            return RestDaySnapshot.invalid();
        }
    }
}
