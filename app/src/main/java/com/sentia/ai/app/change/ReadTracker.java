package com.sentia.ai.app.change;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers which files the AI has read, and how they looked then. A file must be read before it is edited,
 * and a file that changed since it was read must be read again. Kept in memory, per project.
 */
public final class ReadTracker {
    private static final Map<Long, ReadTracker> BY_PROJECT = new ConcurrentHashMap<>();

    private final Map<String, long[]> seen = new ConcurrentHashMap<>();

    public static ReadTracker forProject(long projectId) {
        ReadTracker t = BY_PROJECT.get(projectId);
        if (t == null) {
            t = new ReadTracker();
            ReadTracker old = BY_PROJECT.putIfAbsent(projectId, t);
            if (old != null) t = old;
        }
        return t;
    }

    public void mark(String path, long modified, long size) {
        seen.put(path, new long[]{modified, size});
    }

    public boolean wasRead(String path) {
        return seen.containsKey(path);
    }

    /** True when the file still looks like it did when it was read. */
    public boolean isFresh(String path, long modified, long size) {
        long[] v = seen.get(path);
        return v != null && v[0] == modified && v[1] == size;
    }

    public void forget(String path) {
        seen.remove(path);
    }

    public void clear() {
        seen.clear();
    }
}
