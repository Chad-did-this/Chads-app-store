package com.chad.htmlrunner.browser;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class WebsiteProblemsCheck {
    public static void main(String[] arguments) throws Exception {
        AtomicInteger refreshes = new AtomicInteger();
        WebsiteProblems problems = new WebsiteProblems(refreshes::incrementAndGet);
        problems.record(null);
        problems.record("  ");
        problems.record(" Missing script: Home Screen.js ");
        problems.record("Missing script: Home Screen.js");
        require(problems.count() == 1 && refreshes.get() == 1, "Duplicate errors flooded the display");
        require(problems.first().equals("Missing script: Home Screen.js"), "First useful error was lost");

        List<Thread> reporters = new ArrayList<>();
        for (int worker = 0; worker < 8; worker++) {
            int number = worker;
            Thread reporter = new Thread(() -> {
                for (int error = 0; error < 100; error++) problems.record("Error " + number + ": " + error);
            });
            reporters.add(reporter);
            reporter.start();
        }
        for (Thread reporter : reporters) reporter.join();
        require(problems.count() == 20 && refreshes.get() == 21, "Concurrent errors exceeded the display limit");
        require(problems.details().contains("Additional errors omitted."), "Overflow was hidden");
        require(problems.first().equals("Missing script: Home Screen.js"), "Later errors replaced the original cause");

        int previousRefreshes = refreshes.get();
        problems.close();
        problems.record("Late callback from a closed website");
        require(problems.isClosed() && problems.count() == 0, "Closed website retained errors");
        require(refreshes.get() == previousRefreshes, "Closed website refreshed the display");

        WebsiteProblems longMessage = new WebsiteProblems(() -> {});
        longMessage.record("x".repeat(100000));
        require(longMessage.details().length() < 2100, "Unbounded script error reached the dialog");
        System.out.println("PASS: error deduplication, concurrent reporting, bounded messages and closed-session callbacks.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
