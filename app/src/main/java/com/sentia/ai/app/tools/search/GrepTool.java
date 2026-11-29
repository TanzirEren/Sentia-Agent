package com.sentia.ai.app.tools.search;

import com.sentia.ai.app.tools.Tool;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.tools.ToolResult;
import com.sentia.ai.app.workspace.FileKinds;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;
import com.sentia.ai.app.workspace.WsException;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Searches inside files with a regular expression. */
public class GrepTool implements Tool {
    private static final int DEFAULT_MAX = 100;
    private static final int HARD_MAX = 500;
    private static final long MAX_FILE_BYTES = 2L * 1024L * 1024L;
    private static final int MAX_FILES = 5000;
    private static final int LINE_CHARS = 300;

    @Override
    public String name() {
        return "Grep";
    }

    @Override
    public String description() {
        return "Search inside files with a regular expression. Shows file, line number and the matching line. "
                + "Use glob to limit the files, for example *.java. output_mode: content (default), files, or count.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"pattern\":{\"type\":\"string\",\"description\":\"Regular expression (Java syntax)\"},"
                + "\"path\":{\"type\":\"string\",\"description\":\"File or folder to search, default is the workspace root\"},"
                + "\"glob\":{\"type\":\"string\",\"description\":\"Only search files whose name matches, for example *.java\"},"
                + "\"case_insensitive\":{\"type\":\"boolean\"},"
                + "\"context\":{\"type\":\"integer\",\"description\":\"Lines of context around each match, 0 to 5\"},"
                + "\"output_mode\":{\"type\":\"string\",\"description\":\"content, files or count\"},"
                + "\"max_results\":{\"type\":\"integer\",\"description\":\"Maximum matching lines, default 100\"}},"
                + "\"required\":[\"pattern\"]}";
    }

    @Override
    public String summary(JSONObject input) {
        String g = input.optString("glob", "").trim();
        return input.optString("pattern", "").trim() + (g.isEmpty() ? "" : "  in " + g);
    }

    @Override
    public boolean needsPermission(JSONObject input) {
        return false;
    }

    @Override
    public ToolResult execute(JSONObject input, ToolContext ctx) throws Exception {
        String raw = input.optString("pattern", "");
        if (raw.isEmpty()) throw new ToolException("Missing parameter: pattern");
        Pattern re;
        try {
            re = Pattern.compile(raw, input.optBoolean("case_insensitive", false) ? Pattern.CASE_INSENSITIVE : 0);
        } catch (PatternSyntaxException e) {
            throw new ToolException("The pattern is not a valid regular expression: " + e.getDescription());
        }
        String mode = input.optString("output_mode", "content").trim().toLowerCase();
        if (!mode.equals("files") && !mode.equals("count")) mode = "content";
        int context = Math.max(0, Math.min(5, input.optInt("context", 0)));
        int max = input.optInt("max_results", DEFAULT_MAX);
        if (max <= 0) max = DEFAULT_MAX;
        max = Math.min(max, HARD_MAX);
        String glob = input.optString("glob", "").trim();
        GlobMatcher gm = glob.isEmpty() ? null : GlobMatcher.compile(glob);

        final WorkspaceFs fs = ctx.fs();
        String base = WorkspaceFs.normalize(input.optString("path", ""));
        final List<String> files = new ArrayList<>();
        WsEntry st = base.isEmpty() ? null : fs.stat(base);
        if (!base.isEmpty() && st == null) throw new ToolException("Not found: " + base);
        if (st != null && !st.dir) {
            files.add(base);
        } else {
            final String prefix = base.isEmpty() ? "" : base + "/";
            final GlobMatcher fg = gm;
            fs.walk(base, WorkspaceFs.MAX_DEPTH, (e, d) -> {
                if (e.dir) return true;
                if (FileKinds.kind(e.name) != FileKinds.TEXT || e.size > MAX_FILE_BYTES) return true;
                String rel = prefix.isEmpty() ? e.path : e.path.substring(prefix.length());
                if (fg == null || fg.matches(rel)) files.add(e.path);
                return files.size() < MAX_FILES;
            });
        }

        StringBuilder out = new StringBuilder();
        int matches = 0, filesWithMatches = 0;
        boolean cut = false;
        for (String f : files) {
            if (cut) break;
            List<String[]> hits = new ArrayList<>(); // {lineNo, text, isMatch}
            int fileMatches = scan(fs, f, re, context, mode.equals("content"), hits, max - matches);
            if (fileMatches == 0) continue;
            filesWithMatches++;
            if (mode.equals("files")) {
                out.append(f).append('\n');
                matches += fileMatches;
            } else if (mode.equals("count")) {
                out.append(f).append(':').append(fileMatches).append('\n');
                matches += fileMatches;
            } else {
                int lastNo = -10;
                for (String[] h : hits) {
                    int no = Integer.parseInt(h[0]);
                    if (context > 0 && lastNo > 0 && no > lastNo + 1) out.append("--\n");
                    out.append(f).append(h[2].equals("1") ? ':' : '-').append(no).append(h[2].equals("1") ? ": " : "- ").append(h[1]).append('\n');
                    lastNo = no;
                }
                matches += fileMatches;
            }
            if (matches >= max) cut = true;
        }
        if (matches == 0) return ToolResult.ok("No matches for " + raw + ".");
        if (cut) out.append("[truncated: showing the first ").append(max).append(" matches. Narrow the search with path or glob.]");
        else out.append("[").append(matches).append(matches == 1 ? " match" : " matches").append(" in ").append(filesWithMatches)
                .append(filesWithMatches == 1 ? " file]" : " files]");
        return ToolResult.ok(out.toString().trim(), cut);
    }

    /** Scans one file. Returns the number of matching lines (stops at room). hits gets lines with context. */
    private static int scan(WorkspaceFs fs, String rel, Pattern re, int context, boolean wantLines, List<String[]> hits, int room)
            throws WsException {
        File f = fs.resolve(rel);
        if (!f.isFile() || f.length() > MAX_FILE_BYTES || fs.looksBinary(rel)) return 0;
        int count = 0;
        List<String> before = new ArrayList<>();
        int afterLeft = 0;
        int lastShown = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            int no = 0;
            while ((line = r.readLine()) != null) {
                no++;
                String shown = line.length() > LINE_CHARS ? line.substring(0, LINE_CHARS) + "..." : line;
                boolean match = re.matcher(line).find();
                if (match) {
                    count++;
                    if (wantLines) {
                        int firstCtx = no - before.size();
                        for (int i = 0; i < before.size(); i++) {
                            if (firstCtx + i > lastShown) hits.add(new String[]{String.valueOf(firstCtx + i), before.get(i), "0"});
                        }
                        hits.add(new String[]{String.valueOf(no), shown, "1"});
                        lastShown = no;
                        afterLeft = context;
                        before.clear();
                    }
                    if (count >= room) break;
                } else if (wantLines) {
                    if (afterLeft > 0) {
                        hits.add(new String[]{String.valueOf(no), shown, "0"});
                        lastShown = no;
                        afterLeft--;
                    } else if (context > 0) {
                        before.add(shown);
                        if (before.size() > context) before.remove(0);
                    }
                }
            }
        } catch (IOException e) {
            return count;
        }
        return count;
    }
}
