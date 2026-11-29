package com.sentia.ai.app.tools.file;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.tools.Tool;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.tools.ToolResult;
import com.sentia.ai.app.workspace.WsException;

import org.json.JSONObject;

/**
 * The common steps of every tool that changes files:
 * plan (dry run), check that nothing changed while the user decided, save undo data, apply, record.
 */
abstract class WriteToolBase implements Tool {
    @Override
    public final boolean writes() {
        return true;
    }

    @Override
    public boolean needsPermission(JSONObject input) {
        return true;
    }

    /** Applies the planned change to the workspace. The undo data is already saved. */
    abstract void apply(Change ch, ToolContext ctx) throws Exception;

    /** The text the model reads after a successful change. */
    abstract String describe(Change ch, ChangeRecord rec);

    /** Called after the change was applied, for example to update what the AI has read. */
    void afterApply(Change ch, ToolContext ctx) throws Exception {
    }

    @Override
    public ToolResult execute(JSONObject input, ToolContext ctx) throws Exception {
        Change ch = plan(input, ctx);
        if (ch == null) throw new ToolException("Nothing to do.");
        Change approved = ctx.approved();
        if (approved != null && !approved.baseSha.equals(ch.baseSha)) {
            throw new ToolException("This changed while it was waiting for the user's answer. Read the file again, then repeat the change.");
        }
        ChangeRecord rec;
        try {
            rec = ctx.checkpoints().begin(ctx.fs(), ch, ctx.sessionId(), ctx.callId());
        } catch (WsException e) {
            if (e.code == WsException.LIMIT || e.code == WsException.TOO_LARGE) {
                throw new ToolException("This is too big to keep undo data for, so it was not done. Ask the user to do it by hand.");
            }
            throw e;
        }
        try {
            apply(ch, ctx);
        } catch (Exception e) {
            ctx.checkpoints().discard(rec);
            throw e;
        }
        ctx.checkpoints().commit(ctx.fs(), ch, rec);
        afterApply(ch, ctx);
        String warn = Change.WRITE.equals(ch.kind) || Change.EDIT.equals(ch.kind) ? FileOps.postCheck(ch.path, ch.after) : "";
        return ToolResult.ok(describe(ch, rec) + warn).withChange(rec);
    }
}
