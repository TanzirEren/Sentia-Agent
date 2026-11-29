package com.sentia.ai.app.agent;

import android.content.Context;

import com.sentia.ai.app.change.CheckpointStore;
import com.sentia.ai.app.change.ReadTracker;
import com.sentia.ai.app.tools.ToolContext;
import com.sentia.ai.app.workspace.WorkspaceFs;

import java.io.File;

/** Builds the tool context on the phone: where the undo data of a project lives, and what the AI has read. */
public final class ToolContexts {
    private ToolContexts() {}

    public static File checkpointDir(Context app, long projectId) {
        return new File(new File(app.getApplicationContext().getFilesDir(), "checkpoints"), String.valueOf(projectId));
    }

    public static File checkpointRoot(Context app) {
        return new File(app.getApplicationContext().getFilesDir(), "checkpoints");
    }

    public static CheckpointStore store(Context app, long projectId) {
        return new CheckpointStore(checkpointDir(app, projectId));
    }

    public static ToolContext create(Context app, long projectId, long sessionId, WorkspaceFs fs) {
        return new ToolContext(fs, projectId, sessionId, ReadTracker.forProject(projectId), store(app, projectId));
    }
}
