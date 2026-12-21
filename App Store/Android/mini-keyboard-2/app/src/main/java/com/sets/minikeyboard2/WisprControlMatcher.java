package com.sets.minikeyboard2;

import java.util.Locale;

final class WisprControlMatcher {

    static final String PACKAGE = "com.wispr.flowapp";

    enum Control {
        NONE, START, FINISH
    }

    static boolean isWispr(CharSequence packageName) {
        return packageName != null && PACKAGE.contentEquals(packageName);
    }

    static Control classify(CharSequence label) {
        if (label == null) {
            return Control.NONE;
        }

        String normalized = label.toString().trim().toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");

        switch (normalized) {
            case "start dictation":
            case "start recording":
            case "start listening":
            case "start voice input":
            case "start dictating":
            case "start voice typing":
            case "start voice recording":
            case "tap to record":
            case "tap to talk":
            case "tap to start":
            case "start flow":
            case "tap to dictate":
            case "tap to start dictation":
            case "tap to start recording":
            case "record":
            case "dictate":
                return Control.START;

            case "done":
            case "finish dictation":
            case "stop dictation":
            case "stop recording":
            case "finish recording":
            case "submit dictation":
            case "insert text":
            case "stop listening":
            case "stop voice recording":
            case "done recording":
            case "finish dictating":
            case "finish and insert":
            case "stop and insert":
            case "stop and insert text":
                return Control.FINISH;

            default:
                return Control.NONE;
        }
    }

    static Control identify(CharSequence... labels) {
        Control found = Control.NONE;

        for (CharSequence label : labels) {
            Control control = classify(label);
            if (control == Control.NONE) {
                continue;
            }

            if (found != Control.NONE && found != control) {
                return Control.NONE;
            }

            found = control;
        }

        return found;
    }
}
