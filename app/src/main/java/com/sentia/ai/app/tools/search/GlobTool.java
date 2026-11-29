package com.sentia.ai.app.tools.search;

import com.sentia.ai.app.tools.Tool;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.tools.ToolResult;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Finds files by name pattern, for example **&#47;*.java. */
public class GlobTool implements Tool {
    private static final int MAX_RESULTS = 200;
    private static final int MAX_VISITED = 20000;

    @Override
    public String name() {
        return "Glob";
    }

    @Override
    public String description() {
        return "Find files by name pattern, for example **/*.java or src/**/*.xml or *.md. Returns matching file paths.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"pattern\":{\"type\":\"string\",\"description\":\"Glob pattern. ** crosses folders, * does not. A pattern without / matches the file name at any depth.\"},"
                + "\"path\":{\"type\":\"string\",\"description\":\"Folder to search in, default is the workspace root\"}},"
                + "\"required\":[\"pattern\"]}";
    }

    @Override
    public String summary(JSONObject input) {
        return input.optString("pattern", "").trim();
    }

    @Override
    public boolean needsPermission(JSONObject input) {
        return false;
    }

    @Override
    public ToolResult execute(JSONObject input, ToolContext ctx) throws Exception {
        String pattern = input.optString("pattern", "").trim();
        if (pattern.isEmpty()) throw new ToolException("Missing parameter: pattern");
        String base = WorkspaceFs.normalize(input.optString("path", ""));
        final WorkspaceFs fs = ctx.fs();
        if (!base.isEmpty()) {
            WsEntry st = fs.stat(base);
            if (st == null) throw new ToolException("Folder not found: " + base);
            if (!st.dir) throw new ToolException(base + " is a file. Give a folder in path.");
        }
        final GlobMatcher gm = GlobMatcher.compile(pattern);
        final String prefix = base.isEmpty() ? "" : base + "/";
        final List<String> found = new ArrayList<>();
        final int[] visited = {0};
        final boolean[] more = {false};
        fs.walk(base, WorkspaceFs.MAX_DEPTH, (e, d) -> {
            if (++visited[0] > MAX_VISITED) return false;
            if (e.dir) return true;
            String rel = prefix.isEmpty() ? e.path : e.path.substring(prefix.length());
            if (gm.matches(rel)) {
                if (found.size() >= MAX_RESULTS) {
                    more[0] = true;
                    return false;
                }
                found.add(e.path);
            }
            return true;
        });
        Collections.sort(found);
        if (found.isEmpty()) return ToolResult.ok("No files match " + pattern + (base.isEmpty() ? "" : " in " + base) + ".");
        StringBuilder sb = new StringBuilder();
        for (String f : found) sb.append(f).append('\n');
        if (more[0]) sb.append("[truncated: more than ").append(MAX_RESULTS).append(" files match. Use a narrower pattern or path.]");
        else sb.append("[").append(found.size()).append(found.size() == 1 ? " file]" : " files]");
        return ToolResult.ok(sb.toString().trim(), more[0]);
    }
}
