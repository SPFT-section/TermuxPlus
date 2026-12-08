package com.termux.plus;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * TermuxPlus add-ons. An add-on is published as a GitHub pre-release of this repository
 * (tag {@code addon-opencode-v<version>}) that carries a pinned, checksum-verifying installer
 * script that downloads the official OpenCode release (github.com/anomalyco/opencode). Pre-releases are skipped by {@code /releases/latest}, so they never interfere with
 * {@link PlusUpdater}.
 *
 * <p>Installing runs the release's installer in a visible Termux session, so progress and
 * errors are shown in the terminal.</p>
 */
public final class PlusAddons {

    public static final String RELEASES_PAGE = "https://github.com/SPFT-section/TermuxPlus/releases";
    private static final String RELEASES_API =
        "https://api.github.com/repos/SPFT-section/TermuxPlus/releases?per_page=30";
    private static final String DOWNLOAD_PREFIX =
        "https://github.com/SPFT-section/TermuxPlus/releases/download/";

    private static final String TAG_PREFIX = "addon-opencode-v";
    private static final String INSTALLER_ASSET = "install-opencode-v2.sh";

    public static final String OPENCODE_BINARY = PlusSetup.PREFIX_BIN + "/opencode";
    /** Where the official (glibc) OpenCode program lives; {@link #OPENCODE_BINARY} is its launcher. */
    public static final String OPENCODE_LIBDIR = PlusSetup.PREFIX + "/lib/opencode";
    public static final String OPENCODE_MARKER =
        PlusSetup.PREFIX + "/etc/termuxplus/addons/opencode-v2.version";

    /** Value of {@link #installedVersion()} when opencode exists but was not installed by the add-on. */
    public static final String UNKNOWN_VERSION = "?";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TermuxPlusAddons");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private PlusAddons() {
    }

    /** Latest published OpenCode v2 add-on release. */
    public static final class Release {
        public final String version;
        public final String installerUrl;
        public final String pageUrl;
        public final long archiveSize;

        Release(String version, String installerUrl, String pageUrl, long archiveSize) {
            this.version = version;
            this.installerUrl = installerUrl;
            this.pageUrl = pageUrl;
            this.archiveSize = archiveSize;
        }
    }

    /** Delivered on the main thread: exactly one of {@code release} / {@code error} is non-null. */
    public interface Callback {
        void onResult(Release release, String error);
    }

    // ------------------------------------------------------------------------------------
    // Installed state
    // ------------------------------------------------------------------------------------

    /** The add-on version that is installed, {@link #UNKNOWN_VERSION}, or null when not installed. */
    public static String installedVersion() {
        File binary = new File(OPENCODE_BINARY);
        if (!binary.isFile()) return null;
        File marker = new File(OPENCODE_MARKER);
        if (marker.isFile() && marker.length() < 64) {
            try (InputStream in = new java.io.FileInputStream(marker)) {
                String value = new String(readAll(in), StandardCharsets.UTF_8).trim();
                if (!value.isEmpty()) return value;
            } catch (IOException ignored) {
            }
        }
        return UNKNOWN_VERSION;
    }

    // ------------------------------------------------------------------------------------
    // Commands (run in a visible Termux session)
    // ------------------------------------------------------------------------------------

    public static String installCommand(Release release) {
        return "curl -fsSL '" + release.installerUrl + "' | sh";
    }

    public static String uninstallCommand() {
        return "rm -rf '" + OPENCODE_LIBDIR + "' && rm -f '" + OPENCODE_BINARY + "' '" + OPENCODE_MARKER + "'"
            + " && echo 'OpenCode removed. Chats and settings were kept.'";
    }

    // ------------------------------------------------------------------------------------
    // Code highlighting (nano + vim)
    // ------------------------------------------------------------------------------------

    private static final String HIGHLIGHT_MARKER = "termuxplus-highlight";

    /** True when the file is small and contains {@code marker}. */
    private static boolean fileContains(String path, String marker) {
        File file = new File(path);
        if (!file.isFile() || file.length() > 256 * 1024) return false;
        try (InputStream in = new java.io.FileInputStream(file)) {
            return new String(readAll(in), StandardCharsets.UTF_8).contains(marker);
        } catch (IOException e) {
            return false;
        }
    }

    /** True when TermuxPlus' highlighting block is present in ~/.nanorc. */
    public static boolean isHighlightEnabled() {
        return fileContains(PlusSetup.HOME + "/.nanorc", HIGHLIGHT_MARKER);
    }

    /**
     * Installs nano + vim and adds a marked block to ~/.nanorc and ~/.vimrc. Idempotent, and it
     * never touches lines outside its own block.
     */
    public static String highlightEnableCommand() {
        return String.join("\n",
            "P='" + PlusSetup.PREFIX + "'",
            "pkg install -y nano vim || exit 1",
            "touch ~/.nanorc ~/.vimrc",
            "if ! grep -q " + HIGHLIGHT_MARKER + " ~/.nanorc; then",
            "  { echo; echo '# " + HIGHLIGHT_MARKER + " begin'",
            "    grep -qs '^[[:space:]]*include.*share/nano' \"$P/etc/nanorc\" || echo \"include \\\"$P/share/nano/*.nanorc\\\"\"",
            "    echo '# " + HIGHLIGHT_MARKER + " end'; } >> ~/.nanorc",
            "fi",
            "if ! grep -q " + HIGHLIGHT_MARKER + " ~/.vimrc; then",
            "  printf '\\n\" " + HIGHLIGHT_MARKER + " begin\\nsyntax on\\nset background=dark\\nfiletype plugin indent on\\n\" "
                + HIGHLIGHT_MARKER + " end\\n' >> ~/.vimrc",
            "fi",
            "echo 'Code highlighting is on for nano and vim.'");
    }

    /** Removes only the marked blocks; the rest of the user's config stays. */
    public static String highlightDisableCommand() {
        return "for f in ~/.nanorc ~/.vimrc; do [ -f \"$f\" ] && sed -i '/" + HIGHLIGHT_MARKER + " begin/,/"
            + HIGHLIGHT_MARKER + " end/d' \"$f\"; done; echo 'Code highlighting is off.'";
    }

    // ------------------------------------------------------------------------------------
    // Auto-complete and suggestions (vim popup + shell completion/history search)
    // ------------------------------------------------------------------------------------

    private static final String COMPLETE_MARKER = "termuxplus-complete";

    /** True when TermuxPlus' completion block is present in ~/.vimrc. */
    public static boolean isCompleteEnabled() {
        return fileContains(PlusSetup.HOME + "/.vimrc", COMPLETE_MARKER);
    }

    private static final String[] VIM_COMPLETE = {
            "\" termuxplus-complete begin",
            "set completeopt=menuone,noinsert,noselect",
            "set shortmess+=c",
            "set complete=.,w,b,u",
            "set pumheight=10",
            "filetype plugin on",
            "autocmd FileType * if &omnifunc == '' | setlocal omnifunc=syntaxcomplete#Complete | endif",
            "let g:termuxplus_skip = 0",
            "autocmd CompleteDone * let g:termuxplus_skip = 1",
            "function! TermuxPlusAutoComplete() abort",
            "  if g:termuxplus_skip",
            "    let g:termuxplus_skip = 0",
            "    return",
            "  endif",
            "  if pumvisible()",
            "    return",
            "  endif",
            "  if strpart(getline('.'), 0, col('.') - 1) =~ '\\k\\k$'",
            "    call feedkeys(nr2char(14), 'n')",
            "  endif",
            "endfunction",
            "autocmd TextChangedI * call TermuxPlusAutoComplete()",
            "inoremap <expr> <Tab> pumvisible() ? nr2char(14) : nr2char(9)",
            "inoremap <expr> <S-Tab> pumvisible() ? nr2char(16) : nr2char(9)",
            "inoremap <expr> <CR> pumvisible() ? (complete_info(['selected']).selected >= 0 ? nr2char(25) : nr2char(5) . nr2char(13)) : nr2char(13)",
            "\" termuxplus-complete end"
    };

    private static final String[] INPUTRC_COMPLETE = {
            "# termuxplus-complete begin",
            "set completion-ignore-case on",
            "set show-all-if-ambiguous on",
            "set colored-stats on",
            "\"\\e[A\": history-search-backward",
            "\"\\e[B\": history-search-forward",
            "# termuxplus-complete end"
    };

    private static String heredocAppend(String file, String[] lines) {
        return "cat >> " + file + " <<'TPEOF'\n" + String.join("\n", lines) + "\nTPEOF";
    }

    /**
     * vim: popup suggestions while typing (Tab/Shift+Tab to pick, Enter to accept, language
     * keywords with Ctrl+X Ctrl+O). Shell: bash-completion, case-insensitive Tab completion and
     * Up/Down searching the history by what is already typed. Idempotent; only touches its own
     * marked block.
     */
    public static String completeEnableCommand() {
        return String.join("\n",
            "P='" + PlusSetup.PREFIX + "'",
            "pkg install -y vim bash-completion || exit 1",
            "touch ~/.vimrc",
            "if ! grep -q " + COMPLETE_MARKER + " ~/.vimrc; then",
            heredocAppend("~/.vimrc", VIM_COMPLETE),
            "fi",
            "if [ ! -f ~/.inputrc ] && [ -f \"$P/etc/inputrc\" ]; then echo \"\\$include $P/etc/inputrc\" > ~/.inputrc; fi",
            "touch ~/.inputrc",
            "if ! grep -q " + COMPLETE_MARKER + " ~/.inputrc; then",
            heredocAppend("~/.inputrc", INPUTRC_COMPLETE),
            "fi",
            "echo 'Auto-complete is on. Open a new terminal session (or run: exec bash) for the shell part.'");
    }

    /** Removes only the marked blocks; the rest of the user's config stays. */
    public static String completeDisableCommand() {
        return "for f in ~/.vimrc ~/.inputrc; do [ -f \"$f\" ] && sed -i '/" + COMPLETE_MARKER + " begin/,/"
            + COMPLETE_MARKER + " end/d' \"$f\"; done; echo 'Auto-complete is off.'";
    }

    // ------------------------------------------------------------------------------------
    // Latest release lookup
    // ------------------------------------------------------------------------------------

    public static void fetchLatest(final Callback callback) {
        EXECUTOR.execute(() -> {
            Release release = null;
            String error = null;
            try {
                release = findLatest(fetchReleases());
                if (release == null) {
                    error = "ยังไม่มีรุ่นของ add-on นี้ใน GitHub Releases / No release of this add-on has been published yet";
                }
            } catch (Exception e) {
                error = describe(e);
            }
            final Release r = release;
            final String err = error;
            MAIN.post(() -> callback.onResult(r, err));
        });
    }

    private static Release findLatest(JSONArray releases) {
        Release best = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject item = releases.optJSONObject(i);
            if (item == null || item.optBoolean("draft", false)) continue;
            String tag = item.optString("tag_name", "");
            if (!tag.startsWith(TAG_PREFIX)) continue;
            String version = tag.substring(TAG_PREFIX.length());
            if (version.isEmpty() || best != null && !PlusUpdater.isNewer(version, best.version)) continue;

            String installerUrl = null;
            long archiveSize = 0;
            JSONArray assets = item.optJSONArray("assets");
            if (assets != null) {
                for (int j = 0; j < assets.length(); j++) {
                    JSONObject asset = assets.optJSONObject(j);
                    if (asset == null) continue;
                    String name = asset.optString("name", "");
                    if (INSTALLER_ASSET.equals(name)) {
                        installerUrl = asset.optString("browser_download_url", "");
                    } else if (name.endsWith(".tar.gz")) {
                        archiveSize = asset.optLong("size", 0);
                    }
                }
            }
            // The URL ends up inside a shell command: accept only our own release downloads.
            if (installerUrl == null || !installerUrl.startsWith(DOWNLOAD_PREFIX)
                || installerUrl.indexOf('\'') >= 0 || installerUrl.indexOf(' ') >= 0) {
                continue;
            }
            String page = item.optString("html_url", RELEASES_PAGE);
            best = new Release(version, installerUrl, page, archiveSize);
        }
        return best;
    }

    private static JSONArray fetchReleases() throws Exception {
        HttpURLConnection api = (HttpURLConnection) new URL(RELEASES_API).openConnection();
        try {
            api.setConnectTimeout(15000);
            api.setReadTimeout(20000);
            api.setRequestProperty("Accept", "application/vnd.github+json");
            api.setRequestProperty("User-Agent", "TermuxPlus-Addons");
            int code = api.getResponseCode();
            if (code == 403 || code == 429) {
                throw new IOException("GitHub จำกัดจำนวนคำขอ ลองใหม่ภายหลัง / GitHub rate limit reached, try again later");
            }
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + code);
            try (InputStream in = api.getInputStream()) {
                return new JSONArray(new String(readAll(in), StandardCharsets.UTF_8));
            }
        } finally {
            api.disconnect();
        }
    }

    private static String describe(Exception e) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException
            || e instanceof java.net.ConnectException) {
            return "เชื่อมต่ออินเทอร์เน็ตไม่ได้ / No internet connection";
        }
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) out.write(b, 0, n);
        return out.toByteArray();
    }
}
