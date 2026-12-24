package com.sett.sandboxserver;

import java.io.IOException;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

final class PolicyTest {
    private static int passes;
    private static void verify(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        passes++;
        System.out.println("PASS " + message);
    }
    private static String text(PublicApi.Reply reply) {
        return new String(reply.body(), StandardCharsets.UTF_8);
    }

    public static void main(String[] args) throws Exception {
        Path workspace = Files.createTempDirectory("sandbox-policy-");
        try {
            Store storage = new Store(workspace);
            storage.saveDraft("welcome.txt", "public contents".getBytes(StandardCharsets.UTF_8));
            storage.saveDraft("secret.txt", "private contents".getBytes(StandardCharsets.UTF_8));
            storage.saveDraft("script.html", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
            storage.publish("welcome.txt");
            storage.publish("script.html");
            AtomicLong time = new AtomicLong();
            PublicApi api = new PublicApi(storage, time::get);

            verify(api.handle("GET", "/status", null, false).code() == 200, "GET_STATUS accepted");
            String listing = text(api.handle("GET", "/files", "", false));
            verify(listing.contains("welcome.txt") && !listing.contains("secret.txt"), "LIST_PUBLIC_FILES excludes drafts");
            verify(api.handle("GET", "/", null, false).code() == 200, "root browser listing accepted");
            verify(text(api.handle("GET", "/read", "name=welcome.txt", false)).equals("public contents"), "READ_PUBLIC_FILE accepted");
            PublicApi.Reply download = api.handle("GET", "/download", "name=welcome.txt", false);
            verify(download.code() == 200 && "welcome.txt".equals(download.attachment()), "DOWNLOAD_PUBLIC_FILE accepted");
            verify(api.handle("GET", "/read", "name=script.html", false).type().startsWith("text/plain"), "HTML file served as inert text");
            verify(api.handle("GET", "/read", "name=secret.txt", false).code() == 404, "private draft inaccessible");
            for (String method : new String[]{"POST","PUT","PATCH","DELETE","CONNECT","TRACE","OPTIONS","HEAD"}) {
                verify(api.handle(method, "/files", null, false).code() == 403, "method " + method + " denied");
            }
            for (String path : new String[]{"/shutdown","/kill","/execute","/shell","/hotspot","/upload","/delete","/settings","/admin","/Status","/files/","/unknown"}) {
                verify(api.handle("GET", path, "", false).code() == 403, "unlisted route " + path + " denied");
            }
            for (String query : new String[]{"name=../secret.txt","name=../../etc/passwd","name=%2e%2e%2fsecret.txt",
                    "name=/etc/passwd","name=..\\secret.txt","name=welcome.txt&name=secret.txt",
                    "name=welcome.txt&cmd=shutdown","name=welcome.txt%00","name=welcome.txt%0d%0a","name=welcome.txt;shutdown",
                    "name=welcome.txt&","name=.hidden","name=welcome..txt","name=", "foo=welcome.txt"}) {
                verify(api.handle("GET", "/read", query, false).code() == 403, "malformed filename/query denied: " + query);
            }
            verify(api.handle("GET", "/status", "cmd=shutdown", false).code() == 403, "extra command parameter denied");
            verify(api.handle("GET", "/files", "", true).code() == 403, "GET containing body/upgrade denied");
            Path outside = workspace.resolve("outside.txt");
            Files.writeString(outside, "private");
            Files.createSymbolicLink(workspace.resolve("published").resolve("escape.txt"), outside);
            verify(api.handle("GET", "/read", "name=escape.txt", false).code() == 404, "symlink cannot expose outside file");
            verify(!text(api.handle("GET", "/files", "", false)).contains("escape.txt"), "symlink omitted from listing");
            storage.unpublish("welcome.txt");
            verify(api.handle("GET", "/download", "name=welcome.txt", false).code() == 404, "unpublished copy inaccessible");
            verify(new String(storage.draft("welcome.txt"), StandardCharsets.UTF_8).equals("public contents"), "unpublish preserves private draft");
            boolean refused = false;
            try { storage.saveDraft("huge.txt", new byte[Store.MAX_FILE + 1]); } catch (IOException expected) { refused = true; }
            verify(refused, "storage rejects oversized file");

            PublicApi fresh = new PublicApi(storage, time::get);
            for (int i = 0; i < 60; i++) if (fresh.handle("GET", "/status", "", false).code() != 200)
                throw new AssertionError("Quota undercount");
            verify(fresh.handle("GET", "/status", "", false).code() == 429, "global 60-request quota enforced");
            time.set(60_000_000_000L);
            verify(fresh.handle("GET", "/status", "", false).code() == 200, "quota resets after one minute");
            verify(fresh.allowed() == 61 && fresh.denied() == 1, "request counters accurate");
            System.out.println("\n" + passes + " checks passed.");
        } finally {
            try (var walk = Files.walk(workspace)) {
                for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
