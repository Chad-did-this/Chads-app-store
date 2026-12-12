package checks.policy;

import checks.support.ProxyFixture;
import checks.support.TestExpectations;
import com.chads.localvpn.dns.DomainBlockingRules;
import com.chads.localvpn.dns.DnsResolverAddressParser;
import com.chads.localvpn.forward.IpAndPortBlockingRules;
import com.chads.localvpn.shared.rules.IpAndPortBlockingRuleEditor;
import java.io.IOException;

public final class CanonicalRuleChecks {

    private CanonicalRuleChecks() {}

    public static void numericRulesRejectAmbiguousInput() throws Exception {

        for (String invalid : new String[] {"127.1", "127.0.1", "2130706433", "localhost", "1.2.3.256", "port:+80", "port:-1"}) {
            boolean rejected = false;

            try {
                new IpAndPortBlockingRules(invalid);
            } catch (IllegalArgumentException expected) {
                rejected = true;
            }

            TestExpectations.require(rejected, "Ambiguous or invalid rule rejected: " + invalid);
        }

        IpAndPortBlockingRules rules = new IpAndPortBlockingRules("127.000.000.001 port:00080 127.0.0.1 port:80 ::1");
        TestExpectations.equal(3, rules.getCanonicalRulesText().split("\n").length, "Equivalent rules deduplicated");
        TestExpectations.require(rules.isDestinationBlockedByIpOrPort(ProxyFixture.loopback(), 1234), "Canonical IPv4 still blocks");
        String replaced = IpAndPortBlockingRuleEditor.replaceRulesForSelectedBlockingType("192.0.2.1 port:443", "80 00080", true);
        TestExpectations.require(replaced.equals("192.0.2.1\nport:80"), "Port edit preserves IP rules and removes duplicates");
    }

    public static void resolverRejectsUnsafeDestinations() throws Exception {

        for (String invalid : new String[] {"0.0.0.0", "0.1.2.3", "224.0.0.1", "255.255.255.255", "10.77.0.1", "10.77.0.2", "127.1"}) {
            boolean rejected = false;

            try {
                DnsResolverAddressParser.parseNumericDnsResolverAddress(invalid);
            } catch (IOException expected) {
                rejected = true;
            }

            TestExpectations.require(rejected, "Unusable resolver rejected: " + invalid);
        }

        TestExpectations.require(DnsResolverAddressParser.parseNumericDnsResolverAddress("192.168.1.1").getHostAddress().equals("192.168.1.1"),
            "Private LAN resolver remains allowed");
    }

    public static void domainRulesValidateAndCanonicalize() {

        DomainBlockingRules rules = new DomainBlockingRules("EXAMPLE.COM. *.example.com bücher.example xn--bcher-kva.example");
        TestExpectations.equal(2, rules.getCanonicalRulesText().split("\n").length, "Case, wildcard and IDNA equivalents deduplicated");
        TestExpectations.require(rules.isDomainBlocked("shop.xn--bcher-kva.example"), "IDNA rule enforces ASCII wire name");
        TestExpectations.require(rules.isDomainBlocked("\\001.example.com"), "Escaped DNS label still respects blocked parent");

        for (String invalid : new String[] {"https://example.com", "example..com", "a".repeat(64) + ".com", "a.".repeat(128) + "com"}) {
            boolean rejected = false;

            try {
                new DomainBlockingRules(invalid);
            } catch (IllegalArgumentException expected) {
                rejected = true;
            }

            TestExpectations.require(rejected, "Invalid domain is reported rather than silently discarded");
        }
    }
}
