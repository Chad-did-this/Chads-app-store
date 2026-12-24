package com.sett.sandboxserver;

import java.net.*;
import javax.net.ssl.SSLException;

final class TunnelDiagnosticsTest {
    private static void check(boolean value, String name) {
        if(!value)throw new AssertionError(name);
        System.out.println("PASS "+name);
    }
    public static void main(String[] args) {
        check(TunnelDiagnostics.issue("failed to request quick Tunnel: lookup api.trycloudflare.com: no such host").contains("resolve"),"DNS provisioning failure understood");
        check(TunnelDiagnostics.issue("failed to provision quick tunnel status 429").contains("rate limited"),"Cloudflare rate limit understood");
        check(TunnelDiagnostics.issue("edge discovery: error looking up Cloudflare edge IPs: DNS query failed").contains("DNS"),"edge DNS failure understood");
        check(TunnelDiagnostics.issue("failed to dial edge: QUIC handshake timeout").contains("7844"),"transport failure understood");
        check(TunnelDiagnostics.issue("x509: certificate signed by unknown authority").contains("certificate"),"TLS error understood");
        check(TunnelDiagnostics.issue("Incorrect Usage: flag provided but not defined").contains("startup options"),"invalid client flags diagnosed");
        check(TunnelDiagnostics.issue("AccountTag secret-token abcdef").isEmpty(),"raw secrets never become status labels");
        check(TunnelDiagnostics.checkStatus(200,true).isEmpty(),"matching status is ready");
        check(TunnelDiagnostics.checkStatus(200,false).contains("not with this server"),"wrong response rejected");
        check(TunnelDiagnostics.checkStatus(502,false).contains("HTTP 502"),"unreachable origin reported");
        check(TunnelDiagnostics.checkException(new UnknownHostException("arbitrary-host")).contains("not resolved"),"public DNS failure reported");
        check(TunnelDiagnostics.checkException(new SocketTimeoutException("private-data")).contains("timed out"),"public HTTPS timeout reported");
        System.out.println("12 tunnel diagnosis checks passed.");
    }
}
