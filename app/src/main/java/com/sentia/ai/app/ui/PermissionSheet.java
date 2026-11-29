package com.sentia.ai.app.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sentia.ai.app.R;
import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.diff.DiffEngine;
import com.sentia.ai.app.diff.DiffRows;
import com.sentia.ai.app.permission.Decision;
import com.sentia.ai.app.permission.PermissionRequest;
import com.sentia.ai.app.util.Fmt;

import java.util.List;

/** The question "Allow this change?" with a preview of the diff. It cannot be dismissed without an answer. */
final class PermissionSheet {
    interface Listener {
        void onDecision(PermissionRequest request, Decision decision);
    }

    private static final int PREVIEW_ROWS = 80;

    private PermissionSheet() {}

    static BottomSheetDialog show(final Activity act, final PermissionRequest r, final long projectId, final Listener l) {
        final BottomSheetDialog d = new BottomSheetDialog(act);
        View v = LayoutInflater.from(act).inflate(R.layout.sheet_permission, null);
        d.setContentView(v);
        d.setCancelable(false);
        d.setCanceledOnTouchOutside(false);
        d.getBehavior().setDraggable(false);
        d.getBehavior().setSkipCollapsed(true);
        d.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);

        final Change ch = r.change;
        ((ImageView) v.findViewById(R.id.ivPermIcon)).setImageResource(iconFor(r.toolName));
        ((TextView) v.findViewById(R.id.tvPermTitle)).setText(ch != null && !ch.summary.isEmpty() ? ch.summary : r.toolName);
        TextView count = v.findViewById(R.id.tvPermCount);
        count.setText(r.total > 1 ? act.getString(R.string.perm_count, r.index, r.total) : "");

        TextView warn = v.findViewById(R.id.tvPermWarn);
        if (ch != null && ch.dangerous) {
            warn.setText(act.getString(R.string.perm_warn_big, ch.files));
            warn.setVisibility(View.VISIBLE);
        }

        TextView stats = v.findViewById(R.id.tvPermStats);
        View scroll = v.findViewById(R.id.scrollPermDiff);
        TextView diffText = v.findViewById(R.id.tvPermDiff);
        TextView full = v.findViewById(R.id.tvPermFull);
        if (ch != null && ch.hasTextDiff()) {
            DiffEngine.Result res = DiffEngine.diff(ch.before, ch.after);
            stats.setText(act.getString(R.string.diff_stats, res.added, res.removed));
            diffText.setText(preview(act, res));
            diffText.setTypeface(Typeface.MONOSPACE);
            scroll.setVisibility(View.VISIBLE);
            full.setVisibility(View.VISIBLE);
            full.setOnClickListener(x -> {
                Intent i = new Intent(act, DiffActivity.class);
                i.putExtra(DiffActivity.EXTRA_KEY, DiffHolder.put(ch));
                i.putExtra(DiffActivity.EXTRA_PROJECT, projectId);
                act.startActivity(i);
            });
        } else if (ch != null && (ch.files > 0 || ch.bytes > 0)) {
            stats.setText(act.getString(R.string.perm_files_info, Math.max(1, ch.files), Fmt.bytes(ch.bytes)));
        } else if (ch != null && !ch.path2.isEmpty()) {
            stats.setText(ch.path + "  \u2192  " + ch.path2);
        }

        v.findViewById(R.id.btnPermAllow).setOnClickListener(x -> {
            d.dismiss();
            l.onDecision(r, Decision.ALLOW_ONCE);
        });
        v.findViewById(R.id.btnPermDeny).setOnClickListener(x -> {
            d.dismiss();
            l.onDecision(r, Decision.deny(""));
        });
        TextView always = v.findViewById(R.id.btnPermAlways);
        if (ch == null || ch.dangerous) {
            always.setVisibility(View.GONE);
        } else {
            always.setText(act.getString(R.string.perm_always, r.toolName));
            always.setOnClickListener(x -> {
                d.dismiss();
                l.onDecision(r, Decision.ALWAYS);
            });
        }
        v.findViewById(R.id.btnPermReason).setOnClickListener(x -> askReason(act, d, r, l));
        d.show();
        return d;
    }

    private static void askReason(final Activity act, final BottomSheetDialog sheet, final PermissionRequest r, final Listener l) {
        View v = LayoutInflater.from(act).inflate(R.layout.dialog_name, null);
        final EditText et = v.findViewById(R.id.etName);
        et.setSaveEnabled(false);
        et.setHint(R.string.perm_reason_hint);
        new MaterialAlertDialogBuilder(act)
                .setTitle(R.string.perm_deny_reason)
                .setView(v)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.perm_deny, (dd, w) -> {
                    sheet.dismiss();
                    l.onDecision(r, Decision.deny(et.getText().toString().trim()));
                })
                .show();
    }

    private static int iconFor(String tool) {
        switch (tool) {
            case "Edit":
            case "MultiEdit":
                return R.drawable.ic_edit;
            case "Delete":
                return R.drawable.ic_trash;
            case "Move":
                return R.drawable.ic_move;
            case "Copy":
                return R.drawable.ic_duplicate;
            case "CreateDir":
                return R.drawable.ic_new_folder;
            default:
                return R.drawable.ic_new_file;
        }
    }

    /** The first lines of the diff, with red and green backgrounds. */
    private static CharSequence preview(Activity act, DiffEngine.Result res) {
        List<DiffRows.Row> rows = DiffRows.fold(DiffRows.unified(res, false), 2, null);
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int add = act.getColor(R.color.diff_add_bg), del = act.getColor(R.color.diff_del_bg);
        int n = 0;
        for (DiffRows.Row row : rows) {
            if (n++ >= PREVIEW_ROWS) {
                sb.append("  ... ").append(act.getString(R.string.perm_more_in_full)).append('\n');
                break;
            }
            String line;
            int color = 0;
            if (row.kind == DiffRows.FOLD) {
                line = "  ... " + row.foldCount + " ...";
            } else {
                char sign = row.kind == DiffRows.ADD ? '+' : row.kind == DiffRows.DEL ? '-' : ' ';
                String t = row.left.length() > 200 ? row.left.substring(0, 200) : row.left;
                line = sign + " " + t;
                color = row.kind == DiffRows.ADD ? add : row.kind == DiffRows.DEL ? del : 0;
            }
            int start = sb.length();
            sb.append(line).append('\n');
            if (color != 0) sb.setSpan(new BackgroundColorSpan(color), start, sb.length() - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }
}
