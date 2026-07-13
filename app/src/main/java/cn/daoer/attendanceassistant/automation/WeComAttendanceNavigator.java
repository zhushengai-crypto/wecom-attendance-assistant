package cn.daoer.attendanceassistant.automation;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import cn.daoer.attendanceassistant.core.AuditLogStore;

public class WeComAttendanceNavigator {
    public interface AutomationCallback {
        boolean onNavigationTapRequested(String label, Rect screenBounds, String nodeDescription);
        boolean onPunchRequested(String buttonText, Rect screenBounds, String nodeDescription);
        void onPunchNodeActionAccepted(String buttonText, String nodeDescription);
        void onFinished(String evidence);
    }

    private static final String[] SUCCESS_TEXTS = AttendanceResultPolicy.successTexts();
    private static final String[] NORMAL_READY_TEXTS = {
            "你已在打卡范围内",
            "打卡范围内"
    };
    private static final String[] WORKBENCH_TEXTS = {"工作台", "Workbench"};
    private static final String[] ATTENDANCE_ENTRY_TEXTS = {
            "考勤打卡", "上下班打卡", "打卡", "考勤", "Attendance"
    };
    private static final String NORMAL_TAB_TEXT = "上下班打卡";
    private static final long NAVIGATION_INTERVAL_MS = 1400L;
    private static final long TAB_RETRY_MS = 1800L;
    private static final long PUNCH_RETRY_MS = 3000L;
    // Let the ordinary attendance page settle before pressing the final button.
    private static final long NORMAL_PAGE_STABLE_MS = 2500L;
    private static final long SUCCESS_STABLE_MS = 700L;
    private static final int MAX_TAB_ATTEMPTS = 2;
    private static final int MAX_PUNCH_ATTEMPTS = 2;

    private final AuditLogStore logs;
    private final AutomationCallback callback;
    private final PunchConfirmationTracker confirmationTracker =
            new PunchConfirmationTracker(SUCCESS_STABLE_MS);

    private long lastNavigationAt;
    private String lastNavigationText = "";
    private long normalTabRequestedAt;
    private int normalTabAttempts;
    private int punchAttempts;
    private long punchRequestedAt;
    private boolean punchRequested;
    private boolean punchGestureCompleted;
    private boolean punchRetryExhaustedLogged;
    private boolean relativePunchTarget;
    private long relativePunchReadyAt;
    private long punchTargetReadyAt;
    private String originalPunchText = "";
    private Rect originalPunchBounds = new Rect();
    private boolean candidateLogged;
    private boolean finished;
    private long lastMissingPunchLogAt;
    private long lastUnknownPageLogAt;
    private long lastWorkbenchFallbackAt;
    private int workbenchFallbackAttempts;
    private String runLabel = "";

    public WeComAttendanceNavigator(AuditLogStore logs, AutomationCallback callback) {
        this.logs = logs;
        this.callback = callback;
    }

    public void reset() {
        lastNavigationAt = 0L;
        lastNavigationText = "";
        normalTabRequestedAt = 0L;
        normalTabAttempts = 0;
        punchAttempts = 0;
        punchRequestedAt = 0L;
        punchRequested = false;
        punchGestureCompleted = false;
        punchRetryExhaustedLogged = false;
        relativePunchTarget = false;
        relativePunchReadyAt = 0L;
        punchTargetReadyAt = 0L;
        originalPunchText = "";
        originalPunchBounds.setEmpty();
        candidateLogged = false;
        finished = false;
        lastMissingPunchLogAt = 0L;
        lastUnknownPageLogAt = 0L;
        lastWorkbenchFallbackAt = 0L;
        workbenchFallbackAttempts = 0;
    }

    public void setRunLabel(String value) {
        runLabel = value == null ? "" : value.trim();
    }

    public void navigate(AccessibilityNodeInfo root) {
        if (root == null || finished) {
            return;
        }
        long now = System.currentTimeMillis();

        if (punchRequested) {
            boolean originalButtonVisible = isOriginalPunchButtonVisible(root);
            evaluateConfirmation(root, now, originalButtonVisible);
            if (finished) {
                return;
            }
            if (punchGestureCompleted
                    && (originalButtonVisible || relativePunchTarget)
                    && now - punchRequestedAt >= PUNCH_RETRY_MS) {
                if (punchAttempts < MAX_PUNCH_ATTEMPTS) {
                    log("第" + punchAttempts + "次模拟点击后按钮仍在，重新识别坐标并重试");
                    // If the node-derived center did not change the page,
                    // switch the second attempt to the verified normal-page
                    // center observed on this WeCom layout.
                    boolean retryRelative = relativePunchTarget || punchAttempts >= 1;
                    punchRequested = false;
                    punchGestureCompleted = false;
                    candidateLogged = false;
                    if (retryRelative) {
                        requestRelativePunch(root, now);
                    } else {
                        TargetCandidate retryTarget = findBestNormalPunchTarget(root);
                        if (retryTarget != null) {
                            requestNormalPunch(root, retryTarget, now);
                        }
                    }
                } else if (!punchRetryExhaustedLogged) {
                    punchRetryExhaustedLogged = true;
                    log("普通打卡已尝试" + punchAttempts
                            + "次，按钮仍未变化；停止点击并等待超时，绝不返回桌面");
                }
            }
            return;
        }

        // A visible ordinary punch target is sufficient proof that we are on
        // the normal attendance page. Never require the outside tab to exist.
        TargetCandidate punchTarget = findBestNormalPunchTarget(root);
        if (punchTarget != null) {
            if (punchTargetReadyAt == 0L) {
                punchTargetReadyAt = now;
                log("已识别普通打卡按钮，等待2.5秒再点击可点击父节点");
            } else if (now - punchTargetReadyAt >= NORMAL_PAGE_STABLE_MS) {
                requestNormalPunch(root, punchTarget, now);
            }
            return;
        }
        punchTargetReadyAt = 0L;

        AccessibilityNodeInfo readyMarker = findFirstVisibleTextNode(root, NORMAL_READY_TEXTS, false);
        if (readyMarker != null) {
            if (relativePunchReadyAt == 0L) {
                relativePunchReadyAt = now;
                log("已识别普通打卡就绪标识，等待2.5秒后再执行最终点击");
            } else if (now - relativePunchReadyAt >= NORMAL_PAGE_STABLE_MS) {
                requestRelativePunch(root, now);
            }
            return;
        }

        AccessibilityNodeInfo normalTab = findFirstVisibleTextNode(
                root, new String[]{NORMAL_TAB_TEXT}, true);
        if (normalTab != null) {
            if (relativePunchReadyAt == 0L) {
                relativePunchReadyAt = now;
                log("已确认位于【上下班打卡】普通页，等待页面加载稳定");
            }
            if (normalTabAttempts < MAX_TAB_ATTEMPTS
                    && (normalTabRequestedAt == 0L || now - normalTabRequestedAt >= TAB_RETRY_MS)) {
                Rect pageBounds = visibleBounds(root);
                Rect tapBounds = chooseActionBounds(normalTab, pageBounds);
                String description = describeNode(normalTab, tapBounds);
                boolean accepted = !tapBounds.isEmpty()
                        && activateNavigationNode(normalTab, NORMAL_TAB_TEXT, tapBounds, description);
                normalTabRequestedAt = now;
                normalTabAttempts++;
                log("切换【上下班打卡】页签 attempt=" + normalTabAttempts
                        + "，坐标=" + tapBounds.toShortString() + "，系统受理=" + accepted);
            } else if (now - relativePunchReadyAt >= NORMAL_PAGE_STABLE_MS) {
                // Some WeCom WebView builds expose the selected normal tab but
                // not the painted circular punch button. The supplied device
                // recording places that button at the stable page center below.
                requestRelativePunch(root, now);
            } else if (now - lastMissingPunchLogAt >= 5000L) {
                lastMissingPunchLogAt = now;
                log("已识别【上下班打卡】页签，但尚未发现普通打卡按钮；可见打卡文字="
                        + collectVisiblePunchLabels(root));
            }
            return;
        }
        relativePunchReadyAt = 0L;

        if (tapFirst(root, WORKBENCH_TEXTS, "进入企业微信工作台")) {
            return;
        }
        if (tapFirst(root, ATTENDANCE_ENTRY_TEXTS, "进入企业微信打卡应用")) {
            return;
        }
        if (tryWorkbenchBottomFallback(root, now)) {
            return;
        }
        if (now - lastUnknownPageLogAt >= 5000L) {
            lastUnknownPageLogAt = now;
            log("当前企业微信页面未识别到工作台或打卡入口；为保护隐私不记录页面任意文字");
        }
    }

    public void observeTransientEvidence(Collection<CharSequence> eventText) {
        if (!punchRequested || eventText == null || finished) {
            return;
        }
        long now = System.currentTimeMillis();
        for (CharSequence value : eventText) {
            String text = value == null ? "" : value.toString().trim();
            if (matchesAnyRaw(text, SUCCESS_TEXTS)
                    && confirmationTracker.recordFreshEvidence(text, now)) {
                log("捕获到点击后的企业微信成功提示候选：" + text);
            }
        }
    }

    public void onPunchGestureCompleted() {
        punchGestureCompleted = true;
    }

    public void onPunchGestureCancelled() {
        log("系统取消打卡手势，本次不判定成功；下一轮将重新识别坐标");
        punchRequested = false;
        punchGestureCompleted = false;
    }

    private void requestNormalPunch(
            AccessibilityNodeInfo root,
            TargetCandidate target,
            long now
    ) {
        if (punchAttempts >= MAX_PUNCH_ATTEMPTS) {
            if (!punchRetryExhaustedLogged) {
                punchRetryExhaustedLogged = true;
                log("普通打卡点击次数已达上限，停止点击并保留当前页面");
            }
            return;
        }
        Rect pageBounds = visibleBounds(root);
        Rect selectedBounds = punchAttempts == 0 || target.textBounds.isEmpty()
                ? new Rect(target.actionBounds)
                : new Rect(target.textBounds);
        if (!isSafePunchPosition(selectedBounds, pageBounds)) {
            log("普通打卡候选坐标不在安全区域：" + target.description
                    + "，selected=" + selectedBounds.toShortString());
            return;
        }

        List<String> baseline = collectVisibleMatchingTexts(root, SUCCESS_TEXTS);
        int attempt = punchAttempts + 1;
        boolean accepted = false;
        boolean nodeActionAccepted = false;
        // Prefer the clickable parent of the ordinary punch label and invoke
        // ACTION_CLICK. Coordinates are only a fallback when semantic action
        // is unavailable.
        if (attempt == 1 && target.clickableNode != null) {
            nodeActionAccepted = target.clickableNode.performAction(
                    AccessibilityNodeInfo.ACTION_CLICK);
            accepted = nodeActionAccepted;
            if (nodeActionAccepted) {
                callback.onPunchNodeActionAccepted(target.label,
                        "attempt=" + attempt + ", " + target.description);
            }
        }
        if (!accepted) {
            accepted = callback.onPunchRequested(
                    target.label,
                    selectedBounds,
                    "attempt=" + attempt + ", fallback=coordinate-gesture, "
                            + target.description
            );
        }
        punchAttempts = attempt;
        if (!accepted) {
            log("普通打卡手势未被系统接受 attempt=" + attempt + "：" + target.description);
            punchRequestedAt = now;
            return;
        }

        punchRequested = true;
        punchGestureCompleted = nodeActionAccepted;
        relativePunchTarget = false;
        punchRequestedAt = now;
        originalPunchText = target.label;
        originalPunchBounds.set(target.actionBounds);
        confirmationTracker.begin(baseline, now);
        log("已识别并请求点击普通打卡按钮 attempt=" + attempt
                + "，方式=" + (nodeActionAccepted ? "可点击父节点ACTION_CLICK" : "坐标手势兜底")
                + "：" + target.description
                + "，最终点击坐标=" + selectedBounds.exactCenterX() + ","
                + selectedBounds.exactCenterY()
                + "，点击前成功证据=" + baseline);
    }

    private void requestRelativePunch(AccessibilityNodeInfo root, long now) {
        if (punchAttempts >= MAX_PUNCH_ATTEMPTS) {
            if (!punchRetryExhaustedLogged) {
                punchRetryExhaustedLogged = true;
                log("普通打卡相对坐标已达到重试上限，停止点击并保留当前页面");
            }
            return;
        }
        Rect pageBounds = visibleBounds(root);
        if (pageBounds.isEmpty()) {
            return;
        }
        float yRatio = punchAttempts == 0 ? 0.56f : 0.58f;
        int x = Math.round(pageBounds.left + pageBounds.width() * 0.50f);
        int y = Math.round(pageBounds.top + pageBounds.height() * yRatio);
        int radius = Math.max(18, pageBounds.width() / 14);
        Rect bounds = new Rect(x - radius, y - radius, x + radius, y + radius);
        if (!isSafePunchPosition(bounds, pageBounds)) {
            log("普通打卡相对坐标不在安全区域，拒绝点击：" + bounds.toShortString());
            return;
        }

        List<String> baseline = collectVisibleMatchingTexts(root, SUCCESS_TEXTS);
        int attempt = punchAttempts + 1;
        boolean accepted = callback.onPunchRequested(
                "普通上下班打卡按钮",
                bounds,
                "attempt=" + attempt
                        + ", fallback=normal-page-relative-center"
                        + ", pageBounds=" + pageBounds.toShortString()
                        + ", ratio=(0.50," + yRatio + ")"
        );
        punchAttempts = attempt;
        if (!accepted) {
            punchRequestedAt = now;
            log("普通打卡相对坐标手势未被系统接受 attempt=" + attempt);
            return;
        }

        punchRequested = true;
        punchGestureCompleted = false;
        relativePunchTarget = true;
        punchRequestedAt = now;
        originalPunchText = "普通上下班打卡按钮";
        originalPunchBounds.set(bounds);
        confirmationTracker.begin(baseline, now);
        log("已使用正常打卡页面相对中心模拟点击 attempt=" + attempt
                + "，center=(" + x + "," + y + ")，page=" + pageBounds.toShortString());
    }

    private void evaluateConfirmation(
            AccessibilityNodeInfo root,
            long now,
            boolean originalButtonVisible
    ) {
        List<String> evidence = collectVisibleMatchingTexts(root, SUCCESS_TEXTS);
        PunchConfirmationTracker.Decision decision = confirmationTracker.observe(
                now,
                evidence,
                originalButtonVisible,
                punchGestureCompleted
        );
        if (decision == PunchConfirmationTracker.Decision.CANDIDATE && !candidateLogged) {
            candidateLogged = true;
            log("成功候选已出现，等待稳定确认：evidence="
                    + confirmationTracker.getFreshEvidence()
                    + "，原按钮仍可见=" + originalButtonVisible);
        } else if (decision == PunchConfirmationTracker.Decision.WAITING) {
            candidateLogged = false;
        } else if (decision == PunchConfirmationTracker.Decision.CONFIRMED) {
            finished = true;
            callback.onFinished(confirmationTracker.getFreshEvidence());
        }
    }

    private TargetCandidate findBestNormalPunchTarget(AccessibilityNodeInfo root) {
        Rect pageBounds = visibleBounds(root);
        List<TargetCandidate> candidates = new ArrayList<>();
        collectNormalPunchTargets(root, pageBounds, candidates);
        TargetCandidate best = null;
        for (TargetCandidate candidate : candidates) {
            if (best == null || candidate.score > best.score) {
                best = candidate;
            }
        }
        return best;
    }

    private void collectNormalPunchTargets(
            AccessibilityNodeInfo node,
            Rect pageBounds,
            List<TargetCandidate> result
    ) {
        if (node == null) {
            return;
        }
        String label = nodeLabel(node);
        if (isVisible(node) && AttendanceTargetPolicy.isNormalPunchLabel(label)) {
            Rect textBounds = visibleBounds(node);
            AccessibilityNodeInfo clickable = findClickable(node);
            Rect actionBounds = chooseActionBounds(node, pageBounds);
            if (isSafePunchPosition(actionBounds, pageBounds)) {
                int score = 0;
                if (clickable != null) {
                    score += 100;
                }
                float pageCenterY = pageBounds.exactCenterY();
                float distance = Math.abs(actionBounds.exactCenterY() - pageCenterY);
                score += Math.max(0, 50 - Math.round(distance * 50f / Math.max(1, pageBounds.height())));
                score += Math.min(30, Math.round(actionBounds.width() * actionBounds.height()
                        * 30f / Math.max(1, pageBounds.width() * pageBounds.height())));
                String description = "text=" + label
                        + ", class=" + node.getClassName()
                        + ", viewId=" + node.getViewIdResourceName()
                        + ", textBounds=" + textBounds.toShortString()
                        + ", actionBounds=" + actionBounds.toShortString()
                        + ", clickableAncestor=" + (clickable != null)
                        + ", score=" + score;
                result.add(new TargetCandidate(
                        node, clickable, label, textBounds, actionBounds, score, description));
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectNormalPunchTargets(node.getChild(i), pageBounds, result);
        }
    }

    private boolean isOriginalPunchButtonVisible(AccessibilityNodeInfo root) {
        if (originalPunchBounds.isEmpty()) {
            return false;
        }
        Rect pageBounds = visibleBounds(root);
        List<TargetCandidate> candidates = new ArrayList<>();
        collectNormalPunchTargets(root, pageBounds, candidates);
        int threshold = Math.max(80, pageBounds.width() / 6);
        for (TargetCandidate candidate : candidates) {
            if (!samePunchKind(candidate.label, originalPunchText)) {
                continue;
            }
            float dx = candidate.actionBounds.exactCenterX() - originalPunchBounds.exactCenterX();
            float dy = candidate.actionBounds.exactCenterY() - originalPunchBounds.exactCenterY();
            if (Math.hypot(dx, dy) <= threshold) {
                return true;
            }
        }
        return false;
    }

    private boolean tapFirst(AccessibilityNodeInfo root, String[] candidates, String logMessage) {
        long now = System.currentTimeMillis();
        if (now - lastNavigationAt < NAVIGATION_INTERVAL_MS) {
            return false;
        }
        AccessibilityNodeInfo node = findFirstVisibleTextNode(root, candidates, false);
        if (node == null) {
            return false;
        }
        String text = nodeLabel(node);
        if (text.equals(lastNavigationText) && now - lastNavigationAt < 5000L) {
            return false;
        }
        Rect bounds = chooseActionBounds(node, visibleBounds(root));
        if (bounds.isEmpty()) {
            log(logMessage + "失败：节点无有效坐标，text=" + text);
            return false;
        }
        boolean accepted = activateNavigationNode(node, text, bounds, describeNode(node, bounds));
        if (accepted) {
            lastNavigationAt = now;
            lastNavigationText = text;
            log(logMessage + "：" + text + "，坐标=" + bounds.toShortString());
            return true;
        }
        return false;
    }

    private boolean activateNavigationNode(
            AccessibilityNodeInfo source,
            String label,
            Rect bounds,
            String description
    ) {
        AccessibilityNodeInfo clickable = findClickable(source);
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            log("导航节点点击已执行：" + label + "；" + description);
            return true;
        }
        boolean accepted = callback.onNavigationTapRequested(label, bounds, description);
        log("导航节点点击不可用，改用坐标手势：" + label + "，系统受理=" + accepted);
        return accepted;
    }

    private boolean tryWorkbenchBottomFallback(AccessibilityNodeInfo root, long now) {
        if (now - lastNavigationAt < 3000L || now - lastWorkbenchFallbackAt < 3000L) {
            return false;
        }
        Rect pageBounds = visibleBounds(root);
        List<BottomCandidate> candidates = new ArrayList<>();
        collectBottomCandidates(root, pageBounds, candidates);
        deduplicateAndSortBottomCandidates(candidates, pageBounds.width());

        if (candidates.size() >= 3) {
            BottomCandidate target = candidates.get(candidates.size() - 2);
            String description = "bottomItems=" + describeBottomCandidates(candidates)
                    + ", selectedSecondFromRight=" + target.bounds.toShortString();
            boolean accepted = activateNavigationNode(
                    target.node, "工作台候选", target.bounds, description);
            if (accepted) {
                lastNavigationAt = now;
                lastNavigationText = "工作台候选";
                lastWorkbenchFallbackAt = now;
                log("未读取到工作台文字，按底部导航结构点击倒数第二项；" + description);
                return true;
            }
        }

        if (workbenchFallbackAttempts >= 2 || pageBounds.isEmpty()) {
            return false;
        }
        // WeCom commonly places Workbench second from the right. Try the two
        // common 5-tab/4-tab centers, and verify by scanning the next page.
        float ratio = workbenchFallbackAttempts == 0 ? 0.70f : 0.625f;
        int x = Math.round(pageBounds.left + pageBounds.width() * ratio);
        int y = Math.round(pageBounds.top + pageBounds.height() * 0.955f);
        int radius = Math.max(16, pageBounds.width() / 30);
        Rect bounds = new Rect(x - radius, y - radius, x + radius, y + radius);
        workbenchFallbackAttempts++;
        lastWorkbenchFallbackAt = now;
        boolean accepted = callback.onNavigationTapRequested(
                "工作台相对坐标候选",
                bounds,
                "attempt=" + workbenchFallbackAttempts + ", ratio=" + ratio
        );
        if (accepted) {
            lastNavigationAt = now;
            lastNavigationText = "工作台相对坐标候选";
            log("工作台节点不可见，使用受控相对坐标候选 attempt="
                    + workbenchFallbackAttempts + "，center=(" + x + "," + y + ")");
        }
        return accepted;
    }

    private AccessibilityNodeInfo findFirstVisibleTextNode(
            AccessibilityNodeInfo node,
            String[] candidates,
            boolean exact
    ) {
        if (node == null) {
            return null;
        }
        if (isVisible(node)) {
            CharSequence textVal = node.getText();
            CharSequence descVal = node.getContentDescription();
            boolean matches = exact
                    ? matchesExact(textVal, candidates) || matchesExact(descVal, candidates)
                    : matchesAny(textVal, candidates) || matchesAny(descVal, candidates);
            if (matches) {
                return node;
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findFirstVisibleTextNode(node.getChild(i), candidates, exact);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private Rect chooseActionBounds(AccessibilityNodeInfo node, Rect pageBounds) {
        Rect textBounds = visibleBounds(node);
        AccessibilityNodeInfo clickable = findClickable(node);
        if (clickable == null) {
            return textBounds;
        }
        Rect clickableBounds = visibleBounds(clickable);
        long pageArea = Math.max(1L, (long) pageBounds.width() * pageBounds.height());
        long clickableArea = Math.max(0L, (long) clickableBounds.width() * clickableBounds.height());
        if (!clickableBounds.isEmpty() && clickableArea <= pageArea * 35L / 100L) {
            return clickableBounds;
        }
        return textBounds;
    }

    private AccessibilityNodeInfo findClickable(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = node;
        for (int depth = 0; current != null && depth <= 16; depth++) {
            if (current.isVisibleToUser() && current.isEnabled() && current.isClickable()) {
                return current;
            }
            current = current.getParent();
        }
        return null;
    }

    private List<String> collectVisibleMatchingTexts(AccessibilityNodeInfo root, String[] candidates) {
        List<String> result = new ArrayList<>();
        collectVisibleMatchingTexts(root, candidates, result);
        return result;
    }

    private void collectVisibleMatchingTexts(
            AccessibilityNodeInfo node,
            String[] candidates,
            List<String> result
    ) {
        if (node == null) {
            return;
        }
        if (isVisible(node)) {
            String text = nodeLabel(node);
            if (!text.isEmpty() && matchesAnyRaw(text, candidates) && !result.contains(text)) {
                result.add(text);
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectVisibleMatchingTexts(node.getChild(i), candidates, result);
        }
    }

    private List<String> collectVisiblePunchLabels(AccessibilityNodeInfo root) {
        List<String> labels = new ArrayList<>();
        collectVisiblePunchLabels(root, labels);
        return labels;
    }

    private void collectVisiblePunchLabels(AccessibilityNodeInfo node, List<String> result) {
        if (node == null || result.size() >= 10) {
            return;
        }
        if (isVisible(node)) {
            String label = nodeLabel(node);
            if (label.contains("打卡") && !result.contains(label)) {
                result.add(label + "@" + visibleBounds(node).toShortString());
            }
        }
        for (int i = 0; i < node.getChildCount() && result.size() < 10; i++) {
            collectVisiblePunchLabels(node.getChild(i), result);
        }
    }

    private void collectBottomCandidates(
            AccessibilityNodeInfo node,
            Rect pageBounds,
            List<BottomCandidate> result
    ) {
        if (node == null || pageBounds.isEmpty()) {
            return;
        }
        Rect bounds = visibleBounds(node);
        long pageArea = Math.max(1L, (long) pageBounds.width() * pageBounds.height());
        long area = Math.max(0L, (long) bounds.width() * bounds.height());
        boolean inBottom = bounds.exactCenterY()
                >= pageBounds.top + pageBounds.height() * 0.78f;
        boolean reasonableSize = bounds.width() >= pageBounds.width() * 0.08f
                && bounds.width() <= pageBounds.width() * 0.40f
                && bounds.height() <= pageBounds.height() * 0.25f
                && area <= pageArea * 20L / 100L;
        if (node.isVisibleToUser() && node.isEnabled() && node.isClickable()
                && inBottom && reasonableSize) {
            result.add(new BottomCandidate(node, bounds));
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectBottomCandidates(node.getChild(i), pageBounds, result);
        }
    }

    private void deduplicateAndSortBottomCandidates(List<BottomCandidate> items, int pageWidth) {
        Collections.sort(items, new Comparator<BottomCandidate>() {
            @Override
            public int compare(BottomCandidate left, BottomCandidate right) {
                return Float.compare(left.bounds.exactCenterX(), right.bounds.exactCenterX());
            }
        });
        List<BottomCandidate> unique = new ArrayList<>();
        float threshold = Math.max(20f, pageWidth * 0.05f);
        for (BottomCandidate item : items) {
            if (unique.isEmpty()) {
                unique.add(item);
                continue;
            }
            BottomCandidate previous = unique.get(unique.size() - 1);
            if (Math.abs(item.bounds.exactCenterX() - previous.bounds.exactCenterX()) <= threshold) {
                long itemArea = (long) item.bounds.width() * item.bounds.height();
                long previousArea = (long) previous.bounds.width() * previous.bounds.height();
                if (itemArea > previousArea) {
                    unique.set(unique.size() - 1, item);
                }
            } else {
                unique.add(item);
            }
        }
        items.clear();
        items.addAll(unique);
    }

    private String describeBottomCandidates(List<BottomCandidate> candidates) {
        List<String> values = new ArrayList<>();
        for (BottomCandidate candidate : candidates) {
            values.add(candidate.bounds.toShortString());
        }
        return values.toString();
    }

    private boolean isSafePunchPosition(Rect buttonBounds, Rect pageBounds) {
        if (buttonBounds == null || buttonBounds.isEmpty()
                || pageBounds == null || pageBounds.isEmpty()) {
            return false;
        }
        return TargetGeometryPolicy.isSafePunchCenter(
                buttonBounds.exactCenterX(),
                buttonBounds.exactCenterY(),
                pageBounds.left,
                pageBounds.top,
                pageBounds.right,
                pageBounds.bottom
        );
    }

    private boolean isVisible(AccessibilityNodeInfo node) {
        return node != null && node.isVisibleToUser() && !visibleBounds(node).isEmpty();
    }

    private Rect visibleBounds(AccessibilityNodeInfo node) {
        Rect bounds = new Rect();
        if (node != null) {
            node.getBoundsInScreen(bounds);
        }
        return bounds;
    }

    private String nodeLabel(AccessibilityNodeInfo node) {
        if (node == null) {
            return "";
        }
        CharSequence text = node.getText();
        if (text != null && !text.toString().trim().isEmpty()) {
            return text.toString().trim();
        }
        CharSequence description = node.getContentDescription();
        return description == null ? "" : description.toString().trim();
    }

    private String describeNode(AccessibilityNodeInfo node, Rect actionBounds) {
        return "text=" + nodeLabel(node)
                + ", class=" + node.getClassName()
                + ", viewId=" + node.getViewIdResourceName()
                + ", textBounds=" + visibleBounds(node).toShortString()
                + ", actionBounds=" + actionBounds.toShortString();
    }

    private boolean matchesExact(CharSequence value, String[] candidates) {
        if (value == null) {
            return false;
        }
        String text = compact(value.toString());
        for (String candidate : candidates) {
            if (text.equals(compact(candidate))) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesAny(CharSequence value, String[] candidates) {
        return value != null && matchesAnyRaw(value.toString(), candidates);
    }

    private boolean matchesAnyRaw(String value, String[] candidates) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            return false;
        }
        for (String candidate : candidates) {
            if (text.equals(candidate) || text.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    private boolean samePunchKind(String left, String right) {
        return compact(left).startsWith("上班打卡") && compact(right).startsWith("上班打卡")
                || compact(left).startsWith("下班打卡") && compact(right).startsWith("下班打卡")
                || compact(left).startsWith("更新打卡") && compact(right).startsWith("更新打卡");
    }

    private String compact(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "");
    }

    private void log(String message) {
        logs.append((runLabel.isEmpty() ? "" : runLabel + " ") + message);
    }

    private static final class TargetCandidate {
        final AccessibilityNodeInfo sourceNode;
        final AccessibilityNodeInfo clickableNode;
        final String label;
        final Rect textBounds;
        final Rect actionBounds;
        final int score;
        final String description;

        TargetCandidate(
                AccessibilityNodeInfo sourceNode,
                AccessibilityNodeInfo clickableNode,
                String label,
                Rect textBounds,
                Rect actionBounds,
                int score,
                String description
        ) {
            this.sourceNode = sourceNode;
            this.clickableNode = clickableNode;
            this.label = label;
            this.textBounds = new Rect(textBounds);
            this.actionBounds = new Rect(actionBounds);
            this.score = score;
            this.description = description;
        }
    }

    private static final class BottomCandidate {
        final AccessibilityNodeInfo node;
        final Rect bounds;

        BottomCandidate(AccessibilityNodeInfo node, Rect bounds) {
            this.node = node;
            this.bounds = new Rect(bounds);
        }
    }
}
