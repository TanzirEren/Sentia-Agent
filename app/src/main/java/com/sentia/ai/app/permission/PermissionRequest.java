package com.sentia.ai.app.permission;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.net.ToolCall;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** One question to the user. The tool thread waits on it until the user answers. */
public final class PermissionRequest {
    public final long id;
    public final ToolCall call;
    public final String toolName;
    /** What would change. Null for tools that give no preview. */
    public final Change change;
    /** Position of this call in the reply, for "2 of 5". */
    public final int index;
    public final int total;

    private final CountDownLatch latch = new CountDownLatch(1);
    private volatile Decision decision;

    public PermissionRequest(long id, ToolCall call, String toolName, Change change, int index, int total) {
        this.id = id;
        this.call = call;
        this.toolName = toolName;
        this.change = change;
        this.index = index;
        this.total = total;
    }

    /** The first answer wins. */
    public synchronized void resolve(Decision d) {
        if (decision != null) return;
        decision = d;
        latch.countDown();
    }

    public boolean isResolved() {
        return decision != null;
    }

    public Decision decision() {
        return decision;
    }

    /** Waits up to the given time. Returns true when answered. */
    public boolean await(long millis) throws InterruptedException {
        return latch.await(millis, TimeUnit.MILLISECONDS);
    }
}
