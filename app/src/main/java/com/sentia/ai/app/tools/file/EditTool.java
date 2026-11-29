package com.sentia.ai.app.tools.file;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;

import org.json.JSONObject;

/** Replaces exact text in a file. old_string must match exactly and be unique, so a wrong edit is hard to make. */
public class EditTool extends WriteToolBase {
    @Override
    public String name() {
        return "Edit";
    }

    @Override
    public String description() {
        return "Replace exact text in a file. Read the file first. old_string must match the file exactly (spaces and indentation too) "
                + "and must appear only once, unless replace_all is true. Include a few surrounding lines to make it unique.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"path\":{\"type\":\"string\",\"description\":\"File path relative to the workspace root\"},"
                + "\"old_string\":{\"type\":\"string\",\"description\":\"The exact text to replace, without line numbers\"},"
                + "\"new_string\":{\"type\":\"string\",\"description\":\"The text to put instead\"},"
                + "\"replace_all\":{\"type\":\"boolean\",\"description\":\"Replace every match, default false\"}},"
                + "\"required\":[\"path\",\"old_string\",\"new_string\"]}";
    }

    @Override
    public String summary(JSONObject input) {
        return input.optString("path", "").trim();
    }

    @Override
    public Change plan(JSONObject in, ToolContext ctx) throws Exception {
        String path = FileOps.path(in, "path");
        FileOps.protect(path);
        WorkspaceFs.TextDoc d = EditCore.load(path, ctx);
        String oldS = FileOps.lf(in.optString("old_string", ""));
        String newS = FileOps.lf(in.optString("new_string", ""));
        EditCore.Step s = EditCore.replace(path, d.text, oldS, newS, EditCore.flag(in, "replace_all"), "");
        return EditCore.build("Edit", path, d, s.text, s.count, s.firstLine, s.firstLine + s.newLines - 1, ctx);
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
        return "Edited " + ch.path + ": " + ch.replacements + (ch.replacements == 1 ? " replacement" : " replacements")
                + " (+" + ch.added + " -" + ch.removed + ").\n"
                + FileOps.snippet(ch.after, ch.firstLine, ch.lastLine, 2);
    }
}
