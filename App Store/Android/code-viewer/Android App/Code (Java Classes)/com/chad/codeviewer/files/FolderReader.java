package com.chad.codeviewer.files;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class FolderReader {
    public static final int MAX_FILE = 1024 * 1024;
    private static final int MAX_ZIP = 16 * 1024 * 1024;
    private static final int MAX_ENTRIES = 1500;

    public static final class Item {
        public final String name;
        public final boolean folder;
        public final Uri uri;
        public final List<Item> children = new ArrayList<>();
        public byte[] bytes;
        public boolean loaded;

        public Item(String name, boolean folder, Uri uri) {
            this.name = name; this.folder = folder; this.uri = uri;
        }
    }

    private final ContentResolver resolver;
    public FolderReader(ContentResolver resolver) { this.resolver = resolver; }

    public Item root(Uri tree) {
        String id = DocumentsContract.getTreeDocumentId(tree);
        Uri document = DocumentsContract.buildDocumentUriUsingTree(tree, id);
        return new Item(name(document), true, document);
    }

    public List<Item> children(Item parent) throws IOException {
        if (parent.loaded) return parent.children;
        String id = DocumentsContract.getDocumentId(parent.uri);
        Uri uri = DocumentsContract.buildChildDocumentsUriUsingTree(parent.uri, id);
        String[] projection = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE};

        long deadline = android.os.SystemClock.elapsedRealtime() + 45000;
        long delay = 250;
        IOException failure = null;

        while (!Thread.currentThread().isInterrupted()) {
            List<Item> result = new ArrayList<>();
            try (Cursor cursor = resolver.query(uri, projection, null, null, null)) {
                if (cursor == null) throw new IOException("Folder unavailable.");
                while (cursor.moveToNext()) {
                    String documentId = cursor.getString(0);
                    String displayName = cursor.getString(1);
                    if (documentId == null || displayName == null) continue;
                    boolean folder = DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2));
                    result.add(new Item(displayName, folder,
                        DocumentsContract.buildDocumentUriUsingTree(parent.uri, documentId)));
                }

                android.os.Bundle extras = cursor.getExtras();
                if (extras != null && extras.getBoolean(DocumentsContract.EXTRA_LOADING, false)) {
                    failure = new IOException("Cloud provider is still loading folder contents.");
                } else if (extras != null && extras.getString(DocumentsContract.EXTRA_ERROR) != null) {
                    failure = new IOException(extras.getString(DocumentsContract.EXTRA_ERROR));
                } else {
                    sort(result);
                    parent.children.clear();
                    parent.children.addAll(result);
                    parent.loaded = true;
                    return parent.children;
                }
            } catch (SecurityException e) {
                throw e;
            } catch (IOException | RuntimeException e) {
                failure = new IOException("Folder listing unavailable.", e);
            }

            if (android.os.SystemClock.elapsedRealtime() >= deadline) break;
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Folder loading cancelled.", e);
            }
            delay = Math.min(2000, delay * 2);
        }

        if (Thread.currentThread().isInterrupted()) throw new IOException("Folder loading cancelled.");
        throw new IOException("Folder did not finish loading. " +
            (failure == null ? "" : failure.getMessage()), failure);
    }

    public String name(Uri uri) {
        try (Cursor c = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (RuntimeException ignored) {}
        return "Selected file";
    }

    public Item file(Uri uri) { return new Item(name(uri), false, uri); }

    public static boolean cpp(String name) {
        return name.toLowerCase(Locale.ROOT).matches(".*\\.(cpp|cxx|cc|c|hpp|hxx|hh|h|ipp|inl|tpp|ixx|cppm|c\\+\\+)$");
    }

    public static boolean readable(String name) {
        return cpp(name) || name.toLowerCase(Locale.ROOT).matches(".*\\.(txt|md|json|xml|java|js|py|gradle|cmake|html|css|yaml|yml|ini|toml|sh|bat)$")
            || name.equalsIgnoreCase("CMakeLists.txt") || name.equalsIgnoreCase("Makefile");
    }

    public String read(Item item) throws IOException {
        byte[] bytes;
        if (item.bytes != null) bytes = item.bytes;
        else try (InputStream in = resolver.openInputStream(item.uri)) {
            if (in == null) throw new IOException("File unavailable.");
            bytes = readBounded(in, MAX_FILE);
        }
        String result = new String(bytes, StandardCharsets.UTF_8);
        if (result.startsWith("\uFEFF")) result = result.substring(1);
        if (result.indexOf('\0') >= 0) throw new IOException("Binary or unsupported text encoding.");
        return result;
    }

    public Item archive(Uri uri) throws IOException {
        Item root = new Item(name(uri), true, null);
        root.loaded = true;
        int count = 0, total = 0;
        try (InputStream raw = resolver.openInputStream(uri)) {
            if (raw == null) throw new IOException("ZIP unavailable.");
            try (ZipInputStream zip = new ZipInputStream(raw)) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (++count > MAX_ENTRIES) throw new IOException("ZIP has too many entries.");
                    String path = entry.getName();
                    String[] parts = path.split("/");
                    if (parts.length > 32 || path.startsWith("/") || path.indexOf('\\') >= 0) throw new IOException("Invalid ZIP path.");
                    Item current = root;
                    for (int i = 0; i < parts.length; i++) {
                        String part = parts[i];
                        if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IOException("Invalid ZIP path.");
                        boolean folder = entry.isDirectory() || i < parts.length - 1;
                        Item child = null;
                        for (Item candidate : current.children) if (candidate.name.equals(part)) { child = candidate; break; }
                        if (child == null) {
                            child = new Item(part, folder, null);
                            child.loaded = folder;
                            current.children.add(child);
                        } else if (child.folder != folder || !folder) throw new IOException("Duplicate ZIP path.");
                        current = child;
                    }
                    if (!entry.isDirectory()) {
                        byte[] data = readBounded(zip, MAX_FILE);
                        total += data.length;
                        if (total > MAX_ZIP) throw new IOException("ZIP exceeds uncompressed limit.");
                        if (readable(current.name)) current.bytes = data;
                    }
                    zip.closeEntry();
                }
            }
        }
        sortTree(root);
        return root;
    }

    private static byte[] readBounded(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int length;
        while ((length = in.read(buffer)) != -1) {
            if (out.size() + length > limit) throw new IOException("File exceeds 1 MB viewer limit.");
            out.write(buffer, 0, length);
        }
        return out.toByteArray();
    }

    private static void sort(List<Item> items) {
        items.sort(Comparator.comparing((Item item) -> !item.folder).thenComparing(item -> item.name, String.CASE_INSENSITIVE_ORDER));
    }

    private static void sortTree(Item item) {
        sort(item.children);
        for (Item child : item.children) if (child.folder) sortTree(child);
    }
}
