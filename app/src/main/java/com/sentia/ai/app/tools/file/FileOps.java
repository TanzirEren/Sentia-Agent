package com.sentia.ai.app.tools.file;

import com.sentia.ai.app.tools.ToolException;
import com.sentia.ai.app.workspace.FileKinds;
import com.sentia.ai.app.workspace.WorkspaceFs;
import com.sentia.ai.app.workspace.WsEntry;
import com.sentia.ai.app.workspace.WsException;

import org.json.JSONObject;

import java.util.Locale;

/** Small helpers shared by the write tools. */
final class FileOps {
    private FileOps() {}

    /** A required text parameter. */
    static String required(JSONObject in, String key) throws ToolException {
        String v = in.optString(key, "").trim();
        if (v.isEmpty()) throw new ToolException("Missing parameter: " + key);
        return v;
    }

    /** A clean path inside the workspace. The root itself is refused. */
    static String path(JSONObject in, String key) throws ToolException, WsException {
        String n = WorkspaceFs.normalize(required(in, key));
        if (n.isEmpty()) throw new ToolException("The workspace root cannot be used here. Give a path inside it.");
        return n;
    }

    /** Version control data and Sentia's own folder are never written by the AI. */
    static void protect(String rel) throws ToolException {
        for (String seg : rel.split("/")) {
            if (seg.equals(".git") || seg.equals(".sentia")) {
                throw new ToolException("This path is protected and cannot be changed by the AI: " + rel);
            }
        }
    }

    static String lf(String s) {
        return s == null ? "" : s.replace("\r\n", "\n");
    }

    /** The top-most folder that does not exist yet on the way to path, or null when the parent exists. */
    static String createdDir(WorkspaceFs fs, String path) throws WsException {
        String parent = WorkspaceFs.parentOf(path);
        String top = null;
        while (!parent.isEmpty()) {
            WsEntry e = fs.stat(parent);
            if (e != null) break;
            top = parent;
            parent = WorkspaceFs.parentOf(parent);
        }
        return top;
    }

    static int countOccurrences(String text, String part) {
        int n = 0, from = 0;
        while (true) {
            int i = text.indexOf(part, from);
            if (i < 0) return n;
            n++;
            from = i + part.length();
        }
    }

    /** 1-based line number of a character position. */
    static int lineOf(String text, int index) {
        int line = 1;
        for (int i = 0; i < index && i < text.length(); i++) if (text.charAt(i) == '\n') line++;
        return line;
    }

    /** A few numbered lines of text around a line, in the same style as the Read tool. */
    static String snippet(String text, int firstLine, int lastLine, int context) {
        String[] lines = text.split("\n", -1);
        int from = Math.max(1, firstLine - context);
        int to = Math.min(lines.length, Math.max(firstLine, lastLine) + context);
        if (to - from > 30) to = from + 30;
        StringBuilder sb = new StringBuilder();
        for (int i = from; i <= to; i++) sb.append(String.format(Locale.US, "%6d\t", i)).append(lines[i - 1]).append('\n');
        return sb.toString().replaceAll("\n$", "");
    }

    /** JSON and XML must stay valid. Returns a warning for the model, or an empty string. */
    static String postCheck(String path, String text) {
        if (text == null || text.length() > 1024 * 1024) return "";
        String ext = FileKinds.ext(path);
        try {
            if (ext.equals("json")) {
                String t = text.trim();
                if (t.startsWith("[")) new org.json.JSONArray(t);
                else new JSONObject(t);
            } else if (ext.equals("xml") || ext.equals("svg")) {
                javax.xml.parsers.DocumentBuilderFactory f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
                javax.xml.parsers.DocumentBuilder b = f.newDocumentBuilder();
                b.setErrorHandler(null);
                b.parse(new org.xml.sax.InputSource(new java.io.StringReader(text)));
            }
        } catch (Exception e) {
            String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().replace('\n', ' ');
            if (m.length() > 200) m = m.substring(0, 200);
            return "\nWARNING: the file is now not valid " + ext.toUpperCase(Locale.ROOT) + " (" + m + "). Fix it with another edit.";
        }
        return "";
    }
}
