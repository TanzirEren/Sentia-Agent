package com.sentia.ai.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.sentia.ai.app.permission.PermissionManager;
import com.sentia.ai.app.permission.Rule;
import com.sentia.ai.app.permission.RuleStore;

import java.util.ArrayList;
import java.util.List;

/** Saves the "always allow" rules in SharedPreferences, and gives one PermissionManager for the whole app. */
public final class PermissionStore implements RuleStore {
    private static PermissionManager manager;

    private final SharedPreferences p;
    private final Gson gson = new Gson();

    private PermissionStore(Context c) {
        p = c.getApplicationContext().getSharedPreferences("sentia_permissions", Context.MODE_PRIVATE);
    }

    public static synchronized PermissionManager manager(Context c) {
        if (manager == null) manager = new PermissionManager(new PermissionStore(c));
        return manager;
    }

    @Override
    public List<Rule> load() {
        try {
            List<Rule> l = gson.fromJson(p.getString("rules", "[]"), new TypeToken<List<Rule>>() {}.getType());
            return l == null ? new ArrayList<Rule>() : l;
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }

    @Override
    public void save(List<Rule> rules) {
        p.edit().putString("rules", gson.toJson(rules)).apply();
    }
}
