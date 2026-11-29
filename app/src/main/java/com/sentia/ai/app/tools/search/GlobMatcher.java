package com.sentia.ai.app.tools.search;

import java.util.regex.Pattern;

/** Turns a glob such as src/**&#47;*.java into a regular expression. */
public final class GlobMatcher {
    private final Pattern pattern;
    private final boolean nameOnly;

    private GlobMatcher(Pattern p, boolean nameOnly) {
        this.pattern = p;
        this.nameOnly = nameOnly;
    }

    /**
     * A pattern without "/" (like *.java) is matched against the file name at any depth.
     * Otherwise it is matched against the whole relative path. ** crosses folders, * does not.
     */
    public static GlobMatcher compile(String glob) {
        String g = glob.trim().replace('\\', '/');
        while (g.startsWith("./")) g = g.substring(2);
        boolean nameOnly = g.indexOf('/') < 0;
        StringBuilder re = new StringBuilder();
        int braces = 0;
        for (int i = 0; i < g.length(); i++) {
            char c = g.charAt(i);
            switch (c) {
                case '*':
                    if (i + 1 < g.length() && g.charAt(i + 1) == '*') {
                        i++;
                        if (i + 1 < g.length() && g.charAt(i + 1) == '/') {
                            i++;
                            re.append("(?:.*/)?");
                        } else {
                            re.append(".*");
                        }
                    } else {
                        re.append("[^/]*");
                    }
                    break;
                case '?':
                    re.append("[^/]");
                    break;
                case '{':
                    braces++;
                    re.append("(?:");
                    break;
                case '}':
                    if (braces > 0) {
                        braces--;
                        re.append(')');
                    } else {
                        re.append("\\}");
                    }
                    break;
                case ',':
                    re.append(braces > 0 ? "|" : ",");
                    break;
                case '.': case '(': case ')': case '+': case '|': case '^': case '$': case '@': case '%': case '[': case ']':
                    re.append('\\').append(c);
                    break;
                default:
                    re.append(c);
            }
        }
        while (braces-- > 0) re.append(')');
        return new GlobMatcher(Pattern.compile("^" + re + "$"), nameOnly);
    }

    public boolean matches(String relPath) {
        String target = nameOnly ? relPath.substring(relPath.lastIndexOf('/') + 1) : relPath;
        return pattern.matcher(target).matches();
    }
}
