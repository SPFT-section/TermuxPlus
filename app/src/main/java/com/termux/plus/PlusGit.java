package com.termux.plus;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * GitHub sign-in and git helpers for TermuxPlus.
 *
 * <p>Sign-in uses a GitHub personal access token. It is validated against the GitHub API and then
 * stored in {@code ~/.termuxplus/} (mode 600, inside the app's private storage). A small git
 * credential helper reads it, so {@code git push/pull/clone} over https work in every terminal
 * session without the token ever appearing on a command line, in shell history or in the repo.</p>
 */
public final class PlusGit {

    public static final String DIR = PlusSetup.HOME + "/.termuxplus";
    public static final String TOKEN_FILE = DIR + "/github_token";
    public static final String USER_FILE = DIR + "/github_user";
    public static final String HELPER = DIR + "/git-credential-termuxplus";
    public static final String PROJECTS_DIR = PlusSetup.HOME + "/projects";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TermuxPlusGit");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private PlusGit() {
    }

    public interface Callback<T> {
        void onDone(T value, String error);
    }

    public static final class Account {
        public final String login;
        public final String name;
        public final long id;
        public final String scopes;

        Account(String login, String name, long id, String scopes) {
            this.login = login;
            this.name = name;
            this.id = id;
            this.scopes = scopes;
        }
    }

    /** Run work off the main thread and deliver the result on the main thread. */
    public static <T> void async(java.util.concurrent.Callable<T> work, Callback<T> callback) {
        EXECUTOR.execute(() -> {
            T value = null;
            String error = null;
            try {
                value = work.call();
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final T v = value;
            final String err = error;
            MAIN.post(() -> callback.onDone(v, err));
        });
    }

    // ------------------------------------------------------------------ shell quoting

    /** Single-quote a string for POSIX shells. */
    public static String q(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    // ------------------------------------------------------------------ sign-in state

    public static boolean isSignedIn() {
        return new File(TOKEN_FILE).isFile() && new File(USER_FILE).isFile();
    }

    public static String savedLogin() {
        try {
            return new String(readAll(new java.io.FileInputStream(USER_FILE)), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return null;
        }
    }

    private static String savedToken() throws IOException {
        return new String(readAll(new java.io.FileInputStream(TOKEN_FILE)), StandardCharsets.UTF_8).trim();
    }

    /** Check the token with GitHub. Never call on the main thread. */
    public static Account validate(String token) throws IOException {
        HttpURLConnection c = open("https://api.github.com/user", token);
        try {
            int code = c.getResponseCode();
            if (code == 401) throw new IOException("Token invalid or expired (HTTP 401)");
            if (code != 200) throw new IOException("GitHub returned HTTP " + code);
            JSONObject json = new JSONObject(new String(readAll(c.getInputStream()), StandardCharsets.UTF_8));
            String scopes = c.getHeaderField("X-OAuth-Scopes");
            return new Account(json.getString("login"), json.optString("name", ""), json.getLong("id"),
                scopes == null ? "" : scopes);
        } catch (org.json.JSONException e) {
            throw new IOException("Unexpected response from GitHub");
        } finally {
            c.disconnect();
        }
    }

    /** Save the token, install the credential helper and set a default git identity. Not on main thread. */
    public static void signIn(String token, Account account) throws IOException {
        File dir = new File(DIR);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create " + DIR);
        dir.setReadable(false, false);
        dir.setReadable(true, true);
        dir.setWritable(false, false);
        dir.setWritable(true, true);
        dir.setExecutable(false, false);
        dir.setExecutable(true, true);

        writePrivate(new File(TOKEN_FILE), token + "\n", false);
        writePrivate(new File(USER_FILE), account.login + "\n", false);
        writePrivate(new File(HELPER),
            "#!" + PlusSetup.PREFIX_BIN + "/sh\n"
                + "# TermuxPlus git credential helper. Supplies the saved GitHub token for github.com only.\n"
                + "[ \"$1\" = get ] || exit 0\n"
                + "ok=0\n"
                + "while IFS= read -r line; do\n"
                + "  [ -z \"$line\" ] && break\n"
                + "  [ \"$line\" = \"host=github.com\" ] && ok=1\n"
                + "done\n"
                + "[ \"$ok\" = 1 ] || exit 0\n"
                + "[ -r \"" + TOKEN_FILE + "\" ] || exit 0\n"
                + "echo \"username=$(cat \"" + USER_FILE + "\")\"\n"
                + "echo \"password=$(cat \"" + TOKEN_FILE + "\")\"\n", true);

        if (new File(PlusSetup.PREFIX_BIN + "/git").canExecute()) {
            PlusSetup.runCommand(20, PlusSetup.PREFIX_BIN + "/git", "config", "--global",
                "credential.https://github.com.helper", HELPER);
            // Only fill in a git identity if the user has not chosen one already.
            if (gitConfig("user.name").isEmpty()) {
                String name = account.name.isEmpty() ? account.login : account.name;
                PlusSetup.runCommand(20, PlusSetup.PREFIX_BIN + "/git", "config", "--global", "user.name", name);
            }
            if (gitConfig("user.email").isEmpty()) {
                PlusSetup.runCommand(20, PlusSetup.PREFIX_BIN + "/git", "config", "--global", "user.email",
                    account.id + "+" + account.login + "@users.noreply.github.com");
            }
        }
    }

    public static void signOut() {
        new File(TOKEN_FILE).delete();
        new File(USER_FILE).delete();
        new File(HELPER).delete();
        if (new File(PlusSetup.PREFIX_BIN + "/git").canExecute()) {
            PlusSetup.runCommand(20, PlusSetup.PREFIX_BIN + "/git", "config", "--global", "--unset-all",
                "credential.https://github.com.helper");
        }
    }

    public static boolean gitInstalled() {
        return new File(PlusSetup.PREFIX_BIN + "/git").canExecute();
    }

    public static String gitConfig(String key) {
        if (!gitInstalled()) return "";
        PlusSetup.CommandResult r = PlusSetup.runCommand(10, PlusSetup.PREFIX_BIN + "/git", "config", "--global", "--get", key);
        return r.exitCode == 0 ? r.stdout.trim() : "";
    }

    public static void setGitConfig(String key, String value) {
        PlusSetup.runCommand(10, PlusSetup.PREFIX_BIN + "/git", "config", "--global", key, value);
    }

    // ------------------------------------------------------------------ GitHub API

    /** Create a repo for the signed-in user and return its https clone URL. Not on main thread. */
    public static String createRepo(String name, boolean isPrivate, String description) throws IOException {
        String token = savedToken();
        HttpURLConnection c = open("https://api.github.com/user/repos", token);
        try {
            JSONObject body = new JSONObject();
            body.put("name", name);
            body.put("private", isPrivate);
            if (description != null && !description.isEmpty()) body.put("description", description);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream out = c.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            InputStream stream = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = new String(readAll(stream), StandardCharsets.UTF_8);
            if (code == 422) throw new IOException("Repository \"" + name + "\" already exists or the name is not allowed");
            if (code == 403 || code == 404) throw new IOException("Token cannot create repositories (needs the \"repo\" scope)");
            if (code != 201) throw new IOException("GitHub returned HTTP " + code);
            return new JSONObject(text).getString("clone_url");
        } catch (org.json.JSONException e) {
            throw new IOException("Unexpected response from GitHub");
        } finally {
            c.disconnect();
        }
    }

    private static HttpURLConnection open(String url, String token) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        c.setRequestProperty("User-Agent", "TermuxPlus");
        return c;
    }

    // ------------------------------------------------------------------ projects

    public static final class Project {
        public final File dir;
        public final boolean isGit;

        Project(File dir, boolean isGit) {
            this.dir = dir;
            this.isGit = isGit;
        }
    }

    /** Projects found in ~/projects and directly in ~ (visible folders only). */
    public static List<Project> findProjects() {
        List<Project> result = new ArrayList<>();
        scan(new File(PROJECTS_DIR), result);
        File[] home = new File(PlusSetup.HOME).listFiles();
        if (home != null) {
            for (File f : home) {
                if (f.isDirectory() && !f.getName().startsWith(".") && !f.getName().equals("storage")
                    && !f.getName().equals("projects") && new File(f, ".git").exists()) {
                    result.add(new Project(f, true));
                }
            }
        }
        Collections.sort(result, (a, b) -> a.dir.getName().compareToIgnoreCase(b.dir.getName()));
        return result;
    }

    private static void scan(File root, List<Project> out) {
        File[] children = root.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (f.isDirectory() && !f.getName().startsWith(".")) {
                out.add(new Project(f, new File(f, ".git").exists()));
            }
        }
    }

    public static boolean validProjectName(String name) {
        return name.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,99}");
    }

    // ------------------------------------------------------------------ changed files

    public static final class Change {
        public final String status; // two-letter porcelain code, e.g. " M", "??", "A "
        public final String path;

        Change(String status, String path) {
            this.status = status;
            this.path = path;
        }

        public boolean untracked() {
            return status.equals("??");
        }
    }

    /** Files that differ from HEAD (modified, added, deleted, untracked). Not on main thread. */
    public static List<Change> changes(File project) throws IOException {
        PlusSetup.CommandResult r = PlusSetup.runCommand(30, PlusSetup.PREFIX_BIN + "/git", "-C",
            project.getAbsolutePath(), "status", "--porcelain=v1", "-z", "-uall");
        if (r.exitCode != 0) throw new IOException(r.stderr.trim().isEmpty() ? "git status failed" : r.stderr.trim());
        List<Change> list = new ArrayList<>();
        String[] parts = r.stdout.split("\0");
        for (int i = 0; i < parts.length; i++) {
            String entry = parts[i];
            if (entry.length() < 4) continue;
            String status = entry.substring(0, 2);
            list.add(new Change(status, entry.substring(3)));
            // Renames and copies are followed by the original path; skip it.
            if (status.charAt(0) == 'R' || status.charAt(0) == 'C') i++;
        }
        return list;
    }

    // ------------------------------------------------------------------ command builders

    private static String inDir(File dir, String body) {
        return "cd " + q(dir.getAbsolutePath()) + " || exit 1\n" + ensureGit() + body;
    }

    private static String ensureGit() {
        return "command -v git >/dev/null 2>&1 || { echo 'Installing git...'; pkg install -y git || exit 1; }\n";
    }

    public static String statusCommand(File dir) {
        return inDir(dir, "git status -sb && echo && git log --oneline -n 10 2>/dev/null\n");
    }

    public static String pullCommand(File dir) {
        return inDir(dir, "git pull --ff-only\n");
    }

    public static String pushCommand(File dir) {
        return inDir(dir, "git push -u origin HEAD\n");
    }

    /** Stage exactly the chosen paths, commit, and optionally push. */
    public static String commitCommand(File dir, List<String> paths, String message, boolean push) {
        StringBuilder sb = new StringBuilder();
        // Unstage anything already staged so the commit holds exactly the chosen files.
        sb.append("git reset -q 2>/dev/null || true\n");
        sb.append("git add -A --");
        for (String p : paths) sb.append(' ').append(q(p));
        sb.append("\n");
        sb.append("git commit -m ").append(q(message)).append(" || exit 1\n");
        if (push) sb.append("git push -u origin HEAD\n");
        return inDir(dir, sb.toString());
    }

    public static String cloneCommand(String url, String name) {
        return "command -v git >/dev/null 2>&1 || pkg install -y git || exit 1\n"
            + "mkdir -p " + q(PROJECTS_DIR) + " && cd " + q(PROJECTS_DIR) + " && git clone " + q(url) + " " + q(name) + "\n";
    }

    public static String runCommandIn(File dir, String command) {
        return inDir(dir, command + "\n");
    }

    /** Auto-detected build for the project, used when no custom build command is saved. */
    public static String defaultBuildCommand(File dir) {
        return inDir(dir,
            "if [ -x ./gradlew ]; then ./gradlew assembleDebug\n"
                + "elif [ -f package.json ]; then npm install && npm run build --if-present\n"
                + "elif [ -f Cargo.toml ]; then cargo build --release\n"
                + "elif [ -f go.mod ]; then go build ./...\n"
                + "elif [ -f CMakeLists.txt ]; then cmake -B build && cmake --build build\n"
                + "elif [ -f Makefile ]; then make\n"
                + "elif [ -f pyproject.toml ] || [ -f setup.py ]; then python -m pip install -e .\n"
                + "elif [ -f build.sh ]; then bash build.sh\n"
                + "else echo 'No build system detected. Use \"Set build command\" on the project screen.'; exit 2; fi\n");
    }

    /** Short description of what the auto build would do, for the UI. */
    public static String detectBuildSystem(File dir) {
        if (new File(dir, "gradlew").exists()) return "Gradle (./gradlew assembleDebug)";
        if (new File(dir, "package.json").exists()) return "Node.js (npm run build)";
        if (new File(dir, "Cargo.toml").exists()) return "Rust (cargo build --release)";
        if (new File(dir, "go.mod").exists()) return "Go (go build ./...)";
        if (new File(dir, "CMakeLists.txt").exists()) return "CMake";
        if (new File(dir, "Makefile").exists()) return "Make";
        if (new File(dir, "pyproject.toml").exists() || new File(dir, "setup.py").exists()) return "Python (pip install -e .)";
        if (new File(dir, "build.sh").exists()) return "build.sh";
        return null;
    }

    // ------------------------------------------------------------------ new project

    public static final String[] TEMPLATE_IDS = {"empty", "node", "python", "web", "c", "shell"};

    public static String templateLabel(String id, boolean thai) {
        switch (id) {
            case "node": return "Node.js";
            case "python": return "Python";
            case "web": return thai ? "เว็บ (HTML/CSS/JS)" : "Web (HTML/CSS/JS)";
            case "c": return "C (Makefile)";
            case "shell": return "Shell script";
            default: return thai ? "โปรเจกต์เปล่า" : "Empty project";
        }
    }

    /**
     * Create the project folder, template files and a git repo (branch main) with a first commit.
     * Not on the main thread. Returns the project directory.
     */
    public static File createProject(String name, String template, String description) throws IOException {
        if (!validProjectName(name)) throw new IOException("Use letters, digits, . _ - only (max 100)");
        File dir = new File(PROJECTS_DIR, name);
        if (dir.exists()) throw new IOException("\"" + name + "\" already exists");
        if (!dir.mkdirs()) throw new IOException("Cannot create " + dir);

        String desc = description == null ? "" : description.trim();
        writePlain(new File(dir, "README.md"), "# " + name + "\n\n" + (desc.isEmpty() ? "" : desc + "\n"));
        writePlain(new File(dir, ".gitignore"), gitignoreFor(template));

        switch (template) {
            case "node":
                writePlain(new File(dir, "package.json"), "{\n  \"name\": \"" + name.toLowerCase(java.util.Locale.US)
                    + "\",\n  \"version\": \"0.1.0\",\n  \"main\": \"index.js\",\n  \"scripts\": {\n"
                    + "    \"start\": \"node index.js\",\n    \"build\": \"echo \\\"nothing to build\\\"\"\n  }\n}\n");
                writePlain(new File(dir, "index.js"), "console.log(\"Hello from " + name + "\");\n");
                break;
            case "python":
                writePlain(new File(dir, "main.py"), "def main():\n    print(\"Hello from " + name + "\")\n\n\n"
                    + "if __name__ == \"__main__\":\n    main()\n");
                writePlain(new File(dir, "requirements.txt"), "");
                break;
            case "web":
                writePlain(new File(dir, "index.html"), "<!doctype html>\n<html lang=\"en\">\n<head>\n"
                    + "  <meta charset=\"utf-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                    + "  <title>" + name + "</title>\n  <link rel=\"stylesheet\" href=\"style.css\">\n</head>\n<body>\n"
                    + "  <h1>" + name + "</h1>\n  <script src=\"app.js\"></script>\n</body>\n</html>\n");
                writePlain(new File(dir, "style.css"), "body { font-family: sans-serif; margin: 2rem; }\n");
                writePlain(new File(dir, "app.js"), "console.log(\"ready\");\n");
                break;
            case "c":
                writePlain(new File(dir, "main.c"), "#include <stdio.h>\n\nint main(void) {\n    puts(\"Hello from "
                    + name + "\");\n    return 0;\n}\n");
                writePlain(new File(dir, "Makefile"), "CC ?= clang\n\nall: app\n\napp: main.c\n\t$(CC) -O2 -o app main.c\n\n"
                    + "clean:\n\trm -f app\n\n.PHONY: all clean\n");
                break;
            case "shell":
                writePlain(new File(dir, "main.sh"), "#!/usr/bin/env bash\nset -euo pipefail\n\necho \"Hello from " + name + "\"\n");
                new File(dir, "main.sh").setExecutable(true);
                writePlain(new File(dir, "build.sh"), "#!/usr/bin/env bash\nset -euo pipefail\nbash -n main.sh && echo \"syntax OK\"\n");
                new File(dir, "build.sh").setExecutable(true);
                break;
            default:
                break;
        }

        if (gitInstalled()) {
            String git = PlusSetup.PREFIX_BIN + "/git";
            String path = dir.getAbsolutePath();
            PlusSetup.CommandResult init = PlusSetup.runCommand(30, git, "-C", path, "init", "-b", "main");
            if (init.exitCode != 0) throw new IOException(init.stderr.trim());
            PlusSetup.runCommand(30, git, "-C", path, "add", "-A");
            PlusSetup.CommandResult commit = PlusSetup.runCommand(30, git, "-C", path, "commit", "-m", "Initial commit");
            if (commit.exitCode != 0) throw new IOException(commit.stderr.trim().isEmpty() ? commit.stdout.trim() : commit.stderr.trim());
        }
        return dir;
    }

    public static void addRemote(File dir, String url) throws IOException {
        String git = PlusSetup.PREFIX_BIN + "/git";
        PlusSetup.runCommand(15, git, "-C", dir.getAbsolutePath(), "remote", "remove", "origin");
        PlusSetup.CommandResult r = PlusSetup.runCommand(15, git, "-C", dir.getAbsolutePath(), "remote", "add", "origin", url);
        if (r.exitCode != 0) throw new IOException(r.stderr.trim());
    }

    private static String gitignoreFor(String template) {
        String common = ".DS_Store\n*.log\n.env\n";
        switch (template) {
            case "node": return common + "node_modules/\ndist/\n";
            case "python": return common + "__pycache__/\n*.pyc\n.venv/\nbuild/\n*.egg-info/\n";
            case "c": return common + "app\n*.o\n";
            default: return common;
        }
    }

    // ------------------------------------------------------------------ io helpers

    private static void writePlain(File file, String text) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void writePrivate(File file, String text, boolean executable) throws IOException {
        writePlain(file, text);
        file.setReadable(false, false);
        file.setReadable(true, true);
        file.setWritable(false, false);
        file.setWritable(true, true);
        file.setExecutable(false, false);
        if (executable) file.setExecutable(true, true);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        if (in == null) return new byte[0];
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = stream.read(chunk)) != -1) out.write(chunk, 0, n);
            return out.toByteArray();
        }
    }

    static List<String> listOf(String... items) {
        return new ArrayList<>(Arrays.asList(items));
    }
}
