package com.sentia.ai.app.permission;

/** How much the AI may do without asking. */
public enum Mode {
    /** Ask before every change. */
    ASK(0),
    /** Writing and editing files is allowed. Deleting and moving still ask. */
    ACCEPT_EDITS(1),
    /** The AI can look but not change anything. */
    READ_ONLY(2);

    public final int code;

    Mode(int code) {
        this.code = code;
    }

    public static Mode from(int code) {
        for (Mode m : values()) if (m.code == code) return m;
        return ASK;
    }
}
