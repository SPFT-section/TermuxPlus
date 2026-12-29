package com.termux.plus;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.termux.shared.termux.TermuxConstants;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * TermuxPlus helpers: paths inside the Termux prefix, running commands in the Termux environment,
 * installing/converting the bundled Termux:API apt package and managing boot scripts.
 *
 * Everything here is deliberately dependency free so it also works before the bootstrap has been
 * installed.
 */
public final class PlusSetup {

    public static final String PREFIX = "/data/data/com.termux/files/usr";
    public static final String HOME = "/data/data/com.termux/files/home";
    public static final String BOOT_DIR = HOME + "/.termux/boot";
    public static final String PREFIX_BIN = PREFIX + "/bin";
    public static final String TMP_DIR = PREFIX + "/tmp";

    public static final String API_DEB_ASSET = "termuxplus/termux-api.deb";
    public static final String API_COMPONENT = "com.termux/.ApiReceiver";
    private static final String API_BROADCAST_BIN = PREFIX + "/libexec/termux-api-broadcast";
    private static final String API_LIBRARY = PREFIX + "/lib/libtermux-api.so";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TermuxPlusSetup");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private PlusSetup() {
    }

    public interface ResultCallback {
        void onResult(boolean ok, String message);
    }

    public static final class CommandResult {
        public final int exitCode;
        public final String stdout;
        public final String stderr;

        CommandResult(int exitCode, String stdout, String stderr) {
            this.exitCode = exitCode;
            this.stdout = stdout;
            this.stderr = stderr;
        }

        public boolean isOk() {
            return exitCode == 0;
        }

        public String combinedOutput() {
            StringBuilder sb = new StringBuilder();
            if (stdout != null && !stdout.isEmpty()) sb.append(stdout);
            if (stderr != null && !stderr.isEmpty()) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(stderr);
            }
            return sb.toString().trim();
        }
    }

    // ------------------------------------------------------------------------------------
    // Environment
    // ------------------------------------------------------------------------------------

    public static boolean isBootstrapInstalled() {
        return new File(PREFIX_BIN + "/bash").exists() && new File(PREFIX_BIN + "/pkg").exists();
    }

    public static Map<String, String> buildEnvironment() {
        Map<String, String> env = new HashMap<>(System.getenv());
        env.put("PATH", PREFIX_BIN + ":" + PREFIX_BIN + "/applets:/system/bin:/system/xbin");
        env.put("HOME", HOME);
        env.put("PREFIX", PREFIX);
        env.put("TMPDIR", TMP_DIR);
        env.put("LD_LIBRARY_PATH", PREFIX + "/lib");
        env.put("LANG", "en_US.UTF-8");
        env.put("LC_ALL", "en_US.UTF-8");
        env.put("TERM", "xterm-256color");
        env.put("SHELL", PREFIX_BIN + "/bash");
        env.put("TERMUX_APP_PID", String.valueOf(android.os.Process.myPid()));
        return env;
    }

    /**
     * Run a command in the Termux environment. Never call on the main thread.
     */
    public static CommandResult runCommand(long timeoutSeconds, String... command) {
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.environment().clear();
            builder.environment().putAll(buildEnvironment());
            builder.directory(new File(HOME));
            builder.redirectErrorStream(false);
            process = builder.start();

            StreamCollector out = new StreamCollector(process.getInputStream());
            StreamCollector err = new StreamCollector(process.getErrorStream());
            out.start();
            err.start();

            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new CommandResult(-1, out.get(), err.get() + "\n(หมดเวลา " + timeoutSeconds + " วินาที)");
            }
            out.join(2000);
            err.join(2000);
            return new CommandResult(process.exitValue(), out.get(), err.get());
        } catch (Exception e) {
            return new CommandResult(-1, "", e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            if (process != null) process.destroy();
        }
    }

    private static final class StreamCollector extends Thread {
        /** Keep only this much, so a chatty command cannot exhaust the app's memory. */
        private static final int LIMIT = 256 * 1024;
        private volatile boolean truncated;
        private final InputStream input;
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        StreamCollector(InputStream input) {
            this.input = input;
            setDaemon(true);
        }

        @Override
        public void run() {
            byte[] chunk = new byte[8192];
            int read;
            try {
                while ((read = input.read(chunk)) != -1) {
                    // Keep draining after the limit, or the process would block on a full pipe.
                    int room = LIMIT - buffer.size();
                    if (room > 0) buffer.write(chunk, 0, Math.min(room, read));
                    if (read > room) truncated = true;
                }
            } catch (IOException ignored) {
            }
        }

        String get() {
            String text = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            return truncated ? text + "\n… (ตัดผลลัพธ์ / output truncated)" : text;
        }
    }

    // ------------------------------------------------------------------------------------
    // Termux:API integration
    // ------------------------------------------------------------------------------------

    public static boolean isApiPackageInstalled() {
        return new File(PREFIX + "/libexec/termux-api").exists()
            || new File(API_BROADCAST_BIN).exists();
    }

    public static boolean isApiPackagePatched() {
        return containsBytes(API_BROADCAST_BIN, API_COMPONENT)
            && containsBytes(API_LIBRARY, API_COMPONENT);
    }

    private static boolean containsBytes(String path, String needle) {
        File file = new File(path);
        if (!file.isFile()) return false;
        byte[] pattern = needle.getBytes(StandardCharsets.US_ASCII);
        try (InputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) Math.min(file.length(), 4 * 1024 * 1024)];
            int off = 0;
            while (off < data.length) {
                int read = in.read(data, off, data.length - off);
                if (read < 0) break;
                off += read;
            }
            return indexOf(data, pattern, off) >= 0;
        } catch (IOException e) {
            return false;
        }
    }

    private static int indexOf(byte[] data, byte[] pattern, int length) {
        outer:
        for (int i = 0; i <= length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    /** Snapshot of the setup state; computed off the main thread (reads up to 8 MB of files). */
    public static final class Status {
        public final boolean bootstrap;
        public final boolean apiInstalled;
        public final boolean apiPatched;
        public final int bootScripts;

        Status(boolean bootstrap, boolean apiInstalled, boolean apiPatched, int bootScripts) {
            this.bootstrap = bootstrap;
            this.apiInstalled = apiInstalled;
            this.apiPatched = apiPatched;
            this.bootScripts = bootScripts;
        }
    }

    public interface StatusCallback {
        void onStatus(Status status);
    }

    /** Collects the setup state on the background executor and reports it on the main thread. */
    public static void loadStatus(final StatusCallback callback) {
        EXECUTOR.execute(() -> {
            final boolean bootstrap = isBootstrapInstalled();
            final boolean installed = bootstrap && isApiPackageInstalled();
            final boolean patched = bootstrap && isApiPackagePatched();
            final int scripts = listBootScripts().size();
            final Status status = new Status(bootstrap, installed, patched, scripts);
            MAIN.post(() -> callback.onStatus(status));
        });
    }

    /**
     * Installs (or repairs) the bundled, receiver-patched Termux:API shell package.
     * Runs in the background and reports back on the main thread.
     */
    public static void ensureApiPackage(final Context context, final ResultCallback callback) {
        EXECUTOR.execute(() -> {
            if (!isBootstrapInstalled()) {
                post(callback, false, "ยังไม่ได้ติดตั้ง Termux bootstrap — เปิด Terminal ก่อนหนึ่งครั้ง");
                return;
            }

            if (isApiPackagePatched()) {
                configureAptHold();
                post(callback, true, "TermuxPlus API พร้อมใช้งาน");
                return;
            }

            String message;
            boolean ok;
            try {
                File temp = new File(TMP_DIR);
                if (!temp.exists() && !temp.mkdirs()) {
                    post(callback, false, "สร้าง " + TMP_DIR + " ไม่สำเร็จ");
                    return;
                }
                File deb = new File(temp, "termux-api-termuxplus.deb");
                copyAsset(context, API_DEB_ASSET, deb);

                CommandResult result = runCommand(180, PREFIX_BIN + "/dpkg", "-i", "--force-depends", deb.getAbsolutePath());
                ok = isApiPackagePatched();
                if (ok) {
                    configureAptHold();
                    deb.delete();
                    message = "ติดตั้ง TermuxPlus API สำเร็จ";
                } else {
                    message = "ติดตั้ง TermuxPlus API ไม่สำเร็จ:\n" + result.combinedOutput();
                }
            } catch (Exception e) {
                ok = false;
                message = "ติดตั้ง TermuxPlus API ไม่สำเร็จ: " + e;
            }
            post(callback, ok, message);
        });
    }

    private static final java.util.concurrent.atomic.AtomicBoolean APT_HOLD_DONE =
        new java.util.concurrent.atomic.AtomicBoolean(false);

    private static void configureAptHold() {
        // Spawning apt-mark on every screen resume was slow; once per process is enough.
        if (!APT_HOLD_DONE.compareAndSet(false, true)) return;
        try {
            File prefDir = new File(PREFIX + "/etc/apt/preferences.d");
            if (prefDir.isDirectory() || prefDir.mkdirs()) {
                File pref = new File(prefDir, "termuxplus-api");
                try (FileOutputStream out = new FileOutputStream(pref)) {
                    out.write(("Package: termux-api\nPin: version 0.60.1*\nPin-Priority: 1001\n").getBytes(StandardCharsets.UTF_8));
                }
            }
            runCommand(30, PREFIX_BIN + "/apt-mark", "hold", "termux-api");
        } catch (Exception ignored) {
            // Best effort only: the package is re-checked and repaired on every app start.
        }
    }

    private static void copyAsset(Context context, String asset, File target) throws IOException {
        try (InputStream in = context.getAssets().open(asset);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
    }

    private static void post(final ResultCallback callback, final boolean ok, final String message) {
        if (callback == null) return;
        MAIN.post(() -> callback.onResult(ok, message));
    }

    // ------------------------------------------------------------------------------------
    // Boot scripts
    // ------------------------------------------------------------------------------------

    public static List<File> listBootScripts() {
        File dir = new File(BOOT_DIR);
        File[] files = dir.listFiles();
        List<File> result = new ArrayList<>();
        if (files != null) {
            Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (File file : files) {
                if (file.isFile()) result.add(file);
            }
        }
        return result;
    }

    public static boolean ensureBootDir() {
        File dir = new File(BOOT_DIR);
        return dir.isDirectory() || dir.mkdirs();
    }

    public static File createSampleBootScript() {
        ensureBootDir();
        File script = new File(BOOT_DIR, "00-termuxplus-hello.sh");
        String content = "#!/data/data/com.termux/files/usr/bin/bash\n"
            + "# TermuxPlus boot script — runs after the device finishes booting.\n"
            + "termux-toast \"TermuxPlus booted\" 2>/dev/null || true\n";
        try (FileOutputStream out = new FileOutputStream(script)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
        setExecutable(script, true);
        return script;
    }

    public static void setExecutable(File file, boolean executable) {
        //noinspection ResultOfMethodCallIgnored
        file.setExecutable(executable, false);
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(true, false);
    }

    public static String humanSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    /**
     * Runs {@code command} in a new visible terminal session and opens the terminal.
     *
     * <p>Goes straight to the app's own (non exported) {@code TermuxService}. Do not use
     * {@code RunCommandService} for this: it enforces the {@code allow-external-apps} policy even
     * for our own calls, so quick actions failed with an error unless the user had edited
     * {@code termux.properties}.</p>
     *
     * @throws RuntimeException if the service could not be started.
     */
    /** Runs the command in a visible terminal session that stays open afterwards so output and errors can be read. */
    public static void runInTerminalSession(Context context, String command, String label) {
        runInTerminalSession(context, command, label, true);
    }

    public static void runInTerminalSession(Context context, String command, String label, boolean keepOpen) {
        if (keepOpen) {
            command = "(\n" + command + "\n); rc=$?; echo; "
                + "echo \"[TermuxPlus] exit code $rc — พิมพ์ exit เพื่อปิดเซสชัน / type exit to close\"; exec bash";
        }
        Intent intent = new Intent(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.ACTION_SERVICE_EXECUTE);
        intent.setClassName(context, "com.termux.app.TermuxService");
        intent.setData(new Uri.Builder().scheme("file").path(PREFIX_BIN + "/bash").build());
        intent.putExtra(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_ARGUMENTS, new String[]{"-c", command});
        intent.putExtra(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_BACKGROUND, false);
        intent.putExtra(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_WORKDIR, HOME);
        intent.putExtra(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_COMMAND_LABEL, label);
        intent.putExtra(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_SESSION_ACTION,
            Integer.toString(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.VALUE_EXTRA_SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY));
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }
}
