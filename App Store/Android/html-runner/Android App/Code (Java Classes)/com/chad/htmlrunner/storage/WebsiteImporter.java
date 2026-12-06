package com.chad.htmlrunner.storage;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class WebsiteImporter {
    private final ContentResolver resolver;
    private final CancellationSignal cancellation;
    private long total;
    private int count;
    private final List<String> entries = new ArrayList<>();

    public WebsiteImporter(ContentResolver resolver) {
        this(resolver, new CancellationSignal());
    }

    public WebsiteImporter(ContentResolver resolver, CancellationSignal cancellation) {
        this.resolver = resolver;
        this.cancellation = cancellation;
    }

    public List<String> copy(Uri uri, boolean folder, File destination) throws IOException {
        checkCanceled();
        if (!destination.mkdirs()) throw new IOException("Cannot create project folder");

        if (folder) {
            copyFolder(uri, DocumentsContract.getTreeDocumentId(uri), destination, "", 0);
        } else {
            String name = "index.html";
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                    null, null, null, cancellation)) {
                if (cursor != null && cursor.moveToFirst())
                    name = cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME));
            }
            if (!safeName(name) || !isHtml(name)) name = "index.html";
            copyFile(uri, new File(destination, name), name);
        }

        checkCanceled();
        Collections.sort(entries, (a, b) -> {
            if (a.equalsIgnoreCase("index.html")) return b.equalsIgnoreCase("index.html") ? 0 : -1;
            if (b.equalsIgnoreCase("index.html")) return 1;
            return a.compareToIgnoreCase(b);
        });

        if (entries.isEmpty()) throw new IOException("No HTML files in this folder");
        return new ArrayList<>(entries);
    }

    private void copyFolder(Uri tree, String id, File dir, String prefix, int depth) throws IOException {
        checkCanceled();
        if (depth > 32) throw new IOException("Folder nesting limit reached");

        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        String label = prefix.isEmpty() ? "selected folder" : prefix;
        List<ProviderDirectoryReader.Entry> documents =
            new ProviderDirectoryReader(resolver, cancellation).read(children, label);

        for (ProviderDirectoryReader.Entry document : documents) {
            checkCanceled();
            if (++count > 5000) throw new IOException("Project has too many items");
            if (!safeName(document.name)) throw new IOException("Unsupported filename in " + label);

            File target = new File(dir, document.name);
            if (target.exists()) throw new IOException("Duplicate project filename: " + document.name);
            String relative = prefix + document.name;

            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(document.type)) {
                if (!target.mkdir()) throw new IOException("Cannot create folder: " + relative);
                copyFolder(tree, document.id, target, relative + "/", depth + 1);
            } else {
                copyFile(DocumentsContract.buildDocumentUriUsingTree(tree, document.id), target, relative);
            }
        }
    }

    private void copyFile(Uri uri, File target, String relative) throws IOException {
        checkCanceled();
        try (InputStream input = resolver.openInputStream(uri);
             FileOutputStream output = new FileOutputStream(target)) {
            if (input == null) throw new IOException("Cannot read selected file: " + relative);
            byte[] buffer = new byte[32768];
            int read;

            while ((read = input.read(buffer)) != -1) {
                checkCanceled();
                total += read;
                if (total > 250L * 1024 * 1024) throw new IOException("Project exceeds 250 MB");
                output.write(buffer, 0, read);
            }
        } catch (IOException failure) {
            throw new IOException("Could not import file: " + relative + "\n" + failure.getMessage(), failure);
        }

        if (isHtml(relative)) entries.add(relative);
    }

    private void checkCanceled() throws IOException {
        cancellation.throwIfCanceled();
        if (Thread.currentThread().isInterrupted()) throw new IOException("Import canceled");
    }

    private static boolean safeName(String name) {
        return name != null && !name.isEmpty() && !name.equals(".") && !name.equals("..")
            && !name.contains("/") && !name.contains("\\") && name.indexOf(0) < 0;
    }

    private static boolean isHtml(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".html") || lower.endsWith(".htm");
    }

    public static void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        file.delete();
    }
}
