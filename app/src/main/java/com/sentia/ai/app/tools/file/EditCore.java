package com.sentia.ai.app.tools.file;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.Hashing;
import com.sentia.ai.app.diff.DiffEngine;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;
import com.sentia.ai.app.workspace.WsException;

import org.json.JSONObject;

/** The shared part of Edit and MultiEdit: load the file safely, replace text exactly, build the Change. */
final class EditCore {
    private EditCore() {}

    /** Result of one replacement. */
    static final class Step {
        String text;
        int count;
        int firstLine;
        int newLines;
    }

    /** The file must exist, be text, have been read, and not have changed since. */
    static WorkspaceFs.TextDoc load(String path, ToolContext ctx) throws ToolException, WsException {
        WorkspaceFs fs = ctx.fs();
        WsEntry st = fs.stat(path);
        if (st == null) throw new ToolException("File not found: " + path + ". To create a file use Write.");
        if (st.dir) throw new ToolException(path + " is a folder, not a file.");
        WorkspaceFs.TextDoc d;
        try {
            d = fs.readText(path);
        } catch (WsException e) {
            if (e.code == WsException.BINARY || e.code == WsException.NOT_UTF8 || e.code == WsException.TOO_LARGE) {
                throw new ToolException(path + " is a binary or very large file and cannot be edited as text.");
            }
            throw e;
        }
        if (!ctx.reads().wasRead(path)) {
            throw new ToolException("You must Read " + path + " before editing it.");
        }
        if (!ctx.reads().isFresh(path, d.modified, d.size)) {
            throw new ToolException(path + " changed since you read it. Read it again first.");
        }
        return d;
    }

    /** Replaces old with new. old must exist, and must be unique unless all is true. */
    static Step replace(String path, String text, String oldS, String newS, boolean all, String label) throws ToolException {
        if (oldS.isEmpty()) throw new ToolException(label + "old_string cannot be empty. To create a file use Write.");
        if (oldS.equals(newS)) throw new ToolException(label + "old_string and new_string are the same.");
        int count = FileOps.countOccurrences(text, oldS);
        if (count == 0) throw new ToolException(label + EditHints.notFound(path, text, oldS));
        if (count > 1 && !all) {
            StringBuilder where = new StringBuilder();
            int from = 0, shown = 0;
            while (shown < 5) {
                int i = text.indexOf(oldS, from);
                if (i < 0) break;
                if (shown > 0) where.append(", ");
                where.append(FileOps.lineOf(text, i));
                shown++;
                from = i + oldS.length();
            }
            throw new ToolException(label + "old_string matches " + count + " places (lines " + where + (count > shown ? ", ..." : "")
                    + "). Add more surrounding lines so it is unique, or set replace_all to true.");
        }
        Step s = new Step();
        int first = text.indexOf(oldS);
        s.firstLine = FileOps.lineOf(text, first);
        s.count = all ? count : 1;
        s.text = all ? text.replace(oldS, newS) : text.substring(0, first) + newS + text.substring(first + oldS.length());
        s.newLines = newS.isEmpty() ? 1 : newS.split("\n", -1).length;
        return s;
    }

    static Change build(String tool, String path, WorkspaceFs.TextDoc d, String after, int replacements, int firstLine, int lastLine, ToolContext ctx) throws WsException, ToolException {
        Change ch = new Change();
        ch.tool = tool;
        ch.kind = Change.EDIT;
        ch.path = path;
        ch.before = d.text;
        ch.after = after;
        ch.crlf = d.crlf;
        ch.bom = d.bom;
        ch.replacements = replacements;
        ch.firstLine = firstLine;
        ch.lastLine = lastLine;
        if (after.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > WorkspaceFs.MAX_TEXT_BYTES) {
            throw new ToolException("The result would be larger than 8 MB.");
        }
        DiffEngine.Result r = DiffEngine.diff(d.text, after);
        ch.added = r.added;
        ch.removed = r.removed;
        if (r.isEmpty()) throw new ToolException("This edit changes nothing.");
        ch.baseSha = Hashing.stateOf(ctx.fs(), path);
        ch.summary = "Edit " + path;
        return ch;
    }

    static boolean flag(JSONObject in, String key) {
        return in.optBoolean(key, false);
    }
}
