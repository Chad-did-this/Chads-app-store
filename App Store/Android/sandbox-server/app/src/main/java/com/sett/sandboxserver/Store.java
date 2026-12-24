package com.sett.sandboxserver;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

final class Store {
    static final int MAX_FILE = 1024 * 1024;
    static final int MAX_FILES = 50;
    private final Path drafts, published;

    Store(Path appFiles) throws IOException {
        drafts = Files.createDirectories(appFiles.resolve("drafts"));
        published = Files.createDirectories(appFiles.resolve("published"));
        if (Files.isSymbolicLink(drafts) || Files.isSymbolicLink(published))
            throw new IOException("Invalid storage directory");
    }

    static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,79}")
                && !name.contains("..") && !name.endsWith(".");
    }

    private static Path safe(Path folder, String name) throws IOException {
        if (!validName(name)) throw new IOException("Invalid filename");
        Path file = folder.resolve(name);
        if (!file.normalize().getParent().equals(folder.normalize()) || Files.isSymbolicLink(file))
            throw new IOException("Invalid file");
        return file;
    }

    private static List<String> list(Path folder) throws IOException {
        List<String> names = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder)) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                if (validName(name) && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)
                        && Files.size(p) <= MAX_FILE) names.add(name);
                if (names.size() >= MAX_FILES) break;
            }
        }
        Collections.sort(names);
        return names;
    }

    private static byte[] read(Path folder, String name) throws IOException {
        Path file = safe(folder, name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_FILE)
            throw new IOException("Not found");
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length > MAX_FILE) throw new IOException("File too large");
        return bytes;
    }

    private static void write(Path folder, String name, byte[] data) throws IOException {
        if (data.length > MAX_FILE) throw new IOException("Maximum file size is 1 MiB");
        Path target = safe(folder, name);
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS) && list(folder).size() >= MAX_FILES)
            throw new IOException("File limit reached");
        Path temp = Files.createTempFile(folder, ".write-", ".tmp");
        try {
            Files.write(temp, data);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    synchronized List<String> draftNames() throws IOException { return list(drafts); }
    synchronized List<String> publicNames() throws IOException { return list(published); }
    synchronized byte[] draft(String name) throws IOException { return read(drafts, name); }
    synchronized byte[] publicFile(String name) throws IOException { return read(published, name); }
    synchronized void saveDraft(String name, byte[] content) throws IOException { write(drafts, name, content); }
    synchronized void publish(String name) throws IOException { write(published, name, read(drafts, name)); }
    synchronized void unpublish(String name) throws IOException { Files.deleteIfExists(safe(published, name)); }
    synchronized void deleteDraft(String name) throws IOException { Files.deleteIfExists(safe(drafts, name)); }
}
