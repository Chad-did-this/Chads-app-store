package com.sett.sandboxserver;

import org.junit.Test;
import java.net.InetAddress;
import static org.junit.Assert.*;

public class DirectAddressTest {
    @Test public void excludesPrivateAndSharedAddresses() throws Exception {
        for (String host : new String[]{"0.0.0.0","127.0.0.1","10.0.0.1","172.16.0.1",
                "192.168.43.1","100.64.0.1","100.127.255.255","169.254.1.2","192.0.2.1",
                "198.18.0.1","198.51.100.1","203.0.113.1","224.0.0.1","::","::1",
                "fe80::1","fc00::1","fd00::1","2001:db8::1","ff02::1"})
            assertFalse(host, DirectAddress.eligible(InetAddress.getByName(host)));
        assertTrue(DirectAddress.eligible(InetAddress.getByName("8.8.8.8")));
        assertTrue(DirectAddress.eligible(InetAddress.getByName("2606:4700::1")));
        assertEquals("http://[2606:4700::1]:8787", DirectAddress.url("2606:4700::1",8787));
        assertEquals("http://8.8.8.8:8787", DirectAddress.url("8.8.8.8",8787));
    }
}
