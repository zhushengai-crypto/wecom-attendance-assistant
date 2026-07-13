package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScheduleRegistrationResultTest {
    @Test
    public void onlyCompleteOrIntentionallyInactiveStatesAreReconciled() {
        assertTrue(result(ScheduleRegistrationResult.State.COMPLETE, 4, 4)
                .isReconciled());
        assertTrue(result(ScheduleRegistrationResult.State.INACTIVE, 0, 0)
                .isReconciled());
        assertFalse(result(ScheduleRegistrationResult.State.PERMISSION_REQUIRED, 4, 0)
                .isReconciled());
        assertFalse(result(ScheduleRegistrationResult.State.PARTIAL_FAILURE, 4, 3)
                .isReconciled());
    }

    @Test
    public void impossibleCountsAreRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                result(ScheduleRegistrationResult.State.COMPLETE, 3, 4));
    }

    private ScheduleRegistrationResult result(
            ScheduleRegistrationResult.State state,
            int expected,
            int registered
    ) {
        return new ScheduleRegistrationResult(state, expected, registered);
    }
}
