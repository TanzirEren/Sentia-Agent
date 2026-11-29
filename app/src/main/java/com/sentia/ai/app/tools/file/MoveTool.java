package com.sentia.ai.app.tools.file;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.change.Hashing;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;

import org.json.JSONObject;
import java.io.File;

/** Moves or renames a file or folder. The destination must not exist. */
public class MoveTool extends WriteToolBase {
    @Override
    public String name() {
        return "Move";
    }

    @Override
    public String description() {
        return "Move or rename a file or folder. source is the current path, destination is the new full path (including the new name). "
                + "The destination must not exist yet.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"source\":{\"type\":\"string\",\"description\":\"Current path\"},"
                + "\"destination\":{\"type\":\"string\",\"description\":\"New full path\"}},"
                + "\"required\":[\"source\",\"destination\"]}";
    }

    @Override
    public String summary(JSONObject input) {
        return input.optString("source", "").trim() + "  ->  " + input.optString("destination", "").trim();
    }

    @Override
    public Change plan(JSONObject in, ToolContext ctx) throws Exception {
        String src = FileOps.path(in, "source");
        String dst = FileOps.path(in, "destination");
        FileOps.protect(src);
        FileOps.protect(dst);
        WorkspaceFs fs = ctx.fs();
        WsEntry st = fs.stat(src);
        if (st == null) throw new ToolException("Not found: " + src);
        if (src.equals(dst)) throw new ToolException("source and destination are the same.");
        if (st.dir && dst.startsWith(src + "/")) throw new ToolException("A folder cannot be moved into itself.");
        if (fs.stat(dst) != null) throw new ToolException("The destination already exists: " + dst);
        WorkspaceFs.validateName(WorkspaceFs.lastSegment(dst));
        Change ch = new Change();
        ch.tool = "Move";
        ch.kind = Change.MOVE;
        ch.path = src;
        ch.path2 = dst;
        ch.isDir = st.dir;
        ch.createdDir = FileOps.createdDir(fs, dst);
        ch.baseSha = Hashing.stateOf(fs, src) + "|" + Hashing.stateOf(fs, dst);
        ch.summary = "Move " + src + " to " + dst;
        return ch;
    }

    @Override
    void apply(Change ch, ToolContext ctx) throws Exception {
        WorkspaceFs fs = ctx.fs();
        File parent = fs.resolve(WorkspaceFs.parentOf(ch.path2));
        if (!parent.exists()) parent.mkdirs();
        String destDir = WorkspaceFs.parentOf(ch.path2);
        String newName = WorkspaceFs.lastSegment(ch.path2);
        if (WorkspaceFs.parentOf(ch.path).equals(destDir)) {
            fs.rename(ch.path, newName);
        } else {
            String moved = fs.move(ch.path, destDir);
            if (!WorkspaceFs.lastSegment(moved).equals(newName)) fs.rename(moved, newName);
        }
    }

    @Override
    void afterApply(Change ch, ToolContext ctx) throws Exception {
        ctx.reads().forget(ch.path);
    }

    @Override
    String describe(Change ch, ChangeRecord rec) {
        return "Moved " + ch.path + " to " + ch.path2 + ". The user can undo this.";
    }
}
