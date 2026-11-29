package com.sentia.ai.app.permission;

/** The screen side of a question. Both calls come from the tool thread. */
public interface Prompter {
    void show(PermissionRequest request);

    /** The question is no longer needed (Stop was pressed). */
    void withdraw(PermissionRequest request);
}
