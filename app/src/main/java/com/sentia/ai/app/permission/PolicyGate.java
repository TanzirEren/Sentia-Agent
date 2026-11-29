package com.sentia.ai.app.permission;

import com.sentia.ai.app.agent.PermissionGate;
import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.net.ToolCall;
import com.sentia.ai.app.tools.Tool;

import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Applies the mode and the rules, and asks the user when needed. It runs on the tool thread and waits for the answer.
 * A cancelled run answers every open question with "no".
 */
public final class PolicyGate implements PermissionGate {
    public interface Flag {
        boolean isSet();
    }

    public interface ModeSource {
        Mode get();
    }

    private static final AtomicLong IDS = new AtomicLong();

    private final PermissionManager manager;
    private final ModeSource mode;
    private final long projectId;
    private final String projectName;
    private final Flag cancelled;
    private final Prompter prompter;
    private final List<ToolCall> batch;

    public PolicyGate(PermissionManager manager, ModeSource mode, long projectId, String projectName, Flag cancelled,
                      Prompter prompter, List<ToolCall> batch) {
        this.manager = manager;
        this.mode = mode;
        this.projectId = projectId;
        this.projectName = projectName;
        this.cancelled = cancelled;
        this.prompter = prompter;
        this.batch = batch;
    }

    @Override
    public Decision decide(Tool tool, JSONObject input, ToolCall call, Change change) {
        PermissionManager.Result r = manager.evaluate(mode.get(), tool, change, projectId);
        if (r.verdict == PermissionManager.Verdict.DENY) return Decision.deny(r.reason);
        if (r.verdict == PermissionManager.Verdict.ALLOW) return Decision.ALLOW_ONCE;
        if (cancelled.isSet()) return Decision.deny("Cancelled by the user.");

        int index = Math.max(0, batch.indexOf(call)) + 1;
        PermissionRequest req = new PermissionRequest(IDS.incrementAndGet(), call, tool.name(), change, index, batch.size());
        prompter.show(req);
        try {
            while (!req.await(250)) {
                if (cancelled.isSet()) {
                    req.resolve(Decision.deny("Cancelled by the user."));
                    prompter.withdraw(req);
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            req.resolve(Decision.deny("Interrupted."));
            prompter.withdraw(req);
        }
        Decision d = req.decision();
        if (d == null) d = Decision.deny("No answer.");
        // "always" is remembered, but never for a dangerous change
        if (d.allow && d.always && (change == null || !change.dangerous)) {
            manager.addRule(projectId, projectName, tool.name());
        }
        return d;
    }
}
