package checks.control;

import com.chads.localvpn.core.control.VpnConsentRequestState;
import checks.support.TestExpectations;

public final class VpnConsentRequestChecks {
    private VpnConsentRequestChecks() {}

    public static void consentCancellationAndRecreation() {
        VpnConsentRequestState state = new VpnConsentRequestState(VpnConsentRequestState.NO_REQUEST);
        TestExpectations.require(!state.finishRequest(), "Ignore unsolicited consent result");
        state.beginRequest();
        TestExpectations.require(state.hasOutstandingRequest(), "Pending consent is tracked");
        rejectOverlappingRequest(state);
        state = new VpnConsentRequestState(state.getSavedRequestState());
        TestExpectations.require(state.finishRequest(), "Active consent survives recreation");
        TestExpectations.require(!state.finishRequest(), "Duplicate consent result ignored");
        state.beginRequest();
        state.cancelRequest();
        state = new VpnConsentRequestState(state.getSavedRequestState());
        TestExpectations.require(state.hasOutstandingRequest(), "Cancelled consent retains outstanding result ownership");
        rejectOverlappingRequest(state);
        TestExpectations.require(!state.finishRequest(), "Cancelled consent cannot launch after recreation");
        TestExpectations.require(!state.hasOutstandingRequest(), "Cancelled result releases request slot");
        state.beginRequest();
        TestExpectations.require(state.finishRequest(), "Fresh consent works after cancelled result");
        state.cancelRequest();
        TestExpectations.require(!state.hasOutstandingRequest(), "Cancelling idle controller does not reserve slot");
        TestExpectations.require(!new VpnConsentRequestState(99).finishRequest(), "Unknown saved state is rejected");
    }

    private static void rejectOverlappingRequest(VpnConsentRequestState state) {
        boolean rejected = false;
        try {
            state.beginRequest();
        } catch (IllegalStateException expected) {
            rejected = true;
        }
        TestExpectations.require(rejected, "An outstanding consent result cannot be replaced by a newer request");
    }
}
