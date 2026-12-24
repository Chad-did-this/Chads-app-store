package com.sett.sandboxserver;

import org.junit.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import static org.junit.Assert.*;

public class HttpAdapterTest {
    private Path root;
    private LocalHttpServer server;

    @Before public void start() throws Exception {
        root = Files.createTempDirectory("sandbox-http-");
        Store store = new Store(root);
        store.saveDraft("welcome.txt", "public".getBytes(StandardCharsets.UTF_8));
        store.saveDraft("private.txt", "secret".getBytes(StandardCharsets.UTF_8));
        store.publish("welcome.txt");
        server = new LocalHttpServer(store);
        server.start(3000, true);
    }

    @After public void stop() throws Exception {
        if (server != null) server.stop();
        if (root != null) {
            try (var walk = Files.walk(root)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }

    private HttpURLConnection request(String method, String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:8787" + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(2000);
        c.setReadTimeout(5000);
        c.setInstanceFollowRedirects(false);
        return c;
    }

    private int code(String method, String path) throws Exception {
        HttpURLConnection c = request(method, path);
        try { return c.getResponseCode(); }
        finally { c.disconnect(); }
    }

    @Test public void whitelistOverRealHttp() throws Exception {
        assertEquals(200, code("GET", "/status"));
        assertEquals(200, code("GET", "/files"));
        assertEquals(200, code("GET", "/read?name=welcome.txt"));
        assertEquals(200, code("GET", "/download?name=welcome.txt"));
        assertEquals(404, code("GET", "/read?name=private.txt"));
        assertEquals(403, code("GET", "/shutdown"));
        assertEquals(403, code("POST", "/files"));
        assertEquals(403, code("DELETE", "/read?name=welcome.txt"));
        assertEquals(403, code("GET", "/read?name=../private.txt"));
        assertEquals(403, code("GET", "/read?name=%2e%2e%2fprivate.txt"));
        assertEquals(403, code("GET", "/read?name=welcome.txt&cmd=shutdown"));
    }

    @Test public void directModeUsesSameAllowlistAndIgnoresTunnelHeaders() throws Exception {
        server.stop();
        server = new LocalHttpServer(new Store(root), new RequestLog(), "127.0.0.1", true);
        server.start(3000, true);
        assertEquals(403, code("GET", "/shutdown"));
        assertEquals(404, code("GET", "/read?name=private.txt"));
        HttpURLConnection c = request("GET", "/status");
        c.setRequestProperty("CF-Connecting-IP", "192.0.2.10");
        c.setRequestProperty("CF-Ray", "spoof");
        try (InputStream input = c.getInputStream()) { while (input.read()!=-1) {} }
        finally { c.disconnect(); }
        assertEquals("Direct", server.activity.snapshot().latest().source());
    }

    @Test public void responseHeaders() throws Exception {
        HttpURLConnection c = request("GET", "/download?name=welcome.txt");
        try {
            assertEquals(200, c.getResponseCode());
            assertEquals("attachment; filename=\"welcome.txt\"", c.getHeaderField("Content-Disposition"));
            assertEquals("nosniff", c.getHeaderField("X-Content-Type-Options"));
            assertTrue(c.getHeaderField("Cache-Control").contains("no-store"));
        } finally { c.disconnect(); }
    }
    @Test public void activityTracksRequestsAndExcludesAuthenticatedProbe() throws Exception {
        HttpURLConnection c = request("GET", "/status");
        c.setRequestProperty("X-Sandbox-Health", server.probeToken);
        try (InputStream input = c.getInputStream()) { while(input.read()!=-1) {} }
        finally { c.disconnect(); }
        assertEquals(1L, server.activity.snapshot().checks());
        assertEquals(0L, server.activity.snapshot().requests());

        c = request("GET","/download?name=welcome.txt");
        c.setRequestProperty("CF-Connecting-IP","192.0.2.10");
        c.setRequestProperty("CF-Ray","test");
        try (InputStream input=c.getInputStream()) { while(input.read()!=-1) {} }
        finally { c.disconnect(); }
        assertEquals(1L,server.activity.snapshot().allowed());
        assertEquals("Download file",server.activity.snapshot().latest().operation());
        assertEquals("Tunnel",server.activity.snapshot().latest().source());

        assertEquals(403,code("GET","/shutdown"));
        assertEquals(1L,server.activity.snapshot().rejected());
        assertEquals("Blocked",server.activity.snapshot().latest().outcome());
        assertEquals("Unlisted request",server.activity.snapshot().latest().operation());

        c = request("GET","/status");
        c.setRequestProperty("X-Sandbox-Health","not-the-token");
        try (InputStream input=c.getInputStream()) { while(input.read()!=-1) {} }
        finally { c.disconnect(); }
        assertEquals(3L,server.activity.snapshot().requests());
        assertEquals(1L,server.activity.snapshot().checks());
    }
}
