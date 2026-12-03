package com.termux.plus;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE;
import com.termux.shared.termux.shell.command.environment.TermuxShellEnvironment;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TermuxPlus helpers: paths inside the Termux prefix, running commands in the Termux environment,
 * installing/converting the bundled Termux:API apt package and managing boot scripts.
 *
 * File checks here are cheap but still touch disk, so UI code should call {@link #loadStatus} instead of
 * checking on the main thread.
 */
public final class PlusSetup {

    public static final String PREFIX = "/data/data/com.termux/files/usr";
    public static final String HOME = "/data/data/com.termux/files/home";
    public static final String BOOT_DIR = HOME + "/.termux/boot";
    public static final String PREFIX_BIN = PREFIX + "/bin";
    public static final String TMP_DIR = PREFIX + "/tmp";

    public static final String API_DEB_ASSET = "termuxplus/termux-api.deb";
    public static final String API_COMPONENT = "com.termux/.ApiReceiver";
    /** Packages the bundled termux-api .deb depends on (see its DEBIAN/control). */
    public static final String[] API_DEPENDENCIES = {"bash", "util-linux", "termux-am"};

    /** Boot scripts with this suffix are skipped by the boot receiver (see BootReceiver). */
    public static final String DISABLED_SUFFIX = ".disabled";

    private static final String API_BROADCAST_BIN = PREFIX + "/libexec/termux-api-broadcast";
    private static final String API_LIBRARY = PREFIX + "/lib/libtermux-api.so";
    private static final long AUTO_REPAIR_COOLDOWN_MS = 60_000L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TermuxPlusSetup");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean INSTALLING = new AtomicBoolean(false);
    private static volatile long lastAutoAttempt = 0L;

    private PlusSetup() {
    }

    public interface ResultCallback {
        void onResult(boolean ok, String message);
    }

    public interface StatusCallback {
        void onStatus(Status status);
    }

    /** Snapshot of the environment, computed off the main thread. */
    public static final class Status {
        public boolean bootstrap;
        public boolean apiInstalled;
        public boolean apiPatched;
        public boolean installing;
        public List<String> missingDependencies = new ArrayList<>();
        public int bootScripts;
        public int bootScriptsEnabled;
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

    /**
     * The same environment a real Termux shell gets (PATH, TERMUX_* variables, no LD_LIBRARY_PATH on
     * the android-7 bootstrap). Using it matters: a hand-made environment with LD_LIBRARY_PATH set breaks
     * system binaries such as `am`, which the termux-* commands call.
     */
    public static Map<String, String> buildEnvironment(Context context) {
        try {
            HashMap<String, String> env = new TermuxShellEnvironment()
                .getEnvironment(context.getApplicationContext(), false);
            if (env != null && env.containsKey("PATH")) {
                env.put("TERM", "xterm-256color");
                return env;
            }
        } catch (Throwable ignored) {
            // fall through to the manual environment
        }
        Map<String, String> env = new HashMap<>(System.getenv());
        env.put("PATH", PREFIX_BIN);
        env.put("HOME", HOME);
        env.put("PREFIX", PREFIX);
        env.put("TMPDIR", TMP_DIR);
        env.remove("LD_LIBRARY_PATH");
        env.remove("LD_PRELOAD");
        env.put("LANG", "en_US.UTF-8");
        env.put("TERM", "xterm-256color");
        env.put("SHELL", PREFIX_BIN + "/bash");
        return env;
    }

    /** Run a command in the Termux environment. Never call on the main thread. */
    public static CommandResult runCommand(Context context, long timeoutSeconds, String... command) {
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.environment().clear();
            builder.environment().putAll(buildEnvironment(context));
            builder.directory(new File(HOME));
            builder.redirectErrorStream(false);
            process = builder.start();

            // Nobody will type into this process; close stdin so commands that read it do not hang.
            try {
                process.getOutputStream().close();
            } catch (IOException ignored) {
            }

            StreamCollector out = new StreamCollector(process.getInputStream());
            StreamCollector err = new StreamCollector(process.getErrorStream());
            out.start();
            err.start();

            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                out.join(500);
                err.join(500);
                return new CommandResult(-1, out.get(), err.get() + "\n(timeout " + timeoutSeconds + "s)");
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
                    synchronized (buffer) {
                        buffer.write(chunk, 0, read);
                    }
                }
            } catch (IOException ignored) {
            }
        }

        String get() {
            synchronized (buffer) {
                return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            }
        }
    }

    /**
     * Run a shell command in a visible Termux terminal session and open the terminal.
     *
     * This goes straight to the app's own TermuxService. It deliberately does not use RunCommandService,
     * which refuses everything unless the user has set `allow-external-apps=true` in termux.properties,
     * even for calls coming from this same app.
     *
     * After the command finishes the session drops into an interactive shell so the output stays readable.
     */
    public static boolean runInTerminal(Context context, String label, String command) {
        if (!isBootstrapInstalled()) return false;
        try {
            Uri uri = new Uri.Builder()
                .scheme(TERMUX_SERVICE.URI_SCHEME_SERVICE_EXECUTE)
                .path(PREFIX_BIN + "/bash")
                .build();
            Intent intent = new Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE, uri);
            intent.setClassName(context, "com.termux.app.TermuxService");
            intent.putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS,
                new String[]{"-c", "(" + command + "); echo; exec \"$SHELL\" -l"});
            intent.putExtra(TERMUX_SERVICE.EXTRA_WORKDIR, HOME);
            intent.putExtra(TERMUX_SERVICE.EXTRA_COMMAND_LABEL, label);
            intent.putExtra(TERMUX_SERVICE.EXTRA_SHELL_NAME, label);
            intent.putExtra(TERMUX_SERVICE.EXTRA_SESSION_ACTION,
                String.valueOf(TERMUX_SERVICE.VALUE_EXTRA_SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY));
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
            else context.startService(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------------------------
    // Status
    // ------------------------------------------------------------------------------------

    /** Compute a {@link Status} on the background thread and deliver it on the main thread. */
    public static void loadStatus(final StatusCallback callback) {
        EXECUTOR.execute(() -> {
            final Status status = checkStatus();
            MAIN.post(() -> callback.onStatus(status));
        });
    }

    public static Status checkStatus() {
        Status s = new Status();
        s.bootstrap = isBootstrapInstalled();
        s.installing = INSTALLING.get();
        if (s.bootstrap) {
            s.apiInstalled = isApiPackageInstalled();
            s.apiPatched = isApiPackagePatched();
            if (s.apiPatched) s.missingDependencies = missingApiDependencies();
        }
        List<File> scripts = listBootScripts();
        s.bootScripts = scripts.size();
        for (File f : scripts) if (isBootScriptEnabled(f)) s.bootScriptsEnabled++;
        return s;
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

    public static boolean isPackageInstalled(String name) {
        return new File(PREFIX + "/var/lib/dpkg/info/" + name + ".list").exists();
    }

    public static List<String> missingApiDependencies() {
        List<String> missing = new ArrayList<>();
        for (String dep : API_DEPENDENCIES) {
            if (!isPackageInstalled(dep)) missing.add(dep);
        }
        return missing;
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

    /** True while apt/dpkg in some other process (usually a terminal session) holds the dpkg lock. */
    private static boolean isDpkgBusy() {
        File lock = new File(PREFIX + "/var/lib/dpkg/lock-frontend");
        if (!lock.exists()) lock = new File(PREFIX + "/var/lib/dpkg/lock");
        if (!lock.exists()) return false;
        try (RandomAccessFile raf = new RandomAccessFile(lock, "rw");
             FileChannel channel = raf.getChannel()) {
            FileLock held = channel.tryLock();
            if (held == null) return true;
            held.release();
            return false;
        } catch (OverlappingFileLockException e) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Installs (or repairs) the bundled, receiver-patched Termux:API shell package.
     *
     * @param force true when the user asked for it; false for the automatic check on screen open, which is
     *              rate limited so a failing install does not retry on every resume.
     */
    public static void ensureApiPackage(final Context context, final boolean force, final ResultCallback callback) {
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            if (!isBootstrapInstalled()) {
                post(callback, false, "BOOTSTRAP_MISSING");
                return;
            }
            if (isApiPackagePatched()) {
                configureAptHold(app);
                post(callback, true, "OK");
                return;
            }
            long now = System.currentTimeMillis();
            if (!force && now - lastAutoAttempt < AUTO_REPAIR_COOLDOWN_MS) {
                post(callback, false, "COOLDOWN");
                return;
            }
            lastAutoAttempt = now;

            if (!INSTALLING.compareAndSet(false, true)) {
                post(callback, false, "BUSY");
                return;
            }
            try {
                if (isDpkgBusy()) {
                    post(callback, false, "DPKG_BUSY");
                    return;
                }
                File temp = new File(TMP_DIR);
                if (!temp.exists() && !temp.mkdirs()) {
                    post(callback, false, "Cannot create " + TMP_DIR);
                    return;
                }
                File deb = new File(temp, "termux-api-termuxplus.deb");
                copyAsset(app, API_DEB_ASSET, deb);

                CommandResult result = runCommand(app, 180, PREFIX_BIN + "/dpkg", "-i", "--force-depends",
                    deb.getAbsolutePath());
                if (isApiPackagePatched()) {
                    configureAptHold(app);
                    //noinspection ResultOfMethodCallIgnored
                    deb.delete();
                    post(callback, true, "INSTALLED");
                } else {
                    post(callback, false, result.combinedOutput());
                }
            } catch (Exception e) {
                post(callback, false, e.toString());
            } finally {
                INSTALLING.set(false);
            }
        });
    }

    private static void configureAptHold(Context context) {
        try {
            File prefDir = new File(PREFIX + "/etc/apt/preferences.d");
            File pref = new File(prefDir, "termuxplus-api");
            if (pref.exists()) return; // already configured on an earlier run
            if (prefDir.isDirectory() || prefDir.mkdirs()) {
                try (FileOutputStream out = new FileOutputStream(pref)) {
                    out.write(("Package: termux-api\nPin: version 0.60.1*\nPin-Priority: 1001\n")
                        .getBytes(StandardCharsets.UTF_8));
                }
                runCommand(context, 30, PREFIX_BIN + "/apt-mark", "hold", "termux-api");
            }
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
        File[] files = new File(BOOT_DIR).listFiles();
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

    public static boolean isBootScriptEnabled(File script) {
        return !script.getName().endsWith(DISABLED_SUFFIX);
    }

    /**
     * Enable/disable a boot script by renaming it. Disabled scripts end in {@value #DISABLED_SUFFIX}, which the
     * boot receiver skips. (A permission bit is not enough: the receiver re-adds the executable bit to
     * every script it finds.) Returns the file under its new name, or null if the rename failed.
     */
    public static File setBootScriptEnabled(File script, boolean enabled) {
        String name = script.getName();
        boolean currentlyEnabled = !name.endsWith(DISABLED_SUFFIX);
        File target = script;
        if (enabled && !currentlyEnabled) {
            target = new File(script.getParentFile(), name.substring(0, name.length() - DISABLED_SUFFIX.length()));
        } else if (!enabled && currentlyEnabled) {
            target = new File(script.getParentFile(), name + DISABLED_SUFFIX);
        }
        if (!target.equals(script)) {
            if (target.exists() || !script.renameTo(target)) return null;
        }
        if (enabled) setExecutable(target, true);
        return target;
    }

    public static boolean isValidScriptName(String name) {
        return name != null && !name.trim().isEmpty() && !name.contains("/") && !name.startsWith(".")
            && !name.endsWith(DISABLED_SUFFIX) && name.length() <= 100;
    }

    public static String readText(File file) {
        if (!file.isFile() || file.length() > 256 * 1024) return "";
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    /** Write a boot script (LF line endings) and make it executable. */
    public static boolean writeBootScript(File script, String content) {
        if (!ensureBootDir()) return false;
        try (FileOutputStream out = new FileOutputStream(script)) {
            out.write(content.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return false;
        }
        if (isBootScriptEnabled(script)) setExecutable(script, true);
        return true;
    }

    public static String sampleBootScript() {
        return "#!/data/data/com.termux/files/usr/bin/bash\n"
            + "# TermuxPlus boot script: runs after the device finishes booting.\n"
            + "termux-toast \"TermuxPlus booted\" 2>/dev/null || true\n";
    }

    /** Creates the sample script, or returns the existing one untouched. */
    public static File createSampleBootScript() {
        ensureBootDir();
        File script = new File(BOOT_DIR, "00-termuxplus-hello.sh");
        if (!script.exists()) writeBootScript(script, sampleBootScript());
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
}
