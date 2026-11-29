package com.sentia.ai.app.change;

import com.sentia.ai.app.workspace.WsException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Plain file helpers for the checkpoint store. Symbolic links are never followed. */
final class FileUtil {
    private FileUtil() {}

    static boolean isSymlink(File f) {
        try {
            File parent = f.getParentFile();
            File self = parent == null ? f : new File(parent.getCanonicalFile(), f.getName());
            return !self.getCanonicalFile().equals(self.getAbsoluteFile());
        } catch (IOException e) {
            return true;
        }
    }

    /** Copies a folder. Stops with a LIMIT error when it has too many files or is too big. */
    static long copyTree(File src, File dst, int maxFiles, long maxBytes) throws WsException {
        long[] total = {0, 0};
        copy(src, dst, maxFiles, maxBytes, total, 0);
        return total[1];
    }

    private static void copy(File src, File dst, int maxFiles, long maxBytes, long[] total, int depth) throws WsException {
        if (depth > 45) throw new WsException(WsException.LIMIT, "Folder is too deep");
        if (isSymlink(src)) return;
        if (src.isDirectory()) {
            if (!dst.exists() && !dst.mkdirs()) throw new WsException(WsException.IO, "Cannot create a folder");
            File[] kids = src.listFiles();
            if (kids != null) for (File k : kids) copy(k, new File(dst, k.getName()), maxFiles, maxBytes, total, depth + 1);
        } else {
            total[0]++;
            total[1] += src.length();
            if (total[0] > maxFiles || total[1] > maxBytes) throw new WsException(WsException.LIMIT, "Too much data to keep for undo");
            try (InputStream in = new FileInputStream(src); OutputStream os = new FileOutputStream(dst)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            } catch (IOException e) {
                throw new WsException(WsException.IO, "Copy failed");
            }
        }
    }

    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory() && !isSymlink(f)) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteTree(k);
        }
        f.delete();
    }

    static long sizeOf(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) s += sizeOf(k);
        return s;
    }
}
