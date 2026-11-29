package com.sentia.ai.app.change;

import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsException;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/** Fingerprints of files and folders. Used to notice that something changed after it was planned. */
public final class Hashing {
    public static final String ABSENT = "absent";

    private Hashing() {}

    public static String hex(byte[] h) {
        StringBuilder sb = new StringBuilder();
        for (byte b : h) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    public static String sha1(byte[] data) {
        try {
            return hex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(Arrays.hashCode(data));
        }
    }

    /** "absent", the SHA-1 of a file, or a signature of a folder (names, sizes and times of everything inside). */
    public static String stateOf(WorkspaceFs fs, String rel) throws WsException {
        File f = fs.resolve(rel);
        if (!f.exists()) return ABSENT;
        try {
            if (f.isDirectory()) {
                StringBuilder sb = new StringBuilder();
                signature(f, "", sb, 0);
                return "dir:" + sha1(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            try (InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            return hex(md.digest());
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new WsException(WsException.IO, "Cannot read " + rel);
        }
    }

    private static void signature(File dir, String prefix, StringBuilder sb, int depth) {
        if (depth > 40) return;
        File[] kids = dir.listFiles();
        if (kids == null) return;
        Arrays.sort(kids);
        for (File k : kids) {
            String name = prefix + k.getName();
            if (k.isDirectory()) {
                sb.append(name).append("/\n");
                signature(k, name + "/", sb, depth + 1);
            } else {
                sb.append(name).append(':').append(k.length()).append(':').append(k.lastModified()).append('\n');
            }
        }
    }
}
