package com.chad.htmlrunner.browser;

import java.util.LinkedHashSet;

public final class WebsiteProblems {
    private static final int LIMIT = 20;
    private final LinkedHashSet<String> messages = new LinkedHashSet<>();
    private final Runnable changed;
    private boolean overflow;
    private boolean closed;

    public WebsiteProblems(Runnable changed) {
        this.changed = changed;
    }

    public void record(String message) {
        if (message == null || message.trim().isEmpty()) return;
        String text = message.trim();
        if (text.length() > 2000) text = text.substring(0, 2000) + "…";

        synchronized (this) {
            if (closed || messages.contains(text)) return;

            if (messages.size() >= LIMIT) {
                if (overflow) return;
                overflow = true;
            } else {
                messages.add(text);
            }
        }

        changed.run();
    }

    public synchronized int count() {
        return messages.size();
    }

    public synchronized String first() {
        return messages.isEmpty() ? "" : messages.iterator().next();
    }

    public synchronized String details() {
        StringBuilder result = new StringBuilder();
        int number = 0;
        for (String message : messages) {
            if (result.length() > 0) result.append("\n\n");
            result.append(++number).append(". ").append(message);
        }
        if (overflow) result.append("\n\nAdditional errors omitted.");
        return result.toString();
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    public synchronized void close() {
        closed = true;
        messages.clear();
    }
}
