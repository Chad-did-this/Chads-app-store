package com.chad.htmlrunner.storage;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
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
    private long total;
    private int count;
    private final List<String> entries = new ArrayList<>();

    public WebsiteImporter(ContentResolver resolver) {
        this.resolver = resolver;
    }





    public List<String> copy(Uri uri, boolean folder, File destination) throws IOException {
        if (!destination.mkdirs()) throw new IOException("Cannot create project folder");
        if (folder) {
            copyFolder(uri, DocumentsContract.getTreeDocumentId(uri), destination, "", 0);
        } else {
            String name = "index.html";
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
            }
            if (!safeName(name) || !isHtml(name)) name = "index.html";
            copyFile(uri, new File(destination, name), name);
        }
        Collections.sort(entries, (a,b) -> {
            if (a.equalsIgnoreCase("index.html")) return b.equalsIgnoreCase("index.html") ? 0 : -1;
            if (b.equalsIgnoreCase("index.html")) return 1;
            return a.compareToIgnoreCase(b);
        });
        if (entries.isEmpty()) throw new IOException("No HTML files in this folder");
        return new ArrayList<>(entries);
    }





    private void copyFolder(Uri tree, String id, File dir, String prefix, int depth) throws IOException {
        if (depth > 32) throw new IOException("Folder nesting limit reached");
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE};
        try (Cursor cursor = resolver.query(children, columns, null, null, null)) {
            if (cursor == null) throw new IOException("Folder provider could not list files");
            while (cursor.moveToNext()) {
                if (++count > 5000) throw new IOException("Project has too many items");
                String name = cursor.getString(1);
                if (!safeName(name)) throw new IOException("Unsupported filename");
                File target = new File(dir, name);
                if (target.exists()) throw new IOException("Duplicate project filename: " + name);
                String relative = prefix + name;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2))) {
                    if (!target.mkdir()) throw new IOException("Cannot create folder");
                    copyFolder(tree, cursor.getString(0), target, relative + "/", depth + 1);
                } else {
                    copyFile(DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)), target, relative);
                }
            }
        }
    }





    private void copyFile(Uri uri, File target, String relative) throws IOException {
        try (InputStream input = resolver.openInputStream(uri);
             FileOutputStream output = new FileOutputStream(target)) {
            if (input == null) throw new IOException("Cannot read selected file");
            byte[] buffer = new byte[32768];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > 250L * 1024 * 1024) throw new IOException("Project exceeds 250 MB");
                if (Thread.currentThread().isInterrupted()) throw new IOException("Import canceled");
                output.write(buffer, 0, read);
            }
        }
        if (isHtml(relative)) entries.add(relative);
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
