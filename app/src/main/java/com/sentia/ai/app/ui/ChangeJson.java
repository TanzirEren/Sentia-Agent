package com.sentia.ai.app.ui;

import com.google.gson.Gson;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.data.db.MessageEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the change record stored with a tool message. Results are cached, because the chat redraws often. */
final class ChangeJson {
    private static final Gson GSON = new Gson();
    private static final Map<String, ChangeRecord> CACHE = new LinkedHashMap<String, ChangeRecord>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ChangeRecord> eldest) {
            return size() > 200;
        }
    };

    private ChangeJson() {}

    /** One tool message that changed (or tried to change) a file. */
    static final class Entry {
        final MessageEntity msg;
        final ChangeRecord rec;

        Entry(MessageEntity msg, ChangeRecord rec) {
            this.msg = msg;
            this.rec = rec;
        }
    }

    static synchronized ChangeRecord parse(String json) {
        if (json == null || json.isEmpty()) return null;
        ChangeRecord r = CACHE.get(json);
        if (r == null) {
            try {
                r = GSON.fromJson(json, ChangeRecord.class);
            } catch (RuntimeException e) {
                return null;
            }
            if (r != null) CACHE.put(json, r);
        }
        return r;
    }

    /** All changes in the chat that are applied and can still be undone, oldest first. */
    static List<Entry> applied(List<MessageEntity> list) {
        List<Entry> out = new ArrayList<>();
        if (list == null) return out;
        for (MessageEntity m : list) {
            if (!"tool".equals(m.role) || m.changeJson == null) continue;
            ChangeRecord r = parse(m.changeJson);
            if (r != null && r.canUndo()) out.add(new Entry(m, r));
        }
        return out;
    }
}
