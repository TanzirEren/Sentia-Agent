package com.sentia.ai.app.tools.file;

/** Explains why an Edit did not match, so the model can fix old_string instead of guessing. */
final class EditHints {
    private EditHints() {}

    static String notFound(String path, String text, String old) {
        StringBuilder sb = new StringBuilder("old_string was not found in " + path + ".");
        String[] oldLines = old.split("\n", -1);
        String[] lines = text.split("\n", -1);

        if (old.matches("(?s)^\\s*\\d+\\t.*")) {
            sb.append(" It looks like it starts with a line number from the Read output. Remove the line numbers and the tab.");
        }
        // same lines, different spaces or indentation
        int n = oldLines.length;
        for (int i = 0; i + n <= lines.length; i++) {
            boolean same = true;
            for (int k = 0; k < n && same; k++) same = lines[i + k].trim().equals(oldLines[k].trim());
            if (same) {
                sb.append(" The same text exists at lines ").append(i + 1).append('-').append(i + n)
                        .append(" but the spaces or indentation are different. Copy the exact text from Read.");
                return sb.toString();
            }
        }
        // closest line: the first non-empty line of old_string
        String key = "";
        for (String l : oldLines) {
            if (!l.trim().isEmpty()) {
                key = l.trim();
                break;
            }
        }
        if (!key.isEmpty()) {
            // the line that starts most like the first line of old_string
            int best = -1, bestLen = 0;
            for (int i = 0; i < lines.length; i++) {
                String t = lines[i].trim();
                int cp = 0;
                int lim = Math.min(t.length(), key.length());
                while (cp < lim && t.charAt(cp) == key.charAt(cp)) cp++;
                if (t.contains(key.length() > 30 ? key.substring(0, 30) : key)) cp = Math.max(cp, key.length());
                if (cp > bestLen) {
                    bestLen = cp;
                    best = i;
                }
            }
            if (best >= 0 && bestLen >= Math.max(3, Math.min(8, key.length() / 2))) {
                String shown = lines[best].length() > 160 ? lines[best].substring(0, 160) + "..." : lines[best];
                sb.append(" A similar line is at line ").append(best + 1).append(": ").append(shown)
                        .append("\nCheck the exact characters, then try again.");
                return sb.toString();
            }
        }
        sb.append(" Read the file again: it may have changed, or the text is different.");
        return sb.toString();
    }
}
