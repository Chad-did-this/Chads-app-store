package checks.dns;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;

public final class DnsPolicyChecks {
    private DnsPolicyChecks() {}

    public static void domainDenial() throws Exception {
        byte[] response = ProxyFixture.policy("example.com", "").resolveDnsQueryWithBlockingRules(DnsQueryFixture.example());
        TestExpectations.equal(3, response[3] & 15, "Domain rule produces existing NXDOMAIN denial");
    }
}
