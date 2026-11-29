package com.sentia.ai.app.tools.file;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.change.Hashing;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.tools.ToolResult;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;

import org.json.JSONObject;

/** Creates a folder, with its parent folders. */
public class CreateDirTool extends WriteToolBase {
    @Override
    public String name() {
        return "CreateDir";
    }

    @Override
    public String description() {
        return "Create a folder (and any missing parent folders). Write also creates folders by itself when it creates a file.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"path\":{\"type\":\"string\",\"description\":\"Folder path relative to the workspace root\"}},"
                + "\"required\":[\"path\"]}";
    }

    @Override
    public String summary(JSONObject input) {
        return input.optString("path", "").trim();
    }

    @Override
    public boolean needsPermission(JSONObject input) {
        return true;
    }

    @Override
    public Change plan(JSONObject in, ToolContext ctx) throws Exception {
        String path = FileOps.path(in, "path");
        FileOps.protect(path);
        WorkspaceFs fs = ctx.fs();
        WsEntry st = fs.stat(path);
        if (st != null && !st.dir) throw new ToolException(path + " exists and is a file.");
        if (st != null) return null; // already there
        for (String seg : path.split("/")) WorkspaceFs.validateName(seg);
        Change ch = new Change();
        ch.tool = "CreateDir";
        ch.kind = Change.MKDIR;
        ch.path = path;
        ch.isDir = true;
        ch.createdDir = FileOps.createdDir(fs, path + "/x");
        ch.baseSha = Hashing.stateOf(fs, path);
        ch.summary = "Create folder " + path;
        return ch;
    }

    @Override
    public ToolResult execute(JSONObject in, ToolContext ctx) throws Exception {
        String path = FileOps.path(in, "path");
        WsEntry st = ctx.fs().stat(path);
        if (st != null && st.dir) return ToolResult.ok("The folder already exists: " + path);
        return super.execute(in, ctx);
    }

    @Override
    void apply(Change ch, ToolContext ctx) throws Exception {
        java.io.File f = ctx.fs().resolve(ch.path);
        if (!f.exists() && !f.mkdirs()) throw new ToolException("Could not create the folder.");
    }

    @Override
    String describe(Change ch, ChangeRecord rec) {
        return "Created folder " + ch.path + ".";
    }
}
