package com.sentia.ai.app.ui;

import com.sentia.ai.app.change.Change;

import java.util.LinkedHashMap;
import java.util.Map;

/** Hands a change that is still waiting for permission to the diff screen. Kept in memory only. */
final class DiffHolder {
    private static long counter;
    private static final Map<String, Change> MAP = new LinkedHashMap<String, Change>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Change> eldest) {
            return size() > 8;
        }
    };

    private DiffHolder() {}

    static synchronized String put(Change c) {
        String key = "p" + (++counter);
        MAP.put(key, c);
        return key;
    }

    static synchronized Change get(String key) {
        return MAP.get(key);
    }
}
