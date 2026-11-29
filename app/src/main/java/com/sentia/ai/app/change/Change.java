package com.sentia.ai.app.change;

/**
 * What a write tool is about to do, worked out before anything is written (a dry run).
 * The permission sheet shows it, the checkpoint is made from it, and it is applied only if it is still true.
 */
public final class Change {
    public static final String WRITE = "write", EDIT = "edit", DELETE = "delete", MOVE = "move", COPY = "copy", MKDIR = "mkdir";

    public String tool = "";
    public String kind = "";
    /** Main path. For move and copy: the source. */
    public String path = "";
    /** Move and copy: the destination. */
    public String path2 = "";
    public boolean isNew;
    public boolean isDir;
    /** True for things that always ask, such as deleting many files. */
    public boolean dangerous;
    /** Text before and after (line ends are "\n"). Null when the change has no text diff. */
    public String before;
    public String after;
    /** How the file is written: line ends and byte order mark of the original. */
    public boolean crlf;
    public boolean bom;
    public int files;
    public long bytes;
    public int added;
    public int removed;
    /** State of the target when this was planned. If it differs when applying, the change is refused. */
    public String baseSha = "";
    /** The top-most folder this change will create, so Undo can remove it again. */
    public String createdDir;
    /** One short line: "Edit src/Main.java". */
    public String summary = "";
    /** For Edit and MultiEdit: how many replacements. */
    public int replacements;
    /** For Edit and MultiEdit: the first changed line and the last line of the new text there (1-based). */
    public int firstLine = 1;
    public int lastLine = 1;

    public boolean hasTextDiff() {
        return before != null && after != null;
    }
}
