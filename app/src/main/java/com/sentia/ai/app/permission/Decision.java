package com.sentia.ai.app.permission;

/** The user's answer. */
public final class Decision {
    public final boolean allow;
    /** Allow, and do not ask again for this tool in this project. */
    public final boolean always;
    /** For a denial: what the user wrote, sent to the model. */
    public final String reason;

    private Decision(boolean allow, boolean always, String reason) {
        this.allow = allow;
        this.always = always;
        this.reason = reason == null ? "" : reason;
    }

    public static final Decision ALLOW_ONCE = new Decision(true, false, "");
    public static final Decision ALWAYS = new Decision(true, true, "");

    public static Decision deny(String reason) {
        return new Decision(false, false, reason);
    }
}
