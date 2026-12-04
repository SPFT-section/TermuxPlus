package com.termux.terminal;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Watches the PTY output stream for download progress (apt/pkg, wget, curl, git, pip and
 * generic progress bars) and reports a single percentage. It never modifies the stream
 * and never touches shell execution.
 *
 * <p>Each {@link com.termux.terminal.TerminalSession} owns one {@link Parser} (line buffering
 * must not be shared between sessions); results are aggregated here and delivered to one
 * UI {@link Listener}. The per-item list (package / file names) is only kept for the
 * "details" dialog, see {@link #getHistory()}.</p>
 */
public final class TerminalDownloadTracker {

    public interface Listener {
        /**
         * @param name    current package / file name
         * @param percent 0-100, or -1 when the tool does not report a percentage
         * @param detail  the last progress line (ANSI stripped)
         * @param active  false once the download finished (percent == 100)
         */
        void onDownloadProgress(String name, int percent, String detail, boolean active);
    }

    private static final int MAX_HISTORY = 60;
    private static final int MAX_LINE = 1024;
    private static final long APT_PROGRESS_WINDOW_MS = 120_000L;

    private static final Pattern ANSI = Pattern.compile(
        "\u001b(?:\\[[0-?]*[ -/]*[@-~]|\\][^\u0007\u001b]*(?:\u0007|\u001b\\\\)|[()][A-Za-z0-9]|[78=>MDEHc])");

    private static final Pattern CURSOR_BREAK = Pattern.compile("\u001b[78]|\u001b\\[\\d*;?\\d*[Hf]");

    // apt / pkg
    private static final Pattern APT_GET = Pattern.compile("^Get:\\d+\\s+(\\S+)\\s+(.+)$");
    private static final Pattern APT_PROGRESS = Pattern.compile("Progress:\\s*\\[\\s*(\\d{1,3})%\\]");
    private static final Pattern APT_FETCHED = Pattern.compile("^Fetched\\s+[\\d.,]+\\s*\\S*B\\s+in\\b");
    // git
    private static final Pattern GIT = Pattern.compile(
        "(Receiving objects|Resolving deltas|Unpacking objects|Compressing objects|Updating files|Checking out files):\\s+(\\d{1,3})%");
    private static final Pattern GIT_CLONE = Pattern.compile("^Cloning into '(.+?)'");
    // wget
    private static final Pattern WGET = Pattern.compile("^(.*?)\\s*(\\d{1,3})%\\s*\\[");
    private static final Pattern WGET_SAVING = Pattern.compile("^Saving to:\\s*[\u2018'\"]?(.+?)[\u2019'\"]?$");
    private static final Pattern WGET_SAVED = Pattern.compile("[\u2018'\"]([^\u2019'\"]+)[\u2019'\"]\\s+saved\\s+\\[");
    // curl
    private static final Pattern CURL_BAR = Pattern.compile("#+\\s+(\\d{1,3})(?:\\.\\d+)?%");
    private static final Pattern CURL_TIME = Pattern.compile("^(?:\\d+:\\d\\d:\\d\\d|--:--:--)$");
    private static final Pattern INT = Pattern.compile("^\\d{1,3}$");
    // pip / generic
    private static final Pattern DOWNLOADING = Pattern.compile("^Downloading\\s+([A-Za-z0-9][^\\s]*)");
    private static final Pattern RATIO = Pattern.compile("(\\d+(?:\\.\\d+)?)/(\\d+(?:\\.\\d+)?)\\s*([kKMG]?i?B)\\b");
    private static final Pattern PERCENT = Pattern.compile("(?:^|[\\s\\[(])(\\d{1,3})(?:\\.\\d+)?%");
    private static final Pattern SPEED_OR_ETA = Pattern.compile("(?i)\\b[kMG]i?B/s\\b|\\beta\\b");

    // Aggregated state (guarded by LOCK).
    private static final Object LOCK = new Object();
    private static volatile Listener listener;
    private static final LinkedHashMap<String, Integer> history = new LinkedHashMap<String, Integer>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) { return size() > MAX_HISTORY; }
    };
    private static String currentName = "download";
    private static long lastAptGetAt = 0;

    private TerminalDownloadTracker() { }

    public static void setListener(Listener value) { listener = value; }

    /** Clears the listener only if it is still {@code value}: a newer activity may have replaced it. */
    public static void clearListener(Listener value) {
        synchronized (LOCK) { if (listener == value) listener = null; }
    }

    public static Parser newParser() { return new Parser(); }

    /** Human readable list of the items seen recently, newest last. For the details dialog. */
    public static String getHistory() {
        synchronized (LOCK) {
            if (history.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Integer> e : history.entrySet()) {
                int p = e.getValue();
                sb.append(p >= 100 ? "\u2713 100%  " : p >= 0 ? String.format(java.util.Locale.US, "\u2026 %3d%%  ", p) : "\u2026       ")
                    .append(e.getKey()).append('\n');
            }
            return sb.toString().trim();
        }
    }

    // ---- per session parser -------------------------------------------------------------

    public static final class Parser {
        private final StringBuilder line = new StringBuilder();
        private final java.nio.charset.CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE);
        private final java.nio.ByteBuffer carry = java.nio.ByteBuffer.allocate(8192);

        /** Called from the PTY reader thread for every chunk read. */
        public void accept(byte[] bytes, int offset, int length) {
            // Must never throw: an exception here would end the PTY reader thread.
            try {
                acceptUnsafe(bytes, offset, length);
            } catch (Throwable t) {
                line.setLength(0);
            }
        }

        private void acceptUnsafe(byte[] bytes, int offset, int length) {
            if (bytes == null || length <= 0) return;
            String chunk = decode(bytes, offset, length);
            // Cursor-positioning sequences (apt draws its bar with ESC 7 / ESC 8 / ESC[row;colf)
            // end a logical line even though no newline is sent.
            chunk = CURSOR_BREAK.matcher(chunk).replaceAll("\n");

            for (int i = 0; i < chunk.length(); i++) {
                char c = chunk.charAt(i);
                if (c == '\n' || c == '\r') {
                    flush();
                } else if (line.length() < MAX_LINE) {
                    line.append(c);
                } else {
                    line.delete(0, MAX_LINE / 2);
                    line.append(c);
                }
            }
            // Progress bars drawn with cursor movement (apt "Progress: [ 45%]") never send a
            // newline; look at the unfinished line too (idempotent, the buffer is kept).
            if (line.length() > 0 && line.indexOf("%") >= 0) process(line.toString());
        }

        /** UTF-8 decode that keeps an incomplete trailing sequence for the next chunk. */
        private String decode(byte[] bytes, int offset, int length) {
            if (carry.remaining() < length) carry.clear(); // pathological: drop leftovers, never overflow
            if (length > carry.capacity()) return new String(bytes, offset, length, StandardCharsets.UTF_8);
            carry.put(bytes, offset, length);
            carry.flip();
            java.nio.CharBuffer out = java.nio.CharBuffer.allocate(carry.remaining() + 1);
            decoder.reset();
            decoder.decode(carry, out, false);
            carry.compact();
            out.flip();
            return out.toString();
        }

        private void flush() {
            if (line.length() == 0) return;
            String s = line.toString();
            line.setLength(0);
            process(s);
        }
    }

    // ---- parsing ------------------------------------------------------------------------

    static void process(String raw) {
        String s = ANSI.matcher(raw).replaceAll("").replace("\u0000", "").trim();
        if (s.isEmpty() || s.length() < 3) return;
        Matcher m;

        // apt / pkg: "Get:1 <url> <dist> [<arch> <pkg> <arch> <ver>] [size]"
        if ((m = APT_GET.matcher(s)).find()) {
            String[] t = s.replaceAll("\\s*\\[[^\\]]*\\]\\s*$", "").split("\\s+");
            // package: Get:N url dist arch NAME arch version ; index file: Get:N url dist FILE
            String name = t.length >= 7 ? t[4] : t[t.length - 1];
            synchronized (LOCK) { lastAptGetAt = System.currentTimeMillis(); }
            update(name, -1, s, true);
            return;
        }
        if (APT_FETCHED.matcher(s).find()) {
            boolean had;
            synchronized (LOCK) { had = System.currentTimeMillis() - lastAptGetAt < APT_PROGRESS_WINDOW_MS; }
            if (had) { completePending(); update(null, 100, s, false); }
            return;
        }
        if ((m = APT_PROGRESS.matcher(s)).find()) {
            boolean recent;
            synchronized (LOCK) { recent = System.currentTimeMillis() - lastAptGetAt < APT_PROGRESS_WINDOW_MS; }
            if (recent) update(null, parsePercent(m.group(1)), s, parsePercent(m.group(1)) < 100);
            return;
        }

        // git
        if ((m = GIT_CLONE.matcher(s)).find()) { synchronized (LOCK) { currentName = m.group(1); } return; }
        if ((m = GIT.matcher(s)).find()) {
            int p = parsePercent(m.group(2));
            update("git: " + m.group(1), p, s, p < 100);
            return;
        }

        // wget
        if ((m = WGET_SAVING.matcher(s)).find()) { synchronized (LOCK) { currentName = m.group(1); } return; }
        if ((m = WGET_SAVED.matcher(s)).find()) { update(m.group(1), 100, s, false); return; }
        if ((m = WGET.matcher(s)).find() && s.indexOf(']') > m.end()) {
            int p = parsePercent(m.group(2));
            String name = m.group(1).trim();
            update(name.isEmpty() ? null : name, p, s, p < 100);
            return;
        }

        // curl progress meter: 12 columns, % Total / % Received / % Xferd ... then 3 time columns
        String[] t = s.split("\\s+");
        if (t.length == 12 && INT.matcher(t[0]).matches() && INT.matcher(t[2]).matches()
            && INT.matcher(t[4]).matches() && CURL_TIME.matcher(t[8]).matches()
            && CURL_TIME.matcher(t[9]).matches() && CURL_TIME.matcher(t[10]).matches()) {
            int p = parsePercent(t[0]);
            update("curl", p, s, p < 100);
            return;
        }
        if ((m = CURL_BAR.matcher(s)).find()) {
            int p = parsePercent(m.group(1));
            update("curl", p, s, p < 100);
            return;
        }

        // pip & friends
        if ((m = DOWNLOADING.matcher(s)).find()) {
            update(m.group(1), -1, s, true);
            return;
        }
        if ((m = RATIO.matcher(s)).find() && SPEED_OR_ETA.matcher(s).find()) {
            try {
                double a = Double.parseDouble(m.group(1)), b = Double.parseDouble(m.group(2));
                if (b > 0 && a <= b) {
                    int p = (int) Math.round(a * 100.0 / b);
                    update(null, p, s, p < 100);
                    return;
                }
            } catch (NumberFormatException ignored) { }
        }

        // Generic progress bar. Requires a bar or a speed/ETA so that "45% /data" in df
        // output, battery levels, etc. never show up as a download.
        if ((m = PERCENT.matcher(s)).find()
            && ((s.indexOf('[') >= 0 && s.indexOf(']') > s.indexOf('[')) || SPEED_OR_ETA.matcher(s).find())) {
            int p = parsePercent(m.group(1));
            update(null, p, s, p < 100);
        }
    }

    /** apt prints one "Fetched ..." line for the whole batch: every queued item is done. */
    private static void completePending() {
        synchronized (LOCK) {
            for (Map.Entry<String, Integer> e : history.entrySet()) {
                if (e.getValue() < 100) e.setValue(100);
            }
        }
    }

    private static int parsePercent(String v) {
        try { return Math.max(0, Math.min(100, Integer.parseInt(v))); } catch (NumberFormatException e) { return 0; }
    }

    private static void update(String name, int percent, String detail, boolean active) {
        String shown;
        synchronized (LOCK) {
            if (name != null && !name.isEmpty()) currentName = name;
            shown = currentName;
            if (percent >= 0 || !history.containsKey(shown)) history.put(shown, percent);
            if (percent < 0) { /* keep old percent if already known */ }
        }
        Listener l = listener;
        if (l != null) l.onDownloadProgress(shown, percent, detail, active);
    }

    /** For tests / unit use. */
    static List<String> historyNames() {
        synchronized (LOCK) { return new ArrayList<>(history.keySet()); }
    }
}
