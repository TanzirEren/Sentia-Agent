package com.sentia.ai.app.ui;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sentia.ai.app.R;
import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.data.db.MessageEntity;
import com.sentia.ai.app.util.Fmt;

import java.util.ArrayList;
import java.util.List;

/** The list of files the AI changed in this chat, with Undo for each and for all. */
final class ChangesSheet {
    interface Listener {
        void onDiff(MessageEntity toolMsg);

        void onUndo(MessageEntity toolMsg);

        void onUndoAll(List<MessageEntity> toolMsgs);
    }

    private ChangesSheet() {}

    /** Short text for the chip: "3 changes  +24 -5". */
    static String chipText(Activity act, List<ChangeJson.Entry> entries) {
        int add = 0, del = 0;
        for (ChangeJson.Entry e : entries) {
            add += e.rec.added;
            del += e.rec.removed;
        }
        return act.getString(R.string.changes_chip, entries.size(), add, del);
    }

    static void show(final Activity act, final List<ChangeJson.Entry> entries, final Listener l) {
        final BottomSheetDialog d = new BottomSheetDialog(act);
        View v = LayoutInflater.from(act).inflate(R.layout.sheet_changes, null);
        d.setContentView(v);
        ((TextView) v.findViewById(R.id.tvChangesTitle)).setText(act.getString(R.string.changes_title, entries.size()));
        LinearLayout list = v.findViewById(R.id.changesList);
        // newest first
        for (int i = entries.size() - 1; i >= 0; i--) {
            final ChangeJson.Entry e = entries.get(i);
            View row = LayoutInflater.from(act).inflate(R.layout.item_change, list, false);
            ((ImageView) row.findViewById(R.id.ivChangeIcon)).setImageResource(iconFor(e.rec));
            TextView path = row.findViewById(R.id.tvChangePath);
            path.setText(Change.MOVE.equals(e.rec.kind) || Change.COPY.equals(e.rec.kind)
                    ? e.rec.path + " \u2192 " + e.rec.path2 : e.rec.path);
            ((TextView) row.findViewById(R.id.tvChangeInfo)).setText(info(act, e.rec));
            View text = row.findViewById(R.id.changeText);
            if (e.rec.diff) {
                text.setOnClickListener(x -> {
                    d.dismiss();
                    l.onDiff(e.msg);
                });
            }
            ((ImageButton) row.findViewById(R.id.btnChangeUndo)).setOnClickListener(x -> {
                d.dismiss();
                l.onUndo(e.msg);
            });
            list.addView(row);
        }
        if (entries.size() > 6) {
            android.view.ViewGroup.LayoutParams lp = ((View) list.getParent()).getLayoutParams();
            lp.height = Math.round(360 * act.getResources().getDisplayMetrics().density);
            ((View) list.getParent()).setLayoutParams(lp);
        }
        v.findViewById(R.id.btnUndoAll).setOnClickListener(x -> {
            new MaterialAlertDialogBuilder(act)
                    .setTitle(R.string.changes_undo_all)
                    .setMessage(act.getString(R.string.changes_undo_all_msg, entries.size()))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.changes_undo_all, (dd, w) -> {
                        d.dismiss();
                        List<MessageEntity> msgs = new ArrayList<>();
                        for (ChangeJson.Entry e : entries) msgs.add(e.msg);
                        l.onUndoAll(msgs);
                    })
                    .show();
        });
        d.show();
    }

    private static int iconFor(ChangeRecord r) {
        switch (r.kind) {
            case Change.DELETE:
                return R.drawable.ic_trash;
            case Change.MOVE:
                return R.drawable.ic_move;
            case Change.COPY:
                return R.drawable.ic_duplicate;
            case Change.MKDIR:
                return R.drawable.ic_new_folder;
            case Change.WRITE:
                return r.isNew ? R.drawable.ic_new_file : R.drawable.ic_edit;
            default:
                return R.drawable.ic_edit;
        }
    }

    static String info(Activity act, ChangeRecord r) {
        if (r.diff || Change.WRITE.equals(r.kind) || Change.EDIT.equals(r.kind)) {
            return r.tool + "  +" + r.added + " \u2212" + r.removed;
        }
        if (r.files > 0) return r.tool + "  " + act.getString(R.string.perm_files_info, r.files, Fmt.bytes(r.bytes));
        return r.tool;
    }
}
