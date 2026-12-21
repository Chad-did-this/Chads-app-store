package com.sets.minikeyboard2;

import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class WisprControls {

    enum Result {
        SENT, NO_WINDOW, NO_BUTTON, NO_KEYBOARD, AMBIGUOUS, REJECTED
    }

    private static final int MAX_NODES = 512;

    static final class Report {
        Result result = Result.NO_WINDOW;
        int overlayCount;
        int buttonCount;
        int matchCount;
        boolean keyboardVisible;
        WisprControlMatcher.Control sent = WisprControlMatcher.Control.NONE;
        final Set<String> controlIds = new LinkedHashSet<>();

        String summary() {
            return "Result: " + result + "\nWispr overlays: " + overlayCount
                    + "\nClickable controls: " + buttonCount
                    + "\nRecognized controls: " + matchCount
                    + "\nKeyboard visible: " + (keyboardVisible ? "yes" : "no")
                    + (sent == WisprControlMatcher.Control.NONE ? "" : "\nRequested: " + sent)
                    + (controlIds.isEmpty() ? "" : "\nWispr control IDs: " + controlIds);
        }
    }

    static Report press(List<AccessibilityWindowInfo> windows) {
        Report report = new Report();

        if (windows == null) {
            return report;
        }

        List<Candidate> matches = new ArrayList<>();
        int[] remaining = {MAX_NODES};

        for (AccessibilityWindowInfo window : windows) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                report.keyboardVisible = true;
            }

            if (!isOverlay(window)) {
                continue;
            }

            AccessibilityNodeInfo root = window.getRoot();

            if (root != null && WisprControlMatcher.isWispr(root.getPackageName())) {
                report.overlayCount++;
                collect(root, matches, remaining, 0, report);
            }
        }

        report.matchCount = matches.size();

        if (report.overlayCount == 0) {
            return report;
        }

        if (remaining[0] <= 0 || matches.size() > 1) {
            report.result = Result.AMBIGUOUS;
            return report;
        }

        if (matches.isEmpty()) {
            report.result = Result.NO_BUTTON;
            return report;
        }

        Candidate match = matches.get(0);

        if (match.control == WisprControlMatcher.Control.START && !report.keyboardVisible) {
            report.result = Result.NO_KEYBOARD;
            return report;
        }

        if (!match.label.refresh() || !isVisibleControl(match.label)
                || identify(match.label) != match.control) {
            report.result = Result.REJECTED;
            return report;
        }

        AccessibilityNodeInfo target = findClickTarget(match.label);

        if (target == null || !target.equals(match.target) || !target.refresh()
                || !isClickable(target)) {
            report.result = Result.REJECTED;
            return report;
        }

        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            report.result = Result.SENT;
            report.sent = match.control;
        } else {
            report.result = Result.REJECTED;
        }

        return report;
    }

    private static boolean isOverlay(AccessibilityWindowInfo window) {
        int type = window.getType();
        return type == AccessibilityWindowInfo.TYPE_SYSTEM
                || type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY;
    }

    private static void collect(AccessibilityNodeInfo node, List<Candidate> matches,
                                int[] remaining, int depth, Report report) {
        if (--remaining[0] <= 0 || depth > 32
                || !WisprControlMatcher.isWispr(node.getPackageName())) {
            return;
        }

        if (!node.isVisibleToUser()) {
            return;
        }

        if (isClickable(node)) {
            report.buttonCount++;
            String id = node.getViewIdResourceName();
            if (id != null && id.startsWith(WisprControlMatcher.PACKAGE + ":id/")
                    && id.matches("[a-zA-Z0-9_./:$]+") && id.length() < 120
                    && report.controlIds.size() < 12) {
                report.controlIds.add(id);
            }
        }

        if (isVisibleControl(node)) {
            AccessibilityNodeInfo target = findClickTarget(node);
            if (target != null) {
                WisprControlMatcher.Control control = identify(node);
                if (control != WisprControlMatcher.Control.NONE) {
                    addCandidate(matches, new Candidate(node, target, control));
                }
            }
        }

        for (int index = 0; index < node.getChildCount() && remaining[0] > 0; index++) {
            AccessibilityNodeInfo child = node.getChild(index);
            if (child != null) {
                collect(child, matches, remaining, depth + 1, report);
            }
        }
    }

    private static void addCandidate(List<Candidate> matches, Candidate candidate) {
        for (Candidate match : matches) {
            if (match.target.equals(candidate.target) && match.control == candidate.control) {
                return;
            }
        }

        matches.add(candidate);
    }

    private static AccessibilityNodeInfo findClickTarget(AccessibilityNodeInfo label) {
        AccessibilityNodeInfo node = label;

        for (int depth = 0; node != null && depth <= 3; depth++) {
            if (!isVisibleControl(node) || node.getWindowId() != label.getWindowId()) {
                return null;
            }

            if (isClickable(node)) {
                return node;
            }

            node = node.getParent();
        }

        return null;
    }

    private static boolean isVisibleControl(AccessibilityNodeInfo node) {
        return WisprControlMatcher.isWispr(node.getPackageName())
                && node.isVisibleToUser() && node.isEnabled()
                && !node.isEditable() && !node.isPassword();
    }

    private static boolean isClickable(AccessibilityNodeInfo node) {
        return isVisibleControl(node) && node.isClickable()
                && (node.getActions() & AccessibilityNodeInfo.ACTION_CLICK) != 0;
    }

    private static WisprControlMatcher.Control identify(AccessibilityNodeInfo node) {
        CharSequence clickLabel = null;

        for (AccessibilityNodeInfo.AccessibilityAction action : node.getActionList()) {
            if (action.getId() == AccessibilityNodeInfo.ACTION_CLICK) {
                clickLabel = action.getLabel();
                break;
            }
        }

        return WisprControlMatcher.identify(node.getContentDescription(), node.getText(), clickLabel);
    }

    private static final class Candidate {
        final AccessibilityNodeInfo label;
        final AccessibilityNodeInfo target;
        final WisprControlMatcher.Control control;

        Candidate(AccessibilityNodeInfo label, AccessibilityNodeInfo target,
                  WisprControlMatcher.Control control) {
            this.label = label;
            this.target = target;
            this.control = control;
        }
    }
}
