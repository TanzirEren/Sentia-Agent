package com.sentia.ai.app.agent;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.net.ToolCall;
import com.sentia.ai.app.permission.Decision;
import com.sentia.ai.app.tools.Tool;

import org.json.JSONObject;

/**
 * Asked before a tool that needs permission runs. It is called on the tool thread and may block
 * while the user decides. change is the dry run of a write tool (null for other tools).
 */
public interface PermissionGate {
    Decision decide(Tool tool, JSONObject input, ToolCall call, Change change);

    PermissionGate ALLOW_ALL = new PermissionGate() {
        @Override
        public Decision decide(Tool tool, JSONObject input, ToolCall call, Change change) {
            return Decision.ALLOW_ONCE;
        }
    };
}
