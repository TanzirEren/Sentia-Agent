package com.sentia.ai.app.permission;

/** "Always allow": a tool the user trusts in one project. pattern is kept for later (for example src/**). */
public final class Rule {
    public long projectId;
    public String projectName = "";
    public String tool = "";
    public String pattern = "*";
    public long time;

    public Rule() {}

    public Rule(long projectId, String projectName, String tool) {
        this.projectId = projectId;
        this.projectName = projectName == null ? "" : projectName;
        this.tool = tool;
        this.time = System.currentTimeMillis();
    }
}
