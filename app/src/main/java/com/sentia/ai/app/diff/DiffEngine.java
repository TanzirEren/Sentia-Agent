package com.sentia.ai.app.diff;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Line diff with the Myers algorithm. No library. Equal start and end lines are cut off first, so a small
 * edit in a big file is fast. A huge rewrite falls back to "all old lines removed, all new lines added".
 */
public final class DiffEngine {
    public static final int EQ = 0, ADD = 1, DEL = 2;
    /** The most edits Myers is asked to find. More than this is treated as a full rewrite. */
    public static final int MAX_D = 1500;
    public static final String NO_EOL = "\\ No newline at end of file";

    /** One line of the result. oldNo and newNo are 1-based, 0 when the line does not exist on that side. */
    public static final class Op {
        public final int type;
        public final String text;
        public final int oldNo;
        public final int newNo;

        Op(int type, String text, int oldNo, int newNo) {
            this.type = type;
            this.text = text;
            this.oldNo = oldNo;
            this.newNo = newNo;
        }
    }

    public static final class Result {
        public final List<Op> ops;
        public final int added;
        public final int removed;
        /** True when the diff was too big for Myers and is a plain replace-all. */
        public final boolean coarse;

        Result(List<Op> ops, int added, int removed, boolean coarse) {
            this.ops = ops;
            this.added = added;
            this.removed = removed;
            this.coarse = coarse;
        }

        public boolean isEmpty() {
            return added == 0 && removed == 0;
        }
    }

    private DiffEngine() {}

    /** Splits text into lines. "a\nb\n" gives [a, b]. A last line without newline gets a marker line after it. */
    public static String[] lines(String s) {
        if (s == null || s.isEmpty()) return new String[0];
        List<String> out = new ArrayList<>();
        int start = 0;
        int n = s.length();
        while (start < n) {
            int nl = s.indexOf('\n', start);
            if (nl < 0) {
                out.add(s.substring(start));
                out.add(NO_EOL);
                break;
            }
            out.add(s.substring(start, nl));
            start = nl + 1;
        }
        return out.toArray(new String[0]);
    }

    public static Result diff(String a, String b) {
        return diffArrays(lines(a), lines(b));
    }

    public static Result diffArrays(String[] a, String[] b) {
        // map lines to numbers so comparing is cheap
        Map<String, Integer> ids = new HashMap<>();
        int[] ai = new int[a.length];
        int[] bi = new int[b.length];
        for (int i = 0; i < a.length; i++) ai[i] = id(ids, a[i]);
        for (int i = 0; i < b.length; i++) bi[i] = id(ids, b[i]);

        int n = a.length, m = b.length;
        int pre = 0;
        while (pre < n && pre < m && ai[pre] == bi[pre]) pre++;
        int suf = 0;
        while (suf < n - pre && suf < m - pre && ai[n - 1 - suf] == bi[m - 1 - suf]) suf++;

        int[] ca = Arrays.copyOfRange(ai, pre, n - suf);
        int[] cb = Arrays.copyOfRange(bi, pre, m - suf);
        List<int[]> edits; // each: {type, indexInCore}
        boolean coarse = false;
        if (ca.length == 0 || cb.length == 0) {
            edits = trivial(ca.length, cb.length);
        } else {
            edits = myers(ca, cb);
            if (edits == null) {
                coarse = true;
                edits = trivial(ca.length, cb.length);
            }
        }

        List<Op> ops = new ArrayList<>();
        int oldNo = 0, newNo = 0, added = 0, removed = 0;
        for (int i = 0; i < pre; i++) ops.add(new Op(EQ, a[i], ++oldNo, ++newNo));
        for (int[] e : edits) {
            if (e[0] == EQ) {
                ops.add(new Op(EQ, a[pre + e[1]], ++oldNo, ++newNo));
            } else if (e[0] == DEL) {
                ops.add(new Op(DEL, a[pre + e[1]], ++oldNo, 0));
                removed++;
            } else {
                ops.add(new Op(ADD, b[pre + e[1]], 0, ++newNo));
                added++;
            }
        }
        for (int i = 0; i < suf; i++) ops.add(new Op(EQ, a[n - suf + i], ++oldNo, ++newNo));
        return new Result(ops, added, removed, coarse);
    }

    private static int id(Map<String, Integer> ids, String s) {
        Integer v = ids.get(s);
        if (v == null) {
            v = ids.size();
            ids.put(s, v);
        }
        return v;
    }

    /** All old lines removed, then all new lines added. Index in e[1] is the index inside its own side. */
    private static List<int[]> trivial(int n, int m) {
        List<int[]> out = new ArrayList<>(n + m);
        for (int i = 0; i < n; i++) out.add(new int[]{DEL, i});
        for (int j = 0; j < m; j++) out.add(new int[]{ADD, j});
        return out;
    }

    /** Returns the edit script, or null when more than MAX_D edits are needed. */
    private static List<int[]> myers(int[] a, int[] b) {
        int n = a.length, m = b.length;
        int max = Math.min(n + m, MAX_D);
        int off = max + 1;
        int[] v = new int[2 * max + 3];
        List<int[]> trace = new ArrayList<>();
        int foundD = -1;
        outer:
        for (int d = 0; d <= max; d++) {
            // snapshot of v before this round, only the part that can be read later
            trace.add(Arrays.copyOfRange(v, off - d - 1, off + d + 2));
            for (int k = -d; k <= d; k += 2) {
                int x;
                if (k == -d || (k != d && v[off + k - 1] < v[off + k + 1])) x = v[off + k + 1];
                else x = v[off + k - 1] + 1;
                int y = x - k;
                while (x < n && y < m && a[x] == b[y]) {
                    x++;
                    y++;
                }
                v[off + k] = x;
                if (x >= n && y >= m) {
                    foundD = d;
                    break outer;
                }
            }
        }
        if (foundD < 0) return null;

        List<int[]> rev = new ArrayList<>();
        int x = n, y = m;
        for (int d = foundD; d >= 0; d--) {
            int[] snap = trace.get(d);
            int k = x - y;
            int prevK;
            if (k == -d || (k != d && snap[k - 1 + d + 1] < snap[k + 1 + d + 1])) prevK = k + 1;
            else prevK = k - 1;
            int prevX = d == 0 ? 0 : snap[prevK + d + 1];
            int prevY = prevX - prevK;
            if (d == 0) {
                prevX = 0;
                prevY = 0;
            }
            while (x > prevX && y > prevY) {
                x--;
                y--;
                rev.add(new int[]{EQ, x});
            }
            if (d > 0) {
                if (x == prevX) {
                    rev.add(new int[]{ADD, prevY});
                } else {
                    rev.add(new int[]{DEL, prevX});
                }
            }
            x = prevX;
            y = prevY;
        }
        Collections.reverse(rev);
        return rev;
    }
}
