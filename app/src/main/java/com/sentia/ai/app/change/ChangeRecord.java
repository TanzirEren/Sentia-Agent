package com.sentia.ai.app.change;

/** What was done (or refused) for one tool call. Saved with the tool message and next to the undo data. */
public final class ChangeRecord {
    public static final String APPLIED = "applied", UNDONE = "undone", DENIED = "denied";

    public String id = "";
    public long sessionId;
    public String callId = "";
    public String tool = "";
    public String kind = "";
    public String path = "";
    public String path2 = "";
    public boolean isNew;
    public boolean isDir;
    public int added;
    public int removed;
    public int files;
    public long bytes;
    public int replacements;
    public String status = APPLIED;
    public long time;
    /** State of the result right after the change. Undo checks it so it does not overwrite newer work. */
    public String afterSha = "";
    public String createdDir;
    public boolean hasBefore;
    public boolean hasTree;
    public boolean hasAfter;
    /** True when a before and after text are available for the diff screen. */
    public boolean diff;
    public String note = "";

    public static ChangeRecord from(Change c, long sessionId, String callId) {
        ChangeRecord r = new ChangeRecord();
        r.sessionId = sessionId;
        r.callId = callId == null ? "" : callId;
        r.tool = c.tool;
        r.kind = c.kind;
        r.path = c.path;
        r.path2 = c.path2;
        r.isNew = c.isNew;
        r.isDir = c.isDir;
        r.added = c.added;
        r.removed = c.removed;
        r.files = c.files;
        r.bytes = c.bytes;
        r.replacements = c.replacements;
        r.createdDir = c.createdDir;
        r.time = System.currentTimeMillis();
        return r;
    }

    /** A record for a change the user did not allow. Nothing was written, so there is no undo data. */
    public static ChangeRecord denied(Change c, long sessionId, String callId, String reason) {
        ChangeRecord r = c == null ? new ChangeRecord() : from(c, sessionId, callId);
        r.status = DENIED;
        r.note = reason == null ? "" : reason;
        return r;
    }

    public boolean canUndo() {
        return APPLIED.equals(status) && id != null && !id.isEmpty();
    }
}
