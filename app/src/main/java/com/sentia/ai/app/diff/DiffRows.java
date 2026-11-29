package com.sentia.ai.app.diff;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Turns a diff result into rows for the screen (unified, side by side) and into plain text. */
public final class DiffRows {
    public static final int CTX = 0, ADD = 1, DEL = 2, CHANGE = 3, FOLD = 4;

    /** One row. For unified rows only left is used. For side by side, left is old and right is new. */
    public static final class Row {
        public int kind;
        public String left = "", right = "";
        public int leftNo, rightNo;
        /** Character ranges to highlight, pairs of start and end. Null when none. */
        public int[] leftSpans, rightSpans;
        /** FOLD rows: how many lines are hidden, and the id (index of the first hidden row). */
        public int foldCount, foldId;
    }

    private DiffRows() {}

    /** Unified: one row per line, "+" and "-" lines. Pairs of changed lines get word highlights. */
    public static List<Row> unified(DiffEngine.Result r, boolean words) {
        List<Row> rows = new ArrayList<>();
        List<DiffEngine.Op> ops = r.ops;
        int i = 0;
        while (i < ops.size()) {
            DiffEngine.Op op = ops.get(i);
            if (op.type == DiffEngine.EQ) {
                Row row = new Row();
                row.kind = CTX;
                row.left = op.text;
                row.leftNo = op.oldNo;
                row.rightNo = op.newNo;
                rows.add(row);
                i++;
                continue;
            }
            int j = i;
            List<DiffEngine.Op> dels = new ArrayList<>();
            List<DiffEngine.Op> adds = new ArrayList<>();
            while (j < ops.size() && ops.get(j).type != DiffEngine.EQ) {
                if (ops.get(j).type == DiffEngine.DEL) dels.add(ops.get(j));
                else adds.add(ops.get(j));
                j++;
            }
            WordDiff.Spans[] spans = pairSpans(dels, adds, words);
            for (int k = 0; k < dels.size(); k++) {
                Row row = new Row();
                row.kind = DEL;
                row.left = dels.get(k).text;
                row.leftNo = dels.get(k).oldNo;
                if (spans != null && k < spans.length && spans[k] != null) row.leftSpans = spans[k].oldRanges;
                rows.add(row);
            }
            for (int k = 0; k < adds.size(); k++) {
                Row row = new Row();
                row.kind = ADD;
                row.left = adds.get(k).text;
                row.rightNo = adds.get(k).newNo;
                if (spans != null && k < spans.length && spans[k] != null) row.leftSpans = spans[k].newRanges;
                rows.add(row);
            }
            i = j;
        }
        return rows;
    }

    /** Side by side: old on the left, new on the right. Removed and added blocks are lined up in order. */
    public static List<Row> sideBySide(DiffEngine.Result r, boolean words) {
        List<Row> rows = new ArrayList<>();
        List<DiffEngine.Op> ops = r.ops;
        int i = 0;
        while (i < ops.size()) {
            DiffEngine.Op op = ops.get(i);
            if (op.type == DiffEngine.EQ) {
                Row row = new Row();
                row.kind = CTX;
                row.left = op.text;
                row.right = op.text;
                row.leftNo = op.oldNo;
                row.rightNo = op.newNo;
                rows.add(row);
                i++;
                continue;
            }
            int j = i;
            List<DiffEngine.Op> dels = new ArrayList<>();
            List<DiffEngine.Op> adds = new ArrayList<>();
            while (j < ops.size() && ops.get(j).type != DiffEngine.EQ) {
                if (ops.get(j).type == DiffEngine.DEL) dels.add(ops.get(j));
                else adds.add(ops.get(j));
                j++;
            }
            WordDiff.Spans[] spans = pairSpans(dels, adds, words);
            int count = Math.max(dels.size(), adds.size());
            for (int k = 0; k < count; k++) {
                Row row = new Row();
                boolean hasL = k < dels.size(), hasR = k < adds.size();
                row.kind = hasL && hasR ? CHANGE : (hasL ? DEL : ADD);
                if (hasL) {
                    row.left = dels.get(k).text;
                    row.leftNo = dels.get(k).oldNo;
                }
                if (hasR) {
                    row.right = adds.get(k).text;
                    row.rightNo = adds.get(k).newNo;
                }
                if (hasL && hasR && spans != null && spans[k] != null) {
                    row.leftSpans = spans[k].oldRanges;
                    row.rightSpans = spans[k].newRanges;
                }
                rows.add(row);
            }
            i = j;
        }
        return rows;
    }

    /** Word highlights for the k-th removed line and the k-th added line, when both exist. */
    private static WordDiff.Spans[] pairSpans(List<DiffEngine.Op> dels, List<DiffEngine.Op> adds, boolean words) {
        if (!words) return null;
        int n = Math.min(dels.size(), adds.size());
        if (n == 0 || n > 200) return null;
        WordDiff.Spans[] out = new WordDiff.Spans[n];
        for (int k = 0; k < n; k++) out[k] = WordDiff.compare(dels.get(k).text, adds.get(k).text);
        return out;
    }

    /**
     * Hides long runs of unchanged rows and puts a FOLD row in their place. context rows are kept next to each change.
     * A fold whose id is in expanded stays open.
     */
    public static List<Row> fold(List<Row> rows, int context, Set<Integer> expanded) {
        int n = rows.size();
        boolean[] keep = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (rows.get(i).kind != CTX) {
                for (int k = Math.max(0, i - context); k <= Math.min(n - 1, i + context); k++) keep[k] = true;
            }
        }
        List<Row> out = new ArrayList<>();
        int i = 0;
        while (i < n) {
            if (keep[i]) {
                out.add(rows.get(i));
                i++;
                continue;
            }
            int j = i;
            while (j < n && !keep[j]) j++;
            int count = j - i;
            if (expanded != null && expanded.contains(i) || count <= 2) {
                for (int k = i; k < j; k++) out.add(rows.get(k));
            } else {
                Row f = new Row();
                f.kind = FOLD;
                f.foldCount = count;
                f.foldId = i;
                out.add(f);
            }
            i = j;
        }
        return out;
    }

    /** Plain text diff in the usual "+" and "-" style. Used for copy and for model-friendly output. */
    public static String text(DiffEngine.Result r, int context) {
        List<Row> rows = unified(r, false);
        StringBuilder sb = new StringBuilder();
        for (Row row : fold(rows, context, null)) {
            if (row.kind == FOLD) {
                sb.append("  ... ").append(row.foldCount).append(" unchanged lines ...\n");
            } else {
                char sign = row.kind == ADD ? '+' : row.kind == DEL ? '-' : ' ';
                sb.append(sign).append(row.left).append('\n');
            }
        }
        return sb.toString();
    }
}
