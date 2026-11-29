package com.sentia.ai.app.tools;

/** A problem the model should read and fix, for example "old_string was not found". The message goes back to the model. */
public class ToolException extends Exception {
    public ToolException(String message) {
        super(message);
    }
}
