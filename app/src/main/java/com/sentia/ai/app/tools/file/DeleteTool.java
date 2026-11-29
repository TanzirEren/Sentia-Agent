package com.sentia.ai.app.tools.file;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.change.Hashing;
import com.sentia.ai.app.diff.DiffEngine;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;
import com.sentia.ai.app.workspace.WsException;

import org.json.JSONObject;

/** Deletes a file or a folder. The user can undo it, because the old data is kept. */
public class DeleteTool extends WriteToolBase {
    /** Deleting more files than this needs an extra warning. */
    public static final int DANGEROUS_FILES = 10;

    @Override
    public String name() {
        return "Delete";
    }

    @Override
    public String description() {
        return "Delete a file or a folder. A folder that is not empty needs recursive set to true.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"path\":{\"type\":\"string\",\"description\":\"File or folder path relative to the workspace root\"},"
                + "\"recursive\":{\"type\":\"boolean\",\"description\":\"Needed to delete a folder with files in it\"}},"
                + "\"required\":[\"path\"]}";
    }

    @Override
    public String summary(JSONObject input) {
        return input.optString("path", "").trim();
    }

    @Override
    public Change plan(JSONObject in, ToolContext ctx) throws Exception {
        String path = FileOps.path(in, "path");
        FileOps.protect(path);
        WorkspaceFs fs = ctx.fs();
        WsEntry st = fs.stat(path);
        if (st == null) throw new ToolException("Not found: " + path);
        Change ch = new Change();
        ch.tool = "Delete";
        ch.kind = Change.DELETE;
        ch.path = path;
        ch.isDir = st.dir;
        if (st.dir) {
            WorkspaceFs.TreeInfo t = fs.treeInfo(path);
            ch.files = t.files;
            ch.bytes = t.bytes;
            if ((t.files > 0 || t.dirs > 1) && !recursive(in)) {
                throw new ToolException(path + " is not empty (" + t.files + " files). Set recursive to true to delete it with everything inside.");
            }
            ch.dangerous = t.files > DANGEROUS_FILES;
        } else {
            ch.files = 1;
            ch.bytes = st.size;
            try {
                WorkspaceFs.TextDoc d = fs.readText(path);
                ch.before = d.text;
                ch.after = "";
                DiffEngine.Result r = DiffEngine.diff(ch.before, "");
                ch.added = 0;
                ch.removed = r.removed;
            } catch (WsException e) {
                // a binary file: no text diff, just the size
            }
        }
        ch.baseSha = Hashing.stateOf(fs, path);
        ch.summary = "Delete " + path;
        return ch;
    }

    private static boolean recursive(JSONObject in) {
        return in.optBoolean("recursive", false);
    }

    @Override
    void apply(Change ch, ToolContext ctx) throws Exception {
        ctx.fs().delete(ch.path);
    }

    @Override
    void afterApply(Change ch, ToolContext ctx) throws Exception {
        ctx.reads().forget(ch.path);
    }

    @Override
    String describe(Change ch, ChangeRecord rec) {
        return ch.isDir ? "Deleted folder " + ch.path + " (" + ch.files + " files). The user can undo this."
                : "Deleted " + ch.path + ". The user can undo this.";
    }
}
