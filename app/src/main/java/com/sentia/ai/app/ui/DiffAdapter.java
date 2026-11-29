package com.sentia.ai.app.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.sentia.ai.app.R;
import com.sentia.ai.app.diff.DiffRows;

import java.util.ArrayList;
import java.util.List;

/** Draws diff rows, unified or side by side. The width of the list is set by the screen to fit the longest line. */
final class DiffAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    interface Listener {
        void onFold(int foldId);
    }

    private static final int T_UNI = 0, T_SPLIT = 1, T_FOLD = 2;

    private final Listener listener;
    private List<DiffRows.Row> rows = new ArrayList<>();
    private boolean split;

    DiffAdapter(Listener l) {
        listener = l;
    }

    void submit(List<DiffRows.Row> r, boolean split) {
        this.rows = r;
        this.split = split;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    @Override
    public int getItemViewType(int position) {
        if (rows.get(position).kind == DiffRows.FOLD) return T_FOLD;
        return split ? T_SPLIT : T_UNI;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == T_FOLD) return new Fold(inf.inflate(R.layout.item_diff_fold, parent, false));
        if (viewType == T_SPLIT) return new Split(inf.inflate(R.layout.item_diff_split, parent, false));
        return new Uni(inf.inflate(R.layout.item_diff_unified, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int position) {
        final DiffRows.Row row = rows.get(position);
        Context c = h.itemView.getContext();
        int add = c.getColor(R.color.diff_add_bg), del = c.getColor(R.color.diff_del_bg);
        int addW = c.getColor(R.color.diff_add_word), delW = c.getColor(R.color.diff_del_word);
        if (h instanceof Fold) {
            TextView t = ((Fold) h).text;
            t.setText(c.getString(R.string.diff_fold, row.foldCount));
            t.setOnClickListener(v -> listener.onFold(row.foldId));
        } else if (h instanceof Uni) {
            Uni u = (Uni) h;
            boolean isAdd = row.kind == DiffRows.ADD, isDel = row.kind == DiffRows.DEL;
            u.noOld.setText(row.leftNo > 0 && !isAdd ? String.valueOf(row.leftNo) : "");
            u.noNew.setText(row.rightNo > 0 && !isDel ? String.valueOf(row.rightNo) : "");
            u.sign.setText(isAdd ? "+" : isDel ? "\u2212" : "");
            u.sign.setTextColor(c.getColor(isAdd ? R.color.diff_add_text : R.color.diff_del_text));
            u.root.setBackgroundColor(isAdd ? add : isDel ? del : Color.TRANSPARENT);
            u.text.setText(spanned(row.left, row.leftSpans, isAdd ? addW : delW));
        } else {
            Split s = (Split) h;
            boolean hasL = row.kind != DiffRows.ADD, hasR = row.kind != DiffRows.DEL;
            s.lNo.setText(hasL && row.leftNo > 0 ? String.valueOf(row.leftNo) : "");
            s.rNo.setText(hasR && row.rightNo > 0 ? String.valueOf(row.rightNo) : "");
            s.lText.setText(hasL ? spanned(row.left, row.leftSpans, delW) : "");
            s.rText.setText(hasR ? spanned(row.right, row.rightSpans, addW) : "");
            boolean leftChanged = row.kind == DiffRows.DEL || row.kind == DiffRows.CHANGE;
            boolean rightChanged = row.kind == DiffRows.ADD || row.kind == DiffRows.CHANGE;
            s.left.setBackgroundColor(leftChanged ? del : Color.TRANSPARENT);
            s.right.setBackgroundColor(rightChanged ? add : Color.TRANSPARENT);
        }
    }

    private static CharSequence spanned(String text, int[] spans, int color) {
        if (text == null) return "";
        if (text.length() > 400) text = text.substring(0, 400);
        if (spans == null || spans.length == 0) return text;
        SpannableString s = new SpannableString(text);
        for (int i = 0; i + 1 < spans.length; i += 2) {
            int a = Math.min(spans[i], text.length()), b = Math.min(spans[i + 1], text.length());
            if (a < b) s.setSpan(new BackgroundColorSpan(color), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return s;
    }

    static final class Uni extends RecyclerView.ViewHolder {
        final View root;
        final TextView noOld, noNew, sign, text;

        Uni(View v) {
            super(v);
            root = v.findViewById(R.id.diffRow);
            noOld = v.findViewById(R.id.tvNoOld);
            noNew = v.findViewById(R.id.tvNoNew);
            sign = v.findViewById(R.id.tvSign);
            text = v.findViewById(R.id.tvText);
        }
    }

    static final class Split extends RecyclerView.ViewHolder {
        final View left, right;
        final TextView lNo, lText, rNo, rText;

        Split(View v) {
            super(v);
            left = v.findViewById(R.id.leftSide);
            right = v.findViewById(R.id.rightSide);
            lNo = v.findViewById(R.id.tvLNo);
            lText = v.findViewById(R.id.tvLText);
            rNo = v.findViewById(R.id.tvRNo);
            rText = v.findViewById(R.id.tvRText);
        }
    }

    static final class Fold extends RecyclerView.ViewHolder {
        final TextView text;

        Fold(View v) {
            super(v);
            text = v.findViewById(R.id.tvFold);
        }
    }
}
