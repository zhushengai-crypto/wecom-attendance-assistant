package cn.daoer.attendanceassistant.automation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class PunchConfirmationTrackerTest {
    private static final long CLICK_AT = 1000L;

    @Test
    public void clickAcceptedAloneNeverConfirms() {
        PunchConfirmationTracker tracker = tracker(Collections.emptyList());
        assertEquals(PunchConfirmationTracker.Decision.WAITING,
                tracker.observe(5000L, Collections.emptyList(), true, true));
    }

    @Test
    public void preExistingSuccessTextNeverConfirms() {
        PunchConfirmationTracker tracker = tracker(Collections.singletonList("今日已打卡"));
        assertEquals(PunchConfirmationTracker.Decision.WAITING,
                tracker.observe(5000L, Collections.singletonList("今日已打卡"), false, true));
    }

    @Test
    public void successTextWithOriginalButtonStillVisibleNeverConfirms() {
        PunchConfirmationTracker tracker = tracker(Collections.emptyList());
        assertEquals(PunchConfirmationTracker.Decision.WAITING,
                tracker.observe(5000L, Collections.singletonList("打卡成功"), true, true));
    }

    @Test
    public void outsideAttendanceModeNeverConfirms() {
        PunchConfirmationTracker tracker = tracker(Collections.emptyList());
        assertEquals(PunchConfirmationTracker.Decision.WAITING,
                tracker.observe(5000L, Collections.singletonList("打卡成功"), false, false));
    }

    @Test
    public void evidenceInsideClickGraceIsRejected() {
        PunchConfirmationTracker tracker = tracker(Collections.emptyList());
        assertFalse(tracker.recordFreshEvidence("打卡成功", CLICK_AT + 100L));
        assertEquals(PunchConfirmationTracker.Decision.WAITING,
                tracker.observe(CLICK_AT + 200L, Collections.emptyList(), false, true));
    }

    @Test
    public void twoFreshStableSignalsConfirmExactlyOnce() {
        PunchConfirmationTracker tracker = tracker(Collections.emptyList());
        assertEquals(PunchConfirmationTracker.Decision.CANDIDATE,
                tracker.observe(2000L, Arrays.asList("打卡成功"), false, true));
        assertEquals(PunchConfirmationTracker.Decision.CANDIDATE,
                tracker.observe(2500L, Arrays.asList("打卡成功"), false, true));
        assertEquals(PunchConfirmationTracker.Decision.CONFIRMED,
                tracker.observe(2800L, Arrays.asList("打卡成功"), false, true));
        assertEquals(PunchConfirmationTracker.Decision.CONFIRMED,
                tracker.observe(4000L, Arrays.asList("打卡成功"), false, true));
        assertTrue(!tracker.getFreshEvidence().isEmpty());
    }

    private PunchConfirmationTracker tracker(java.util.Collection<String> baseline) {
        PunchConfirmationTracker tracker = new PunchConfirmationTracker(700L);
        tracker.begin(baseline, CLICK_AT);
        return tracker;
    }
}
