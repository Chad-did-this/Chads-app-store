package com.sets.minikeyboard2;

import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.List;

final class WisprControls {

    enum Result {
        SENT, UNAVAILABLE, AMBIGUOUS, REJECTED
    }

    private static final int MAX_NODES = 256;

    static Result press(List<AccessibilityWindowInfo> windows) {
        if (windows == null) {
            return Result.UNAVAILABLE;
        }

        boolean keyboardVisible = false;
        List<Candidate> matches = new ArrayList<>();
        int[] remaining = {MAX_NODES};

        for (AccessibilityWindowInfo window : windows) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                keyboardVisible = true;
            }

            if (!isOverlay(window)) {
                continue;
            }

            AccessibilityNodeInfo root = window.getRoot();

            if (root != null && WisprControlMatcher.isWispr(root.getPackageName())) {
                collect(root, matches, remaining, 0);
            }
        }

        if (remaining[0] <= 0 || matches.size() > 1) {
            return Result.AMBIGUOUS;
        }

        if (matches.isEmpty()) {
            return Result.UNAVAILABLE;
        }

        Candidate match = matches.get(0);

        if (match.control == WisprControlMatcher.Control.START && !keyboardVisible) {
            return Result.UNAVAILABLE;
        }

        if (!match.node.refresh() || !isClickable(match.node)
                || identify(match.node) != match.control) {
            return Result.REJECTED;
        }

        return match.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                ? Result.SENT : Result.REJECTED;
    }

    private static boolean isOverlay(AccessibilityWindowInfo window) {
        int type = window.getType();
        return type == AccessibilityWindowInfo.TYPE_SYSTEM
                || type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY;
    }

    private static void collect(AccessibilityNodeInfo node, List<Candidate> matches,
                                int[] remaining, int depth) {
        if (--remaining[0] <= 0 || depth > 32
                || !WisprControlMatcher.isWispr(node.getPackageName())) {
            return;
        }

        if (!node.isVisibleToUser()) {
            return;
        }

        if (isClickable(node)) {
            WisprControlMatcher.Control control = identify(node);

            if (control != WisprControlMatcher.Control.NONE) {
                matches.add(new Candidate(node, control));
            }
        }

        for (int index = 0; index < node.getChildCount() && remaining[0] > 0; index++) {
            AccessibilityNodeInfo child = node.getChild(index);
            if (child != null) {
                collect(child, matches, remaining, depth + 1);
            }
        }
    }

    private static boolean isClickable(AccessibilityNodeInfo node) {
        return WisprControlMatcher.isWispr(node.getPackageName())
                && node.isVisibleToUser() && node.isEnabled()
                && !node.isEditable() && !node.isPassword()
                && node.isClickable()
                && (node.getActions() & AccessibilityNodeInfo.ACTION_CLICK) != 0;
    }

    private static WisprControlMatcher.Control identify(AccessibilityNodeInfo node) {
        return WisprControlMatcher.identify(node.getContentDescription(), node.getText());
    }

    private static final class Candidate {
        final AccessibilityNodeInfo node;
        final WisprControlMatcher.Control control;

        Candidate(AccessibilityNodeInfo node, WisprControlMatcher.Control control) {
            this.node = node;
            this.control = control;
        }
    }
}
