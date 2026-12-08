package com.termux.plus;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * On-device Qwen2.5-Coder 1.5B (GGUF, q4_k_m) served by llama.cpp's {@code llama-server}.
 *
 * <p>The Python helper ({@code qwenai}) ships inside the APK under {@code assets/qwenai/}. Installing
 * copies it to {@code $PREFIX/lib/qwenai} and writes a {@code qwenai} launcher into {@code $PREFIX/bin}.
 * Heavy steps (pkg install, ~1 GB model download, loading the model) run in a visible Termux session so
 * progress and errors can be read. Nothing here talks to the network except that session.</p>
 */
public final class PlusQwen {

    private static final String ASSET_DIR = "qwenai";
    public static final String LIB_DIR = PlusSetup.PREFIX + "/lib/qwenai";
    public static final String LAUNCHER = PlusSetup.PREFIX_BIN + "/qwenai";
    public static final String MODEL_FILE = "qwen2.5-coder-1.5b-instruct-q4_k_m.gguf";
    public static final String MODEL_PATH = PlusSetup.HOME + "/.qwenai/models/" + MODEL_FILE;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TermuxPlusQwen");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private PlusQwen() {
    }

    /** Delivered on the main thread. */
    public interface Callback {
        void onResult(boolean ok, String message);
    }

    // ------------------------------------------------------------------------------------
    // State
    // ------------------------------------------------------------------------------------

    public static boolean isInstalled() {
        return new File(LAUNCHER).isFile() && new File(LIB_DIR, "__main__.py").isFile();
    }

    /** True when the GGUF file exists and starts with the GGUF magic (a half-finished download is .part). */
    public static boolean isModelInstalled() {
        File file = new File(MODEL_PATH);
        if (!file.isFile()) return false;
        try (InputStream in = new java.io.FileInputStream(file)) {
            byte[] magic = new byte[4];
            return in.read(magic) == 4 && "GGUF".equals(new String(magic, StandardCharsets.US_ASCII));
        } catch (IOException e) {
            return false;
        }
    }

    public static boolean isModelPartial() {
        return new File(MODEL_PATH + ".part").isFile();
    }

    public static long modelSize() {
        File file = new File(MODEL_PATH);
        return file.isFile() ? file.length() : 0;
    }

    public static boolean isLlamaServerInstalled() {
        return new File(PlusSetup.PREFIX_BIN + "/llama-server").isFile();
    }

    // ------------------------------------------------------------------------------------
    // Installing the helper from the APK
    // ------------------------------------------------------------------------------------

    /** Copies the bundled Python package and writes the launcher. Runs off the main thread. */
    public static void installFiles(final Context context, final Callback callback) {
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            boolean ok = true;
            String message = "";
            try {
                copyPackage(app);
                writeLauncher();
            } catch (Exception e) {
                ok = false;
                message = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final boolean result = ok;
            final String text = message;
            MAIN.post(() -> callback.onResult(result, text));
        });
    }

    private static void copyPackage(Context context) throws IOException {
        String[] names = context.getAssets().list(ASSET_DIR);
        if (names == null || names.length == 0) throw new IOException("qwenai assets are missing from this APK");
        File dir = new File(LIB_DIR);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + LIB_DIR);
        for (String name : names) {
            if (!name.endsWith(".py")) continue;
            File target = new File(dir, name);
            File tmp = new File(dir, name + ".new");
            try (InputStream in = context.getAssets().open(ASSET_DIR + "/" + name);
                 OutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
            if (!tmp.renameTo(target)) throw new IOException("cannot write " + target);
        }
    }

    private static void writeLauncher() throws IOException {
        String script = "#!" + PlusSetup.PREFIX_BIN + "/sh\n"
            + "PYTHONPATH=\"" + PlusSetup.PREFIX + "/lib\" exec python3 -m qwenai \"$@\"\n";
        File launcher = new File(LAUNCHER);
        File tmp = new File(LAUNCHER + ".new");
        try (OutputStream out = new FileOutputStream(tmp)) {
            out.write(script.getBytes(StandardCharsets.UTF_8));
        }
        PlusSetup.setExecutable(tmp, true);
        if (!tmp.renameTo(launcher)) throw new IOException("cannot write " + LAUNCHER);
    }

    // ------------------------------------------------------------------------------------
    // Commands (run in a visible Termux session)
    // ------------------------------------------------------------------------------------

    /** Installs python, git and llama.cpp, then downloads the model (resumable). */
    public static String setupCommand() {
        return "pkg install -y python git llama-cpp || exit 1\n" + LAUNCHER + " pull";
    }

    public static String pullCommand() {
        return LAUNCHER + " pull";
    }

    public static String startCommand() {
        return LAUNCHER + " start";
    }

    public static String stopCommand() {
        return LAUNCHER + " stop";
    }

    public static String chatCommand() {
        return LAUNCHER + " chat";
    }

    /** Removes the helper only; the model is kept unless {@link #deleteModelCommand()} is used. */
    public static String uninstallCommand() {
        return "'" + LAUNCHER + "' stop >/dev/null 2>&1; rm -rf '" + LIB_DIR + "' '" + LAUNCHER + "'"
            + " && echo 'Qwen AI helper removed. The model file was kept.'";
    }

    public static String deleteModelCommand() {
        return "'" + LAUNCHER + "' stop >/dev/null 2>&1; rm -f '" + MODEL_PATH + "' '" + MODEL_PATH + ".part'"
            + " && echo 'Model file deleted.'";
    }
}
