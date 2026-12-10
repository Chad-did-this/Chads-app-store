package checks.dns;

import com.chads.localvpn.dns.DomainRules;
import checks.support.TestExpectations;

public final class DomainRuleChecks {
    private DomainRuleChecks() {}

    public static void domainMatching() {
        DomainRules rules = new DomainRules("Example.com\n*.tracker.net\n");
        TestExpectations.require(rules.blocks("www.example.com."), "Apex rule includes subdomains");
        TestExpectations.require(rules.blocks("TRACKER.NET"), "Rule matching ignores case");
        TestExpectations.require(!rules.blocks("notexample.com"), "Unrelated prefix remains allowed");
        TestExpectations.require(!rules.blocks("example.com.evil.net"), "Unrelated suffix remains allowed");
    }
}
