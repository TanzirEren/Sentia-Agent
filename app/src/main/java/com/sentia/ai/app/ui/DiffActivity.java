package com.sentia.ai.app.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sentia.ai.app.R;
import com.sentia.ai.app.agent.ToolContexts;
import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.change.CheckpointStore;
import com.sentia.ai.app.data.SettingsStore;
import com.sentia.ai.app.diff.DiffEngine;
import com.sentia.ai.app.diff.DiffRows;
import com.sentia.ai.app.workspace.WorkspaceManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Full screen diff of one change: unified or side by side, with word highlights and folded unchanged lines. */
public class DiffActivity extends AppCompatActivity {
    /** A change that is waiting for permission (kept in memory). */
    public static final String EXTRA_KEY = "key";
    /** A change that was done (kept in the undo store). */
    public static final String EXTRA_CHANGE = "change_id";
    public static final String EXTRA_PROJECT = "project_id";

    private static final int CONTEXT = 3;
    private static final int MAX_CHARS = 300;

    private TextView tvTitle, tvStats, tvNote, tvEmpty, tabUnified, tabSplit;
    private View pb;
    private RecyclerView rv;
    private DiffAdapter adapter;
    private SettingsStore settings;

    private DiffEngine.Result result;
    private List<DiffRows.Row> unified, split;
    private boolean splitMode;
    private final Set<Integer> expanded = new HashSet<>();
    private long projectId;
    private String path = "";
    private boolean fileOpenable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_diff);
        Bars.apply(this);
        settings = SettingsStore.get(this);
        projectId = getIntent().getLongExtra(EXTRA_PROJECT, 0);
        tvTitle = findViewById(R.id.tvDiffTitle);
        tvStats = findViewById(R.id.tvDiffStats);
        tvNote = findViewById(R.id.tvDiffNote);
        tvEmpty = findViewById(R.id.tvDiffEmpty);
        tabUnified = findViewById(R.id.tabUnified);
        tabSplit = findViewById(R.id.tabSplit);
        pb = findViewById(R.id.pbDiff);
        rv = findViewById(R.id.rvDiff);
        rv.setSaveEnabled(false);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new DiffAdapter(new DiffAdapter.Listener() {
            @Override
            public void onFold(int foldId) {
                expanded.add(foldId);
                render();
            }
        });
        rv.setAdapter(adapter);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        tabUnified.setOnClickListener(v -> setMode(false));
        tabSplit.setOnClickListener(v -> setMode(true));
        findViewById(R.id.btnDiffCopy).setOnClickListener(v -> copyDiff());
        findViewById(R.id.btnDiffOpen).setOnClickListener(v -> openFile());
        styleTabs();
        load();
    }

    private void load() {
        final String key = getIntent().getStringExtra(EXTRA_KEY);
        final String changeId = getIntent().getStringExtra(EXTRA_CHANGE);
        final boolean words = settings.diffWordHighlight();
        WorkspaceManager.run(() -> {
            String before = null, after = null, shownPath = "";
            boolean canOpen = true;
            if (key != null) {
                Change ch = DiffHolder.get(key);
                if (ch != null && ch.hasTextDiff()) {
                    before = ch.before;
                    after = ch.after;
                    shownPath = ch.path;
                    canOpen = !Change.DELETE.equals(ch.kind);
                }
            } else if (changeId != null && projectId != 0) {
                CheckpointStore store = ToolContexts.store(this, projectId);
                ChangeRecord rec = store.loadMeta(changeId);
                if (rec != null) {
                    shownPath = rec.path;
                    String[] t = store.loadDiffTexts(rec);
                    if (t != null) {
                        before = t[0];
                        after = t[1];
                    }
                    canOpen = !Change.DELETE.equals(rec.kind);
                }
            }
            final String fPath = shownPath;
            final boolean fOpen = canOpen;
            if (before == null || after == null) {
                WorkspaceManager.post(() -> showEmpty(fPath));
                return;
            }
            final DiffEngine.Result res = DiffEngine.diff(before, after);
            final List<DiffRows.Row> uni = DiffRows.unified(res, words);
            final List<DiffRows.Row> spl = DiffRows.sideBySide(res, words);
            WorkspaceManager.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                result = res;
                unified = uni;
                split = spl;
                path = fPath;
                fileOpenable = fOpen;
                pb.setVisibility(View.GONE);
                tvTitle.setText(fPath);
                tvStats.setText(getString(R.string.diff_stats, res.added, res.removed));
                tvNote.setText(res.coarse ? getString(R.string.diff_coarse) : "");
                if (res.isEmpty()) {
                    tvEmpty.setText(R.string.diff_no_change);
                    tvEmpty.setVisibility(View.VISIBLE);
                    return;
                }
                render();
            });
        });
    }

    private void showEmpty(String shownPath) {
        pb.setVisibility(View.GONE);
        tvTitle.setText(shownPath);
        tvEmpty.setText(R.string.diff_unavailable);
        tvEmpty.setVisibility(View.VISIBLE);
    }

    private void setMode(boolean split) {
        if (splitMode == split) return;
        splitMode = split;
        styleTabs();
        if (result != null && !result.isEmpty()) render();
    }

    private void styleTabs() {
        tabUnified.setBackgroundResource(!splitMode ? R.drawable.bg_chip_on : R.drawable.bg_chip_outline);
        tabUnified.setTextColor(getColor(!splitMode ? R.color.on_ink : R.color.ink));
        tabSplit.setBackgroundResource(splitMode ? R.drawable.bg_chip_on : R.drawable.bg_chip_outline);
        tabSplit.setTextColor(getColor(splitMode ? R.color.on_ink : R.color.ink));
    }

    /** Folds the unchanged lines, sets the list width to fit the longest line, and shows the rows. */
    private void render() {
        List<DiffRows.Row> base = splitMode ? split : unified;
        List<DiffRows.Row> rows = DiffRows.fold(base, CONTEXT, expanded);
        int longest = 0;
        for (DiffRows.Row r : rows) {
            if (r.kind == DiffRows.FOLD) continue;
            longest = Math.max(longest, Math.max(r.left.length(), r.right.length()));
        }
        longest = Math.min(longest, MAX_CHARS);
        Paint p = new Paint();
        p.setTypeface(Typeface.MONOSPACE);
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics()));
        float charW = p.measureText("M");
        float d = getResources().getDisplayMetrics().density;
        int screen = getResources().getDisplayMetrics().widthPixels;
        int width;
        if (splitMode) {
            width = Math.round(2 * (40 * d + longest * charW + 24 * d) + d);
        } else {
            width = Math.round(96 * d + longest * charW + 24 * d);
        }
        ViewGroup.LayoutParams lp = rv.getLayoutParams();
        lp.width = Math.max(screen, width);
        rv.setLayoutParams(lp);
        adapter.submit(rows, splitMode);
        tvEmpty.setVisibility(View.GONE);
    }

    private void copyDiff() {
        if (result == null) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("diff", DiffRows.text(result, CONTEXT)));
            Toast.makeText(this, R.string.diff_copied, Toast.LENGTH_SHORT).show();
        }
    }

    private void openFile() {
        if (path.isEmpty() || !fileOpenable || projectId == 0) {
            Toast.makeText(this, R.string.diff_cannot_open, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(this, EditorActivity.class);
        i.putExtra(EditorActivity.EXTRA_PROJECT, projectId);
        i.putExtra(EditorActivity.EXTRA_PATH, path);
        startActivity(i);
    }
}
