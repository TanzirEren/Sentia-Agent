package com.sentia.ai.app.diff;

import java.util.ArrayList;
import java.util.List;

/** Finds which words changed inside a pair of changed lines. Used to highlight the exact change. */
public final class WordDiff {
    private static final int MAX_TOKENS = 600;

    private WordDiff() {}

    /** Result: character ranges [start, end) that changed, for the old line and for the new line. */
    public static final class Spans {
        public final int[] oldRanges;
        public final int[] newRanges;

        Spans(int[] o, int[] n) {
            oldRanges = o;
            newRanges = n;
        }
    }

    /** Returns null when the lines are too long to compare word by word. */
    public static Spans compare(String oldLine, String newLine) {
        List<int[]> ot = tokens(oldLine);
        List<int[]> nt = tokens(newLine);
        if (ot.size() > MAX_TOKENS || nt.size() > MAX_TOKENS) return null;
        String[] a = texts(oldLine, ot);
        String[] b = texts(newLine, nt);
        DiffEngine.Result r = DiffEngine.diffArrays(a, b);
        List<int[]> oldCh = new ArrayList<>();
        List<int[]> newCh = new ArrayList<>();
        int oi = 0, ni = 0;
        for (DiffEngine.Op op : r.ops) {
            if (op.type == DiffEngine.EQ) {
                oi++;
                ni++;
            } else if (op.type == DiffEngine.DEL) {
                addRange(oldCh, ot.get(oi));
                oi++;
            } else {
                addRange(newCh, nt.get(ni));
                ni++;
            }
        }
        return new Spans(flat(oldCh), flat(newCh));
    }

    private static void addRange(List<int[]> out, int[] t) {
        if (!out.isEmpty() && out.get(out.size() - 1)[1] == t[0]) {
            out.get(out.size() - 1)[1] = t[1];
        } else {
            out.add(new int[]{t[0], t[1]});
        }
    }

    private static int[] flat(List<int[]> l) {
        int[] out = new int[l.size() * 2];
        for (int i = 0; i < l.size(); i++) {
            out[2 * i] = l.get(i)[0];
            out[2 * i + 1] = l.get(i)[1];
        }
        return out;
    }

    private static String[] texts(String s, List<int[]> toks) {
        String[] out = new String[toks.size()];
        for (int i = 0; i < out.length; i++) out[i] = s.substring(toks.get(i)[0], toks.get(i)[1]);
        return out;
    }

    /** Words, runs of spaces, and single symbols. Returns [start, end) pairs. */
    private static List<int[]> tokens(String s) {
        List<int[]> out = new ArrayList<>();
        int i = 0, n = s.length();
        while (i < n) {
            int j = i + 1;
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '_') {
                while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
            } else if (Character.isWhitespace(c)) {
                while (j < n && Character.isWhitespace(s.charAt(j))) j++;
            }
            out.add(new int[]{i, j});
            i = j;
        }
        return out;
    }
}
