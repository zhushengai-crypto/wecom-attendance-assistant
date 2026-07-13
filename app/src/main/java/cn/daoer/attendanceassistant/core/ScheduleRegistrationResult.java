package cn.daoer.attendanceassistant.core;

/** Observable result of reconciling the persisted schedule with AlarmManager. */
public final class ScheduleRegistrationResult {
    public enum State {
        COMPLETE,
        INACTIVE,
        PERMISSION_REQUIRED,
        REST_DATA_INVALID,
        SYSTEM_UNAVAILABLE,
        PARTIAL_FAILURE
    }

    private final State state;
    private final int expectedCount;
    private final int registeredCount;

    public ScheduleRegistrationResult(State state, int expectedCount, int registeredCount) {
        if (state == null || expectedCount < 0 || registeredCount < 0
                || registeredCount > expectedCount) {
            throw new IllegalArgumentException("invalid schedule registration result");
        }
        this.state = state;
        this.expectedCount = expectedCount;
        this.registeredCount = registeredCount;
    }

    public State getState() {
        return state;
    }

    public int getExpectedCount() {
        return expectedCount;
    }

    public int getRegisteredCount() {
        return registeredCount;
    }

    public boolean isReconciled() {
        return state == State.COMPLETE || state == State.INACTIVE;
    }
}
