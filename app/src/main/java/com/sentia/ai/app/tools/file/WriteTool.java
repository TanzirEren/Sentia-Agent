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

import java.nio.charset.StandardCharsets;

/** Creates a file, or replaces a whole file. For small changes the model should use Edit. */
public class WriteTool extends WriteToolBase {
    @Override
    public String name() {
        return "Write";
    }

    @Override
    public String description() {
        return "Create a new file or replace the whole content of a file. To replace an existing file you must Read it first. "
                + "For a small change use Edit instead.";
    }

    @Override
    public String jsonSchema() {
        return "{\"type\":\"object\",\"properties\":{"
                + "\"path\":{\"type\":\"string\",\"description\":\"File path relative to the workspace root\"},"
                + "\"content\":{\"type\":\"string\",\"description\":\"The full new content of the file\"}},"
                + "\"required\":[\"path\",\"content\"]}";
    }

    @Override
    public String summary(JSONObject input) {
        return input.optString("path", "").trim();
    }

    @Override
    public Change plan(JSONObject in, ToolContext ctx) throws Exception {
        String path = FileOps.path(in, "path");
        FileOps.protect(path);
        if (!in.has("content")) throw new ToolException("Missing parameter: content");
        String content = FileOps.lf(in.optString("content", ""));
        if (content.getBytes(StandardCharsets.UTF_8).length > WorkspaceFs.MAX_TEXT_BYTES) {
            throw new ToolException("The content is too large (limit 8 MB).");
        }
        WorkspaceFs fs = ctx.fs();
        WsEntry st = fs.stat(path);
        Change ch = new Change();
        ch.tool = "Write";
        ch.kind = Change.WRITE;
        ch.path = path;
        if (st != null && st.dir) throw new ToolException(path + " is a folder, not a file.");
        if (st == null) {
            ch.isNew = true;
            ch.before = "";
            ch.createdDir = FileOps.createdDir(fs, path);
        } else {
            WorkspaceFs.TextDoc d;
            try {
                d = fs.readText(path);
            } catch (WsException e) {
                if (e.code == WsException.BINARY || e.code == WsException.NOT_UTF8 || e.code == WsException.TOO_LARGE) {
                    throw new ToolException(path + " is a binary or very large file and cannot be replaced as text.");
                }
                throw e;
            }
            if (!ctx.reads().wasRead(path)) {
                throw new ToolException("You must Read " + path + " before replacing it, so you do not lose what is in it.");
            }
            if (!ctx.reads().isFresh(path, d.modified, d.size)) {
                throw new ToolException(path + " changed since you read it. Read it again first.");
            }
            ch.before = d.text;
            ch.crlf = d.crlf;
            ch.bom = d.bom;
        }
        ch.after = content;
        DiffEngine.Result r = DiffEngine.diff(ch.before, ch.after);
        ch.added = r.added;
        ch.removed = r.removed;
        if (!ch.isNew && r.isEmpty()) throw new ToolException("The file already has exactly this content. Nothing to change.");
        ch.baseSha = Hashing.stateOf(fs, path);
        ch.summary = (ch.isNew ? "Create " : "Overwrite ") + path;
        return ch;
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
        int lines = ch.after.isEmpty() ? 0 : ch.after.split("\n", -1).length - (ch.after.endsWith("\n") ? 1 : 0);
        return ch.isNew ? "Created " + ch.path + " (" + lines + " lines)."
                : "Replaced " + ch.path + " (+" + ch.added + " -" + ch.removed + ").";
    }
}
