package com.sentia.ai.app.change;

import com.google.gson.Gson;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;
import com.sentia.ai.app.workspace.WsException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Keeps what is needed to undo an AI change: the old file (or folder) before it is changed, and the new text for
 * the diff screen. One folder per change inside the project's checkpoint folder. Old data is removed when the store
 * grows past its limit.
 */
public final class CheckpointStore {
    public static final long MAX_BEFORE_BYTES = 20L * 1024L * 1024L;
    public static final int MAX_TREE_FILES = 2000;
    public static final long MAX_DIFF_TEXT = 1024L * 1024L;
    public static final long DEFAULT_CAP = 50L * 1024L * 1024L;

    private static final Gson GSON = new Gson();
    private static final AtomicInteger COUNTER = new AtomicInteger();

    private final File dir;
    private final long cap;

    public CheckpointStore(File dir) {
        this(dir, DEFAULT_CAP);
    }

    public CheckpointStore(File dir, long cap) {
        this.dir = dir;
        this.cap = cap;
    }

    private static String newId() {
        return Long.toString(System.currentTimeMillis(), 36) + "-" + Integer.toString(COUNTER.incrementAndGet(), 36);
    }

    private File of(String id) {
        return new File(dir, id);
    }

    // ------------------------------------------------------------ before the change

    /** Saves what undo needs and returns the record. Call right before the change is applied. */
    public ChangeRecord begin(WorkspaceFs fs, Change ch, long sessionId, String callId) throws WsException {
        ChangeRecord r = ChangeRecord.from(ch, sessionId, callId);
        r.id = newId();
        File d = of(r.id);
        if (!d.mkdirs() && !d.isDirectory()) throw new WsException(WsException.IO, "Cannot create undo data");
        try {
            boolean fileBefore = (Change.WRITE.equals(ch.kind) || Change.EDIT.equals(ch.kind)) && !ch.isNew;
            if (Change.DELETE.equals(ch.kind)) {
                File src = fs.resolve(ch.path);
                if (src.isDirectory()) {
                    FileUtil.copyTree(src, new File(d, "before_tree"), MAX_TREE_FILES, MAX_BEFORE_BYTES);
                    r.hasTree = true;
                } else {
                    fileBefore = true;
                }
            }
            if (fileBefore) {
                byte[] bytes = fs.readBytes(ch.path, MAX_BEFORE_BYTES);
                try (FileOutputStream os = new FileOutputStream(new File(d, "before.bin"))) {
                    os.write(bytes);
                } catch (IOException e) {
                    throw new WsException(WsException.IO, "Cannot save undo data");
                }
                r.hasBefore = true;
            }
        } catch (WsException e) {
            FileUtil.deleteTree(d);
            throw e;
        }
        return r;
    }

    /** Throws away the undo data of a change that failed to apply. */
    public void discard(ChangeRecord r) {
        if (r != null && r.id != null && !r.id.isEmpty()) FileUtil.deleteTree(of(r.id));
    }

    // ------------------------------------------------------------ after the change

    /** Records the result: fingerprint, the new text for the diff screen, and the record file. */
    public void commit(WorkspaceFs fs, Change ch, ChangeRecord r) throws WsException {
        String target = Change.MOVE.equals(ch.kind) || Change.COPY.equals(ch.kind) ? ch.path2 : ch.path;
        r.afterSha = Change.DELETE.equals(ch.kind) ? Hashing.ABSENT : Hashing.stateOf(fs, target);
        r.diff = false;
        if (ch.hasTextDiff()) {
            boolean beforeOk = ch.isNew || r.hasBefore;
            boolean small = ch.after.length() <= MAX_DIFF_TEXT && ch.before.length() <= MAX_DIFF_TEXT;
            if (small && beforeOk) {
                write(new File(of(r.id), "after.txt"), ch.after);
                if (ch.isNew || ch.before.isEmpty()) write(new File(of(r.id), "before.txt"), ch.before);
                r.hasAfter = true;
                r.diff = true;
            }
        }
        saveMeta(r);
        prune();
    }

    private static void write(File f, String text) throws WsException {
        try (FileOutputStream os = new FileOutputStream(f)) {
            os.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new WsException(WsException.IO, "Cannot save undo data");
        }
    }

    public void saveMeta(ChangeRecord r) throws WsException {
        write(new File(of(r.id), "meta.json"), GSON.toJson(r));
    }

    // ------------------------------------------------------------ reading back

    public ChangeRecord loadMeta(String id) {
        File f = new File(of(id), "meta.json");
        if (!f.isFile()) return null;
        try {
            return GSON.fromJson(readText(f), ChangeRecord.class);
        } catch (RuntimeException | IOException e) {
            return null;
        }
    }

    /** {before, after} text for the diff screen, or null when it was not kept. */
    public String[] loadDiffTexts(ChangeRecord r) {
        if (r == null || !r.diff) return null;
        try {
            String after = Change.DELETE.equals(r.kind) ? "" : readText(new File(of(r.id), "after.txt"));
            String before;
            File bin = new File(of(r.id), "before.bin");
            if (bin.isFile()) {
                before = decode(readBytes(bin));
                if (before == null) return null;
            } else {
                File bt = new File(of(r.id), "before.txt");
                before = bt.isFile() ? readText(bt) : "";
            }
            return new String[]{before, after};
        } catch (IOException e) {
            return null;
        }
    }

    /** Decodes saved file bytes as text with "\n" line ends. Null when it is not UTF-8 text. */
    static String decode(byte[] data) {
        int off = data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF ? 3 : 0;
        try {
            String s = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data, off, data.length - off)).toString();
            return s.replace("\r\n", "\n");
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    private static byte[] readBytes(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    private static String readText(File f) throws IOException {
        return new String(readBytes(f), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------ undo

    /**
     * Puts things back. Without force, a result that was changed by someone else since is not touched (CONFLICT).
     */
    public UndoResult undo(WorkspaceFs fs, ChangeRecord r, boolean force) {
        if (r == null || !ChangeRecord.APPLIED.equals(r.status)) return UndoResult.NOT_UNDOABLE;
        try {
            switch (r.kind) {
                case Change.WRITE:
                case Change.EDIT:
                    return r.isNew ? undoNewFile(fs, r, force) : undoOverwrite(fs, r, force);
                case Change.DELETE:
                    return undoDelete(fs, r, force);
                case Change.MOVE:
                    return undoMove(fs, r, force);
                case Change.COPY:
                    return undoCopy(fs, r, force);
                case Change.MKDIR:
                    return undoMkdir(fs, r, force);
                default:
                    return UndoResult.NOT_UNDOABLE;
            }
        } catch (WsException e) {
            return UndoResult.ERROR;
        }
    }

    private boolean unchanged(WorkspaceFs fs, String path, ChangeRecord r) throws WsException {
        return Hashing.stateOf(fs, path).equals(r.afterSha);
    }

    private UndoResult undoNewFile(WorkspaceFs fs, ChangeRecord r, boolean force) throws WsException {
        String state = Hashing.stateOf(fs, r.path);
        if (state.equals(Hashing.ABSENT)) {
            finish(r);
            return UndoResult.OK;
        }
        if (!force && !state.equals(r.afterSha)) return UndoResult.CONFLICT;
        fs.delete(r.path);
        removeCreatedDir(fs, r);
        finish(r);
        return UndoResult.OK;
    }

    private void removeCreatedDir(WorkspaceFs fs, ChangeRecord r) throws WsException {
        if (r.createdDir == null || r.createdDir.isEmpty()) return;
        WsEntry e = fs.stat(r.createdDir);
        if (e != null && e.dir && fs.treeInfo(r.createdDir).files == 0) fs.delete(r.createdDir);
    }

    private UndoResult undoOverwrite(WorkspaceFs fs, ChangeRecord r, boolean force) throws WsException {
        File before = new File(of(r.id), "before.bin");
        if (!r.hasBefore || !before.isFile()) return UndoResult.NOT_UNDOABLE;
        if (!force && !unchanged(fs, r.path, r)) return UndoResult.CONFLICT;
        try {
            fs.writeBytes(r.path, readBytes(before));
        } catch (IOException e) {
            return UndoResult.ERROR;
        }
        finish(r);
        return UndoResult.OK;
    }

    private UndoResult undoDelete(WorkspaceFs fs, ChangeRecord r, boolean force) throws WsException {
        String state = Hashing.stateOf(fs, r.path);
        if (!state.equals(Hashing.ABSENT) && !force) return UndoResult.CONFLICT;
        if (r.hasTree) {
            File tree = new File(of(r.id), "before_tree");
            if (!tree.isDirectory()) return UndoResult.NOT_UNDOABLE;
            if (!state.equals(Hashing.ABSENT)) fs.delete(r.path);
            File target = fs.resolve(r.path);
            File parent = target.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            FileUtil.copyTree(tree, target, MAX_TREE_FILES * 10, MAX_BEFORE_BYTES * 5);
        } else {
            File before = new File(of(r.id), "before.bin");
            if (!r.hasBefore || !before.isFile()) return UndoResult.NOT_UNDOABLE;
            try {
                fs.writeBytes(r.path, readBytes(before));
            } catch (IOException e) {
                return UndoResult.ERROR;
            }
        }
        finish(r);
        return UndoResult.OK;
    }

    private UndoResult undoMove(WorkspaceFs fs, ChangeRecord r, boolean force) throws WsException {
        if (!Hashing.stateOf(fs, r.path).equals(Hashing.ABSENT)) return UndoResult.CONFLICT;
        if (Hashing.stateOf(fs, r.path2).equals(Hashing.ABSENT)) return UndoResult.NOT_UNDOABLE;
        if (!force && !unchanged(fs, r.path2, r)) return UndoResult.CONFLICT;
        String parent = WorkspaceFs.parentOf(r.path);
        if (!parent.isEmpty() && fs.stat(parent) == null) fs.mkdir(parent);
        fs.move(r.path2, parent);
        String moved = WorkspaceFs.join(parent, WorkspaceFs.lastSegment(r.path2));
        if (!moved.equals(r.path)) fs.rename(moved, WorkspaceFs.lastSegment(r.path));
        finish(r);
        return UndoResult.OK;
    }

    private UndoResult undoCopy(WorkspaceFs fs, ChangeRecord r, boolean force) throws WsException {
        String state = Hashing.stateOf(fs, r.path2);
        if (state.equals(Hashing.ABSENT)) {
            finish(r);
            return UndoResult.OK;
        }
        if (!force && !state.equals(r.afterSha)) return UndoResult.CONFLICT;
        fs.delete(r.path2);
        finish(r);
        return UndoResult.OK;
    }

    private UndoResult undoMkdir(WorkspaceFs fs, ChangeRecord r, boolean force) throws WsException {
        WsEntry e = fs.stat(r.path);
        if (e == null) {
            finish(r);
            return UndoResult.OK;
        }
        if (!e.dir) return UndoResult.CONFLICT;
        if (fs.treeInfo(r.path).files > 0) return force ? UndoResult.NOT_UNDOABLE : UndoResult.CONFLICT;
        fs.delete(r.path);
        finish(r);
        return UndoResult.OK;
    }

    /** Marks the record as undone. The saved copy is kept in case the user wants the diff later. */
    private void finish(ChangeRecord r) throws WsException {
        r.status = ChangeRecord.UNDONE;
        saveMeta(r);
    }

    // ------------------------------------------------------------ housekeeping

    /** Removes the oldest changes until the store is under its size limit. */
    public void prune() {
        File[] all = dir.listFiles();
        if (all == null) return;
        long total = 0;
        for (File f : all) total += FileUtil.sizeOf(f);
        if (total <= cap) return;
        Arrays.sort(all, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        for (File f : all) {
            if (total <= cap) break;
            long s = FileUtil.sizeOf(f);
            FileUtil.deleteTree(f);
            total -= s;
        }
    }

    public long size() {
        return FileUtil.sizeOf(dir);
    }

    public void deleteAll() {
        FileUtil.deleteTree(dir);
    }
}
