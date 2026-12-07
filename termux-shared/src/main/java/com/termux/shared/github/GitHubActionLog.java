package com.termux.shared.github;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Append-only JSON-lines log of every GitHub action (API call, push, pull, build...).
 * Secrets are never written: callers must pass already-redacted text.
 */
public class GitHubActionLog {

    private final File logFile;

    public GitHubActionLog(File logFile) {
        this.logFile = logFile;
    }

    public synchronized void log(String action, String target, String result) {
        try {
            File parent = logFile.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            try (FileWriter w = new FileWriter(logFile, true)) {
                w.write("{\"time\":\"" + f.format(new Date()) + "\",\"action\":\"" + esc(action)
                        + "\",\"target\":\"" + esc(target) + "\",\"result\":\"" + esc(result) + "\"}\n");
            }
        } catch (IOException ignored) {
            // Logging must never break the actual operation.
        }
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }
}
