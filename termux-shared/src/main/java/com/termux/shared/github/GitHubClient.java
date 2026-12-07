package com.termux.shared.github;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Minimal GitHub REST client. {@link #request} reaches any endpoint the token is allowed to use,
 * so every repo / action the token has scope for can be managed. Every call is logged.
 * Must be called off the main thread. The token is never logged.
 */
public class GitHubClient {

    public static class Response {
        public final int code;
        public final String body;
        Response(int code, String body) { this.code = code; this.body = body; }
        public boolean ok() { return code >= 200 && code < 300; }
    }

    private static final String API = "https://api.github.com";
    private final String token;
    private final GitHubActionLog log;

    public GitHubClient(String token, GitHubActionLog log) {
        if (token == null || token.trim().isEmpty()) throw new IllegalArgumentException("GitHub token is empty");
        this.token = token.trim();
        this.log = log;
    }

    /** Generic call: method = GET/POST/PUT/PATCH/DELETE, path like "/user/repos", body = JSON or null. */
    public Response request(String method, String path, String jsonBody) {
        String target = method + " " + path;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(API + path).openConnection();
            c.setRequestMethod(method.equals("PATCH") ? "POST" : method);
            if (method.equals("PATCH")) c.setRequestProperty("X-HTTP-Method-Override", "PATCH");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            if (jsonBody != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = c.getOutputStream()) { o.write(jsonBody.getBytes(StandardCharsets.UTF_8)); }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String body = in == null ? "" : read(in);
            log.log("api", target, String.valueOf(code));
            return new Response(code, body);
        } catch (Exception e) {
            log.log("api", target, "error: " + e.getClass().getSimpleName());
            return new Response(-1, String.valueOf(e.getMessage()));
        }
    }

    // ---- Convenience helpers ----

    public Response listRepos() { return request("GET", "/user/repos?per_page=100&sort=updated", null); }

    public Response createRepo(String name, boolean isPrivate) {
        return request("POST", "/user/repos", "{\"name\":\"" + name + "\",\"private\":" + isPrivate + "}");
    }

    public Response deleteRepo(String owner, String repo) {
        Response r = request("DELETE", "/repos/" + owner + "/" + repo, null);
        log.log("delete_repo", owner + "/" + repo, String.valueOf(r.code));
        return r;
    }

    public Response listBranches(String owner, String repo) { return request("GET", "/repos/" + owner + "/" + repo + "/branches", null); }

    public Response listWorkflowRuns(String owner, String repo) {
        return request("GET", "/repos/" + owner + "/" + repo + "/actions/runs?per_page=10", null);
    }

    /** Triggers a GitHub Actions build (workflow must have workflow_dispatch). Success = HTTP 204. */
    public Response dispatchWorkflow(String owner, String repo, String workflowFile, String ref) {
        Response r = request("POST", "/repos/" + owner + "/" + repo + "/actions/workflows/" + workflowFile + "/dispatches",
                "{\"ref\":\"" + ref + "\"}");
        log.log("build", owner + "/" + repo + "@" + ref + " " + workflowFile, String.valueOf(r.code));
        return r;
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toString("UTF-8");
    }
}
