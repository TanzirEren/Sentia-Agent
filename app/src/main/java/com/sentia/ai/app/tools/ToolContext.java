package com.sentia.ai.app.tools;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.CheckpointStore;
import com.sentia.ai.app.change.ReadTracker;
import com.sentia.ai.app.workspace.WorkspaceFs;

/**
 * What a tool may use while it runs: the project workspace, what the AI has read, and the undo store.
 * It has no Android classes, so tools can be tested on a plain JVM. ToolContexts (agent package) builds it on the phone.
 */
public final class ToolContext {
    public static final int MAX_OUTPUT_CHARS = 30000;

    private final WorkspaceFs fs;
    private final long projectId;
    private final long sessionId;
    private final ReadTracker reads;
    private final CheckpointStore checkpoints;
    private String callId = "";
    private Change approved;

    public ToolContext(WorkspaceFs fs, long projectId, long sessionId, ReadTracker reads, CheckpointStore checkpoints) {
        this.fs = fs;
        this.projectId = projectId;
        this.sessionId = sessionId;
        this.reads = reads;
        this.checkpoints = checkpoints;
    }

    public WorkspaceFs fs() {
        return fs;
    }

    public long projectId() {
        return projectId;
    }

    public long sessionId() {
        return sessionId;
    }

    public ReadTracker reads() {
        return reads;
    }

    public CheckpointStore checkpoints() {
        return checkpoints;
    }

    /** The id of the call that is running now. */
    public String callId() {
        return callId;
    }

    public void setCallId(String id) {
        callId = id == null ? "" : id;
    }

    /** The change the user allowed. A write tool refuses to run if the situation changed while it waited. */
    public Change approved() {
        return approved;
    }

    public void setApproved(Change c) {
        approved = c;
    }
}
