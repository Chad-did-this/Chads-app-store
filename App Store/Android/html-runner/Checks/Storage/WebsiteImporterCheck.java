package com.chad.htmlrunner.storage;

import android.content.ContentResolver;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.provider.DocumentsContract;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

public final class WebsiteImporterCheck {
    public static void main(String[] arguments) throws Exception {
        completeImport(false, false);
        completeImport(true, false);
        completeImport(true, true);
        singleFile();
        loadingWithoutNotification();
        providerError();
        loadingTimeout();
        cancellation();
        unsafeName();
        noHtml();

        if (arguments.length == 2 && arguments[0].equals("--project")) {
            realProject(new File(arguments[1]));
        }

        System.out.println("PASS: ready/partial cloud folders, reordered columns, provider errors, timeout, cancellation, unsafe names and missing HTML.");
    }

    private static void completeImport(boolean partial, boolean reorder) throws Exception {
        File destination = temporaryProject();
        FakeResolver resolver = fixture(partial);
        resolver.reorder = reorder;

        try {
            List<String> entries = new WebsiteImporter(resolver).copy(Uri.parse("tree:root"), true, destination);
            require(entries.equals(List.of("index.html")), "Wrong HTML entry");
            for (Node node : resolver.nodes.values()) {
                if (node.bytes == null) continue;
                require(java.util.Arrays.equals(Files.readAllBytes(new File(destination, node.path).toPath()), node.bytes),
                    "File content missing or changed: " + node.path);
            }
            if (partial) require(resolver.queries.get("Screen Components") >= 2, "Loading folder was not queried again");
            require(resolver.observers.isEmpty(), "Import leaked a provider observer");
        } finally {
            WebsiteImporter.remove(destination.getParentFile());
        }
    }

    private static void providerError() throws Exception {
        FakeResolver resolver = fixture(true);
        resolver.error = "Cloud account unavailable";
        boolean failed = false;
        try {
            new ProviderDirectoryReader(resolver, new CancellationSignal(), 30)
                .read(Uri.parse("children:root"), "selected folder");
        } catch (IOException expected) {
            failed = expected.getMessage().contains("Cloud account unavailable");
        }
        require(failed, "Provider error was hidden");
        require(resolver.observers.isEmpty(), "Error leaked an observer");
    }

    private static void singleFile() throws Exception {
        File destination = temporaryProject();
        FakeResolver resolver = fixture(false);
        try {
            List<String> entries = new WebsiteImporter(resolver).copy(Uri.parse("document:index.html"), false, destination);
            require(entries.equals(List.of("index.html")), "Single HTML file did not open");
            require(destination.list().length == 1, "Single-file import copied unrelated files");
            require(java.util.Arrays.equals(resolver.nodes.get("index.html").bytes,
                Files.readAllBytes(new File(destination, "index.html").toPath())), "Single HTML content changed");
        } finally {
            WebsiteImporter.remove(destination.getParentFile());
        }
    }

    private static void loadingWithoutNotification() throws Exception {
        FakeResolver resolver = fixture(true);
        resolver.notifyChanges = false;
        List<ProviderDirectoryReader.Entry> entries = new ProviderDirectoryReader(resolver, new CancellationSignal(), 3000)
            .read(Uri.parse("children:root"), "selected folder");
        require(entries.size() == 3, "Missed notification left a partial directory");
        require(resolver.queries.get("root") == 2, "Loading directory was not retried");
        require(resolver.observers.isEmpty(), "Polling leaked an observer");
    }

    private static void loadingTimeout() throws Exception {
        FakeResolver resolver = fixture(true);
        resolver.neverReady = true;
        boolean failed = false;
        try {
            new ProviderDirectoryReader(resolver, new CancellationSignal(), 25)
                .read(Uri.parse("children:root"), "selected folder");
        } catch (IOException expected) {
            failed = expected.getMessage().contains("Timed out");
        }
        require(failed, "Incomplete listing was accepted after timeout");
        require(resolver.observers.isEmpty(), "Timeout leaked an observer");
    }

    private static void cancellation() throws Exception {
        FakeResolver resolver = fixture(true);
        resolver.neverReady = true;
        CancellationSignal cancellation = new CancellationSignal();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try {
                new ProviderDirectoryReader(resolver, cancellation, 5000)
                    .read(Uri.parse("children:root"), "selected folder");
                failure.set(new AssertionError("Canceled listing was accepted"));
            } catch (OperationCanceledException expected) {
            } catch (Throwable unexpected) {
                failure.set(unexpected);
            }
        });
        worker.start();
        long deadline = System.nanoTime() + 2_000_000_000L;
        while (resolver.observers.isEmpty() && System.nanoTime() < deadline) Thread.yield();
        cancellation.cancel();
        worker.join(2000);
        require(!worker.isAlive(), "Cancellation did not wake the listing wait");
        require(failure.get() == null, "Cancellation failed: " + failure.get());
        require(resolver.observers.isEmpty(), "Cancellation leaked an observer");
    }

    private static void unsafeName() throws Exception {
        File destination = temporaryProject();
        FakeResolver resolver = fixture(false);
        resolver.nodes.get("Screen Components/Home Screen.js").name = "../escape.js";
        boolean failed = false;
        try {
            new WebsiteImporter(resolver).copy(Uri.parse("tree:root"), true, destination);
        } catch (IOException expected) {
            failed = expected.getMessage().contains("Unsupported filename");
        } finally {
            WebsiteImporter.remove(destination.getParentFile());
        }
        require(failed, "Path traversal filename was accepted");
    }

    private static void noHtml() throws Exception {
        File destination = temporaryProject();
        FakeResolver resolver = new FakeResolver(false);
        resolver.add("notes.txt", "plain text");
        boolean failed = false;
        try {
            new WebsiteImporter(resolver).copy(Uri.parse("tree:root"), true, destination);
        } catch (IOException expected) {
            failed = expected.getMessage().contains("No HTML");
        } finally {
            WebsiteImporter.remove(destination.getParentFile());
        }
        require(failed, "Project without HTML was accepted");
    }

    private static void realProject(File source) throws Exception {
        FakeResolver resolver = new FakeResolver(true);
        try (java.util.stream.Stream<java.nio.file.Path> paths = Files.walk(source.toPath())) {
            for (java.nio.file.Path path : paths.filter(Files::isRegularFile).toList()) {
                String relative = source.toPath().relativize(path).toString().replace(File.separatorChar, '/');
                resolver.add(relative, Files.readAllBytes(path));
            }
        }
        File destination = temporaryProject();
        int verified = 0;
        try {
            new WebsiteImporter(resolver).copy(Uri.parse("tree:root"), true, destination);
            for (Node node : resolver.nodes.values()) {
                if (node.bytes == null) continue;
                require(java.util.Arrays.equals(node.bytes, Files.readAllBytes(new File(destination, node.path).toPath())),
                    "Real project import changed: " + node.path);
                verified++;
            }
            require(resolver.observers.isEmpty(), "Real project import leaked observers");
            System.out.println("PASS: actual split project imported through partial cloud listings; " + verified + " files match exactly.");
        } finally {
            WebsiteImporter.remove(destination.getParentFile());
        }
    }

    private static FakeResolver fixture(boolean partial) {
        FakeResolver resolver = new FakeResolver(partial);
        resolver.add("index.html", "<main></main><script src=\"Screen%20Components/Home%20Screen.js\"></script>");
        resolver.add("Screen Components/Home Screen.js", "document.querySelector('main').textContent='Loaded';");
        resolver.add("Styles/Page Layout.css", "main { color: black; }");
        resolver.add("Screen Components/Plus+Percent%.js", "const path = 'plus and percent';");
        return resolver;
    }

    private static File temporaryProject() throws IOException {
        return new File(Files.createTempDirectory("html-runner-check").toFile(), "project");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static final class Node {
        final String path;
        String name;
        final byte[] bytes;

        Node(String path, byte[] bytes) {
            this.path = path;
            this.name = path.substring(path.lastIndexOf('/') + 1);
            this.bytes = bytes;
        }
    }

    static final class FakeResolver extends ContentResolver {
        final Map<String,Node> nodes = new LinkedHashMap<>();
        final Map<String,Integer> queries = new HashMap<>();
        final Map<String,ContentObserver> observers = new java.util.concurrent.ConcurrentHashMap<>();
        final boolean partial;
        boolean reorder;
        boolean neverReady;
        boolean notifyChanges = true;
        String error;

        FakeResolver(boolean partial) {
            this.partial = partial;
            nodes.put("root", new Node("", null));
        }

        void add(String path, String text) { add(path, text.getBytes(StandardCharsets.UTF_8)); }

        void add(String path, byte[] bytes) {
            int slash = path.lastIndexOf('/');
            if (slash > 0) {
                String parent = path.substring(0, slash);
                String[] segments = parent.split("/");
                String current = "";
                for (String segment : segments) {
                    current += (current.isEmpty() ? "" : "/") + segment;
                    nodes.putIfAbsent(current, new Node(current, null));
                }
            }
            nodes.put(path, new Node(path, bytes));
        }

        @Override public Cursor query(Uri uri, String[] columns, String selection, String[] arguments, String order) {
            if (uri.toString().startsWith("document:")) {
                Node file = nodes.get(uri.toString().substring("document:".length()));
                return new FakeCursor(columns, List.<String[]>of(new String[]{file.name}), false, null, () -> {});
            }
            String id = uri.toString().replace("children:", "");
            int attempt = queries.merge(id, 1, Integer::sum);
            boolean loading = neverReady || (partial && attempt == 1);
            List<Node> children = new ArrayList<>();
            String prefix = id.equals("root") ? "" : id + "/";

            for (Node node : nodes.values()) {
                if (node.path.startsWith(prefix) && !node.path.equals(prefix)
                        && !node.path.substring(prefix.length()).contains("/")) children.add(node);
            }

            if (loading) children = id.equals("root") && !children.isEmpty()
                ? children.subList(0, 1) : List.of();

            String[] actualColumns = columns.clone();
            if (reorder) {
                for (int left = 0, right = actualColumns.length - 1; left < right; left++, right--) {
                    String value = actualColumns[left]; actualColumns[left] = actualColumns[right]; actualColumns[right] = value;
                }
            }

            List<String[]> rows = new ArrayList<>();
            for (Node child : children) {
                String[] row = new String[actualColumns.length];
                for (int column = 0; column < actualColumns.length; column++) {
                    if (actualColumns[column].equals(DocumentsContract.Document.COLUMN_DOCUMENT_ID)) row[column] = child.path;
                    else if (actualColumns[column].equals(DocumentsContract.Document.COLUMN_DISPLAY_NAME)) row[column] = child.name;
                    else row[column] = child.bytes == null ? DocumentsContract.Document.MIME_TYPE_DIR : "text/plain";
                }
                rows.add(row);
            }

            Runnable completed = () -> {
                ContentObserver observer = observers.get(uri.toString());
                if (loading && !neverReady && notifyChanges && observer != null) observer.onChange(false);
            };
            return new FakeCursor(actualColumns, rows, loading, error, completed);
        }

        @Override public InputStream openInputStream(Uri uri) throws IOException {
            Node node = nodes.get(uri.toString().replace("document:", ""));
            if (node == null || node.bytes == null) throw new IOException("Unknown file");
            return new ByteArrayInputStream(node.bytes);
        }

        @Override public void registerContentObserver(Uri uri, boolean descendants, ContentObserver observer) {
            observers.put(uri.toString(), observer);
        }
        @Override public void unregisterContentObserver(ContentObserver observer) {
            observers.values().removeIf(value -> value == observer);
        }
    }

    static final class FakeCursor implements Cursor {
        private final String[] columns;
        private final List<String[]> rows;
        private final boolean loading;
        private final String error;
        private final Runnable closed;
        private int row = -1;

        FakeCursor(String[] columns, List<String[]> rows, boolean loading, String error, Runnable closed) {
            this.columns = columns; this.rows = rows; this.loading = loading; this.error = error; this.closed = closed;
        }
        @Override public boolean moveToFirst() { row = 0; return !rows.isEmpty(); }
        @Override public boolean moveToNext() { return ++row < rows.size(); }
        @Override public String getString(int column) { return rows.get(row)[column]; }
        @Override public int getColumnIndexOrThrow(String name) {
            for (int index = 0; index < columns.length; index++)
                if (columns[index].equals(name)) return index;
            throw new IllegalArgumentException(name);
        }
        @Override public Bundle getExtras() {
            Bundle extras = new Bundle();
            extras.putBoolean(DocumentsContract.EXTRA_LOADING, loading);
            if (error != null) extras.putString(DocumentsContract.EXTRA_ERROR, error);
            return extras;
        }
        @Override public void close() { closed.run(); }
    }
}
