package cn.daoer.attendanceassistant.automation;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pure state machine used to prevent a click acknowledgement or stale text
 * from being treated as a successful attendance punch.
 */
public final class PunchConfirmationTracker {
    public enum Decision {
        WAITING,
        CANDIDATE,
        CONFIRMED
    }

    private static final long CLICK_GRACE_MS = 300L;

    private final long stableWindowMs;
    private final Set<String> baselineEvidence = new HashSet<>();

    private long clickAt;
    private long candidateSince;
    private String freshEvidence;
    private boolean started;
    private boolean confirmed;

    public PunchConfirmationTracker(long stableWindowMs) {
        this.stableWindowMs = stableWindowMs;
    }

    public void begin(Collection<String> visibleEvidenceBeforeClick, long timestamp) {
        baselineEvidence.clear();
        if (visibleEvidenceBeforeClick != null) {
            for (String evidence : visibleEvidenceBeforeClick) {
                baselineEvidence.add(normalize(evidence));
            }
        }
        clickAt = timestamp;
        candidateSince = 0L;
        freshEvidence = null;
        started = true;
        confirmed = false;
    }

    public boolean recordFreshEvidence(String evidence, long timestamp) {
        if (!started || timestamp - clickAt < CLICK_GRACE_MS || evidence == null) {
            return false;
        }
        String normalized = normalize(evidence);
        if (normalized.isEmpty() || baselineEvidence.contains(normalized)) {
            return false;
        }
        freshEvidence = evidence.trim();
        return true;
    }

    public Decision observe(
            long timestamp,
            Collection<String> visibleEvidence,
            boolean originalPunchButtonVisible,
            boolean normalAttendanceMode
    ) {
        if (!started || confirmed) {
            return confirmed ? Decision.CONFIRMED : Decision.WAITING;
        }
        if (visibleEvidence != null) {
            for (String evidence : visibleEvidence) {
                recordFreshEvidence(evidence, timestamp);
            }
        }

        boolean hasTwoSignals = normalAttendanceMode
                && freshEvidence != null
                && !originalPunchButtonVisible;
        if (!hasTwoSignals) {
            candidateSince = 0L;
            return Decision.WAITING;
        }
        if (candidateSince == 0L) {
            candidateSince = timestamp;
            return Decision.CANDIDATE;
        }
        if (timestamp - candidateSince >= stableWindowMs) {
            confirmed = true;
            return Decision.CONFIRMED;
        }
        return Decision.CANDIDATE;
    }

    public String getFreshEvidence() {
        return freshEvidence == null ? "" : freshEvidence;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
}
