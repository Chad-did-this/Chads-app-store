package checks.policy;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import com.chads.localvpn.forward.IpAndPortBlockingRules;
import java.net.InetAddress;

public final class DestinationRuleChecks {
    private DestinationRuleChecks() {}

    public static void exactDestinationRules() throws Exception {
        IpAndPortBlockingRules rules = new IpAndPortBlockingRules("port:443 192.0.2.1 ::1");
        TestExpectations.require(rules.isDestinationBlockedByIpOrPort(ProxyFixture.loopback(), 443), "Blocked port");
        TestExpectations.require(!rules.isDestinationBlockedByIpOrPort(ProxyFixture.loopback(), 80), "Allowed control port");
        TestExpectations.require(rules.isDestinationBlockedByIpOrPort(InetAddress.getByName("192.0.2.1"), 80), "Blocked IPv4");
        TestExpectations.require(rules.isDestinationBlockedByIpOrPort(InetAddress.getByName("::1"), 80), "Blocked IPv6");

        boolean rejected = false;
        try {
            new IpAndPortBlockingRules("port:99999");
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        TestExpectations.require(rejected, "Out-of-range port must be rejected");
    }
}
