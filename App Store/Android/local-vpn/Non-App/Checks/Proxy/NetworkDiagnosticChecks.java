package checks.proxy;

import checks.support.TestExpectations;
import com.chads.localvpn.forward.NetworkFailureReason;
import com.chads.localvpn.forward.NetworkDiagnostics;
import java.util.concurrent.atomic.AtomicLong;

public final class NetworkDiagnosticChecks {
    private NetworkDiagnosticChecks() {}

    public static void boundedRepeatedEvents() {
        AtomicLong emitted = new AtomicLong();
        NetworkDiagnostics diagnostics = new NetworkDiagnostics((kind, detail) -> emitted.incrementAndGet());

        for (int index = 0; index < 100000; index++) {
            diagnostics.failure(NetworkFailureReason.ADMISSION_FULL);
        }

        TestExpectations.equal(100000, diagnostics.occurrences(NetworkFailureReason.ADMISSION_FULL),
            "All occurrences counted");
        TestExpectations.equal(17, emitted.get(), "Repeated log emissions grow logarithmically");
    }

    public static void failedLogCallback() {
        NetworkDiagnostics diagnostics = new NetworkDiagnostics((kind, detail) -> {
            throw new IllegalStateException("Synthetic logger failure");
        });
        diagnostics.failure(NetworkFailureReason.AUTH_REJECTED);
        TestExpectations.equal(1, diagnostics.callbackFailures(), "Callback failure remains observable");
        TestExpectations.equal(1, diagnostics.occurrences(NetworkFailureReason.AUTH_REJECTED),
            "Failure counting survives broken logging");
    }
}
