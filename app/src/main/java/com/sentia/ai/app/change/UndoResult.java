package com.sentia.ai.app.change;

/** The outcome of an Undo. */
public enum UndoResult {
    /** Done. */
    OK,
    /** The file or folder was changed after the AI changed it. Undo again with force to overwrite. */
    CONFLICT,
    /** The saved copy is gone (cleaned up) or this change cannot be undone. */
    NOT_UNDOABLE,
    /** A file problem happened. */
    ERROR
}
