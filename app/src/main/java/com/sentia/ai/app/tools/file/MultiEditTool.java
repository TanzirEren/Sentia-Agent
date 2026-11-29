package com.sentia.ai.app.tools.file;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;

import org.json.JSONArray;
import org.json.JSONObject;

/** Several edits in one file, all or nothing. Each edit sees the result of the one before it. */
public class MultiEditTool extends WriteToolBase {
    private static final int MAX_EDITS = 40;

    @Override
    public String name() {
        return "MultiEdit";
    }

    @Override
    public String description() {
        return "Make several edits in one file in one step. They are applied in order, each on the result of the previous one. "
                + "If one fails, nothing is changed. Same rules as Edit.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"path\":{\"type\":\"string\",\"description\":\"File path relative to the workspace root\"},"
                + "\"edits\":{\"type\":\"array\",\"description\":\"The edits, in order\",\"items\":{\"type\":\"object\",\"properties\":{"
                + "\"old_string\":{\"type\":\"string\"},\"new_string\":{\"type\":\"string\"},\"replace_all\":{\"type\":\"boolean\"}},"
                + "\"required\":[\"old_string\",\"new_string\"]}}},"
                + "\"required\":[\"path\",\"edits\"]}";
    }

    @Override
    public String summary(JSONObject input) {
        JSONArray e = input.optJSONArray("edits");
        return input.optString("path", "").trim() + (e == null ? "" : "  (" + e.length() + " edits)");
    }

    @Override
    public Change plan(JSONObject in, ToolContext ctx) throws Exception {
        String path = FileOps.path(in, "path");
        FileOps.protect(path);
        JSONArray edits = in.optJSONArray("edits");
        if (edits == null || edits.length() == 0) throw new ToolException("Missing parameter: edits (a non-empty list).");
        if (edits.length() > MAX_EDITS) throw new ToolException("Too many edits in one call (limit " + MAX_EDITS + ").");
        WorkspaceFs.TextDoc d = EditCore.load(path, ctx);
        String text = d.text;
        int total = 0;
        int firstLine = 1;
        boolean firstSet = false;
        for (int i = 0; i < edits.length(); i++) {
            JSONObject e = edits.optJSONObject(i);
            if (e == null) throw new ToolException("Edit #" + (i + 1) + " is not an object.");
            EditCore.Step s = EditCore.replace(path, text, FileOps.lf(e.optString("old_string", "")),
                    FileOps.lf(e.optString("new_string", "")), EditCore.flag(e, "replace_all"), "Edit #" + (i + 1) + ": ");
            text = s.text;
            total += s.count;
            if (!firstSet) {
                firstLine = s.firstLine;
                firstSet = true;
            }
        }
        return EditCore.build("MultiEdit", path, d, text, total, firstLine, firstLine, ctx);
    }

    @Override
    void apply(Change ch, ToolContext ctx) throws Exception {
        ctx.fs().writeText(ch.path, ch.after, ch.crlf, ch.bom);
    }

    @Override
    void afterApply(Change ch, ToolContext ctx) throws Exception {
        WsEntry st = ctx.fs().stat(ch.path);
        if (st != null) ctx.reads().mark(ch.path, st.modified, st.size);
    }

    @Override
    String describe(Change ch, ChangeRecord rec) {
        return "Edited " + ch.path + ": " + ch.replacements + " replacements in total (+" + ch.added + " -" + ch.removed + ").\n"
                + FileOps.snippet(ch.after, ch.firstLine, ch.lastLine, 2);
    }
}
