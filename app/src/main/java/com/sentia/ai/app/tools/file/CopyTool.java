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

/** Copies a file or a folder. The destination must not exist. */
public class CopyTool extends WriteToolBase {
    @Override
    public String name() {
        return "Copy";
    }

    @Override
    public String description() {
        return "Copy a file or folder. source is the path to copy, destination is the full path of the copy (including its name). "
                + "The destination must not exist yet.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"source\":{\"type\":\"string\",\"description\":\"Path to copy\"},"
                + "\"destination\":{\"type\":\"string\",\"description\":\"Full path of the copy\"}},"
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
        FileOps.protect(dst);
        WorkspaceFs fs = ctx.fs();
        WsEntry st = fs.stat(src);
        if (st == null) throw new ToolException("Not found: " + src);
        if (st.dir && dst.startsWith(src + "/")) throw new ToolException("A folder cannot be copied into itself.");
        if (fs.stat(dst) != null) throw new ToolException("The destination already exists: " + dst);
        WorkspaceFs.validateName(WorkspaceFs.lastSegment(dst));
        Change ch = new Change();
        ch.tool = "Copy";
        ch.kind = Change.COPY;
        ch.path = src;
        ch.path2 = dst;
        ch.isDir = st.dir;
        if (st.dir) {
            WorkspaceFs.TreeInfo t = fs.treeInfo(src);
            ch.files = t.files;
            ch.bytes = t.bytes;
        } else {
            ch.files = 1;
            ch.bytes = st.size;
        }
        ch.createdDir = FileOps.createdDir(fs, dst);
        ch.baseSha = Hashing.stateOf(fs, src) + "|" + Hashing.stateOf(fs, dst);
        ch.summary = "Copy " + src + " to " + dst;
        return ch;
    }

    @Override
    void apply(Change ch, ToolContext ctx) throws Exception {
        WorkspaceFs fs = ctx.fs();
        File parent = fs.resolve(WorkspaceFs.parentOf(ch.path2));
        if (!parent.exists()) parent.mkdirs();
        fs.copy(ch.path, WorkspaceFs.parentOf(ch.path2), WorkspaceFs.lastSegment(ch.path2));
    }

    @Override
    String describe(Change ch, ChangeRecord rec) {
        return "Copied " + ch.path + " to " + ch.path2 + ".";
    }
}
