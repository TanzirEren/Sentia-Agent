package com.sentia.ai.app.permission;

import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.tools.Tool;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** Decides whether a change needs a question, using the mode and the saved "always" rules. */
public final class PermissionManager {
    public enum Verdict { ALLOW, ASK, DENY }

    public static final class Result {
        public final Verdict verdict;
        public final String reason;

        Result(Verdict v, String r) {
            verdict = v;
            reason = r;
        }
    }

    /** Tools that Accept edits mode lets through. Delete and Move are not here. */
    private static final Set<String> EDIT_TOOLS = new HashSet<>(Arrays.asList("Write", "Edit", "MultiEdit", "CreateDir", "Copy"));

    private final RuleStore store;
    private List<Rule> rules;

    public PermissionManager(RuleStore store) {
        this.store = store;
    }

    private List<Rule> loaded() {
        if (rules == null) {
            List<Rule> l = store.load();
            rules = l == null ? new ArrayList<Rule>() : new ArrayList<>(l);
        }
        return rules;
    }

    public synchronized Result evaluate(Mode mode, Tool tool, Change change, long projectId) {
        if (!tool.writes()) return new Result(Verdict.ALLOW, "");
        if (mode == Mode.READ_ONLY) {
            return new Result(Verdict.DENY, "Read-only mode is on. The user has not allowed changes to files.");
        }
        // big deletes always ask, whatever the rules say
        if (change != null && change.dangerous) return new Result(Verdict.ASK, "");
        if (hasRule(projectId, tool.name())) return new Result(Verdict.ALLOW, "");
        if (mode == Mode.ACCEPT_EDITS && EDIT_TOOLS.contains(tool.name())) return new Result(Verdict.ALLOW, "");
        return new Result(Verdict.ASK, "");
    }

    public synchronized boolean hasRule(long projectId, String tool) {
        for (Rule r : loaded()) if (r.projectId == projectId && r.tool.equals(tool)) return true;
        return false;
    }

    public synchronized void addRule(long projectId, String projectName, String tool) {
        if (hasRule(projectId, tool)) return;
        loaded().add(new Rule(projectId, projectName, tool));
        store.save(loaded());
    }

    public synchronized List<Rule> rules() {
        return new ArrayList<>(loaded());
    }

    public synchronized void remove(long projectId, String tool) {
        Iterator<Rule> it = loaded().iterator();
        boolean changed = false;
        while (it.hasNext()) {
            Rule r = it.next();
            if (r.projectId == projectId && r.tool.equals(tool)) {
                it.remove();
                changed = true;
            }
        }
        if (changed) store.save(loaded());
    }

    public synchronized void clearAll() {
        loaded().clear();
        store.save(loaded());
    }
}
