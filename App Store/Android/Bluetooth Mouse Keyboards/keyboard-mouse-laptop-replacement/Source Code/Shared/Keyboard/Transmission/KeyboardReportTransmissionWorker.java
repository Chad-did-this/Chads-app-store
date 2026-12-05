package com.chad.laptopreplacement.connection;

final class KeyboardReportTransmissionWorker {
    static void sendNext(KeyboardReportTransmissionQueue owner,long generation) {
        KeyboardReportTransmissionQueue.Target target;
        byte[] report;
        boolean neutral;

        synchronized (owner.stateLock) {
            if (owner.closed || owner.generation != generation) return;

            target = owner.target;
            neutral = owner.neutralRequired;
            report = neutral ? new byte[8] : owner.queue.peekFirst();

            if (target == null || report == null) {
                owner.pending = null;
                return;
            }
        }

        boolean accepted = submit(target,report);

        synchronized (owner.stateLock) {
            if (owner.closed || owner.generation != generation || owner.target != target) return;

            owner.pending = null;

            if (accepted) {
                owner.held = report;
                owner.failures = 0;

                if (neutral) owner.neutralRequired = false;
                else owner.queue.removeFirst();

            } else if (++owner.failures >= KeyboardReportTransmissionQueue.MAXIMUM_FAILURES) {
                owner.failedBatches++;
                owner.queue.clear();
                owner.failures = 0;
                owner.neutralRequired = true;

                if (neutral) return;
            }

            owner.schedule(KeyboardReportTransmissionQueue.REPORT_INTERVAL_MILLISECONDS);
        }
    }





    static boolean submit(KeyboardReportTransmissionQueue.Target target,byte[] report) {
        try {
            return target.send(report);
        } catch (RuntimeException failure) {
            return false;
        }
    }
}
