package com.chad.laptopreplacement.transmission;

import com.chad.laptopreplacement.reports.MouseHidReportEncoder;

final class MouseReportTransmissionWorker {
    static void sendOne(MouseReportTransmissionController owner) {
        PendingMouseReport report;
        long lateness;
        long selectedGeneration;
        long selectedReset;
        long selectedAt;
        long selectedStatisticsGeneration;

        synchronized (owner.queueLock) {
            long now = System.nanoTime();

            if (owner.closed) {
                owner.scheduled = false;
                return;
            }

            if (owner.clock.delay(now) > 0) {
                owner.scheduled = false;
                owner.schedule();
                return;
            }

            while (true) {
                report=owner.queue.selectNext();
                if(report==null) break;
                if(report.target==owner.target && !report.expired(now) && (report.edge || report.hasMovement())) break;
                PendingMouseReportBacklogLimit.discard(owner,report);
            }

            if (report == null) {
                owner.scheduled = false;
                return;
            }
            AdjacentMouseMovementReportCombiner.combine(owner,report,now);
            selectedAt = now;
            selectedStatisticsGeneration = owner.statisticsGeneration;
            lateness = owner.clock.lateness(now);
            selectedGeneration = owner.motionGeneration;
            selectedReset = owner.resetGeneration;
        }

        int x = MouseHidReportEncoder.clamp(report.x);
        int y = MouseHidReportEncoder.clamp(report.y);
        int wheel = MouseHidReportEncoder.clamp(report.wheel);
        boolean sent = false;
        long started;
        long finished;

        long lockRequested = System.nanoTime();
        synchronized (owner.transportLock) {
            started = System.nanoTime();
            if (owner.target == report.target && selectedReset == owner.resetGeneration) {
                sent = report.pan ? MouseReportSubmission.submitPan(report.target,wheel) : MouseReportSubmission.submit(report.target, report.buttons, x, y, wheel);
            }
            finished = System.nanoTime();
        }

        boolean notifyFailure = false;
        synchronized (owner.queueLock) {
            long now = System.nanoTime();

            if (!owner.closed && owner.target == report.target && selectedReset == owner.resetGeneration) {
                if (sent) {
                    owner.failures = 0;
                    report.x -= x;
                    report.y -= y;
                    report.wheel -= wheel;

                    if (report.hasMovement()) {
                        if (!report.expired(now) && (report.edge || selectedGeneration == owner.motionGeneration)) {
                            owner.queue.addFirst(report);
                            PendingMouseReportBacklogLimit.trim(owner,now);
                        } else {
                            PendingMouseReportBacklogLimit.discard(owner,report);
                        }
                    }
                } else {
                    if (!report.edge) PendingMouseReportBacklogLimit.discard(owner,report);
                    owner.failures = Math.min(owner.MAX_FAILURES, owner.failures + 1);
                    if (report.edge) {
                        owner.clock.afterAttempt(started, finished, 0);
                    }

                    boolean buttonRetryExpired = report.edge
                            && !MouseButtonReportRetryPolicy.canRetry(
                                    report, started, finished, owner.clock.delay(finished));

                    if (owner.failures >= owner.MAX_FAILURES || buttonRetryExpired) {
                        if (report.edge) PendingMouseReportBacklogLimit.discard(owner,report);
                        owner.stats.recovery();
                        PendingMouseReportBacklogLimit.discardAll(owner);
                        notifyFailure = true;
                    } else if (report.edge) {
                        owner.queue.addFirst(report);
                    }
                }

                if (notifyFailure) {
                    owner.failures = 0;
                    owner.clock.afterAttempt(started, finished, 0);
                } else {
                    owner.clock.afterAttempt(started, finished,
                            report.edge ? 0 : Math.min(1,owner.failures));
                }
                if (selectedStatisticsGeneration == owner.statisticsGeneration) {
                    owner.stats.record(selectedAt,lockRequested,started,finished,lateness,
                            report.created,report.updated,sent,x != 0 || y != 0);
                }
            }

            owner.scheduled = false;
            owner.schedule();
        }
        if (notifyFailure) owner.failureListener.run();
    }
}
