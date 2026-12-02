package com.chad.rammanager.control;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public final class RamControlService extends IRamControl.Stub {
    public RamControlService() {}

    private String run(String... args) {
        Process process = null;
        try {
            process = new ProcessBuilder(args).redirectErrorStream(true).start();
            final InputStream stream = process.getInputStream();
            final ByteArrayOutputStream output = new ByteArrayOutputStream();
            Thread reader = new Thread(() -> {
                try (InputStream input = stream) {
                    byte[] buffer = new byte[4096];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        int room = 180000 - output.size();
                        if (room > 0) output.write(buffer, 0, Math.min(room, count));
                    }
                } catch (Exception ignored) {}
            });
            reader.start();
            if (!process.waitFor(12, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return "ERROR: command timed out";
            }
            reader.join(1000);
            if (reader.isAlive()) return "ERROR: output incomplete";
            String value = new String(output.toByteArray(), StandardCharsets.UTF_8).trim();
            if (process.exitValue() != 0) return "ERROR: " + value;
            return value;
        } catch (Exception error) {
            return "ERROR: " + error.getMessage();
        } finally {
            if (process != null) process.destroy();
        }
    }

    @Override public String readLimit() {
        return run("/system/bin/device_config", "get", "activity_manager", "max_cached_processes");
    }

    @Override public String writeLimit(int limit) {
        if (limit < 1 || limit > 1024) return "ERROR: invalid limit";
        String result = run("/system/bin/device_config", "put", "activity_manager", "max_cached_processes", Integer.toString(limit));
        if (result.startsWith("ERROR:")) return result;
        String actual = readLimit();
        return Integer.toString(limit).equals(actual) ? "OK: stored value " + actual : "ERROR: readback returned " + actual;
    }

    @Override public String clearLimit() {
        String result = run("/system/bin/device_config", "delete", "activity_manager", "max_cached_processes");
        if (result.startsWith("ERROR:")) return result;
        String actual = readLimit();
        return "null".equals(actual) ? "OK: override removed" : "ERROR: readback returned " + actual;
    }

    @Override public String diagnostics() {
        String constants = run("/system/bin/dumpsys", "activity", "settings");
        StringBuilder relevant = new StringBuilder();
        for (String line : constants.split("\n")) {
            String lower = line.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("cached") || lower.contains("freezer") || lower.contains("max_empty")) relevant.append(line).append('\n');
        }
        if (constants.startsWith("ERROR:")) relevant.append(constants);
        return "Stored cached-process override: " + readLimit() + "\n\nEffective activity manager settings (when exposed):\n" + relevant + "\nRecent process exits (system report):\n" + run("/system/bin/dumpsys", "activity", "exit-info");
    }

    @Override public void destroy() {
        System.exit(0);
    }
}