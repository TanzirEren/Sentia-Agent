package com.sentia.ai.app.permission;

import java.util.List;

/** Where the saved rules live. The phone uses SharedPreferences; tests use memory. */
public interface RuleStore {
    List<Rule> load();

    void save(List<Rule> rules);
}
