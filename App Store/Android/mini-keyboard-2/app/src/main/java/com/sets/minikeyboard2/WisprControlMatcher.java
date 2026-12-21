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
                return Control.FINISH;

            default:
                return Control.NONE;
        }
    }

    static Control identify(CharSequence description, CharSequence label) {
        Control described = classify(description);
        Control named = classify(label);

        if (described != Control.NONE && named != Control.NONE && described != named) {
            return Control.NONE;
        }

        return described == Control.NONE ? named : described;
    }
}
