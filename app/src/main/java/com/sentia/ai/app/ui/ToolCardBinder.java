package com.sentia.ai.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.sentia.ai.app.R;
import com.sentia.ai.app.agent.HistoryBuilder;
import com.sentia.ai.app.change.Change;
import com.sentia.ai.app.change.ChangeRecord;
import com.sentia.ai.app.data.db.MessageEntity;
import com.sentia.ai.app.net.ToolCall;
import com.sentia.ai.app.tools.Tool;
import com.sentia.ai.app.tools.ToolRegistry;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Draws the tool cards of one assistant message: tool, short input, status, and details when opened. */
final class ToolCardBinder {
    private static final int SHOW_CHARS = 3000;

    private ToolCardBinder() {}

    /** What the buttons on a card do. Implemented by the chat screen. */
    interface Actions {
        void onDiff(MessageEntity toolMsg);

        void onUndo(MessageEntity toolMsg);

        void onOpenPath(String path);
    }

    /**
     * @param results saved results by call id
     * @param busy    true while the agent is running, so a call without result is "running", not "not run"
     * @param opened  ids of the calls whose details are open
     */
    static void bind(final Context ctx, LinearLayout container, MessageEntity m, final Map<String, MessageEntity> results,
                     final boolean busy, final Set<String> opened, final Set<String> waiting, final Actions actions) {
        final List<ToolCall> calls = HistoryBuilder.parseCalls(m.toolCallsJson);
        if (calls.isEmpty()) {
            container.setVisibility(View.GONE);
            return;
        }
        container.setVisibility(View.VISIBLE);
        LayoutInflater inf = LayoutInflater.from(ctx);
        while (container.getChildCount() < calls.size()) {
            container.addView(inf.inflate(R.layout.item_tool_card, container, false));
        }
        while (container.getChildCount() > calls.size()) {
            container.removeViewAt(container.getChildCount() - 1);
        }
        for (int i = 0; i < calls.size(); i++) {
            bindOne(ctx, container.getChildAt(i), calls.get(i), results.get(calls.get(i).id), busy, opened, waiting, actions);
        }
    }

    private static void bindOne(final Context ctx, final View card, final ToolCall call, final MessageEntity result, boolean busy,
                                final Set<String> opened, Set<String> waiting, final Actions actions) {
        card.setSaveFromParentEnabled(false);
        ImageView icon = card.findViewById(R.id.ivToolIcon);
        TextView name = card.findViewById(R.id.tvToolName);
        TextView summary = card.findViewById(R.id.tvToolSummary);
        ProgressBar pb = card.findViewById(R.id.pbTool);
        ImageView stIcon = card.findViewById(R.id.ivToolStatus);
        TextView stText = card.findViewById(R.id.tvToolStatus);
        ImageView chevron = card.findViewById(R.id.ivToolChevron);
        View body = card.findViewById(R.id.toolBody);

        name.setText(call.name);
        icon.setImageResource(iconFor(call.name));
        String args = call.argsJson == null ? "" : call.argsJson;
        String pretty = args;
        String sum = "";
        try {
            JSONObject in = new JSONObject(args.isEmpty() ? "{}" : args);
            pretty = in.toString(2);
            Tool t = ToolRegistry.get().find(call.name);
            if (t != null) sum = t.summary(in);
        } catch (JSONException e) {
            sum = ctx.getString(R.string.tool_bad_args);
        }
        summary.setText(sum);

        final ChangeRecord rec = result == null ? null : ChangeJson.parse(result.changeJson);
        if (result != null) {
            pb.setVisibility(View.GONE);
            stIcon.setVisibility(View.VISIBLE);
            if (rec != null && ChangeRecord.DENIED.equals(rec.status)) {
                stIcon.setImageResource(R.drawable.ic_alert);
                stIcon.setColorFilter(ctx.getColor(R.color.ink_muted));
                stText.setText(R.string.tool_denied);
            } else if (rec != null && ChangeRecord.UNDONE.equals(rec.status)) {
                stIcon.setImageResource(R.drawable.ic_undo);
                stIcon.setColorFilter(ctx.getColor(R.color.ink_muted));
                stText.setText(R.string.tool_undone);
            } else if (result.toolError) {
                stIcon.setImageResource(R.drawable.ic_alert);
                stIcon.setColorFilter(ctx.getColor(R.color.ink));
                stText.setText(R.string.tool_failed);
            } else {
                stIcon.setImageResource(R.drawable.ic_check);
                stIcon.setColorFilter(ctx.getColor(R.color.ink_muted));
                stText.setText(rec != null ? ctx.getString(R.string.tool_applied) : ctx.getString(R.string.tool_ms, result.toolMs));
            }
        } else if (call.id != null && waiting != null && waiting.contains(call.id)) {
            pb.setVisibility(View.GONE);
            stIcon.setVisibility(View.VISIBLE);
            stIcon.setImageResource(R.drawable.ic_shield);
            stIcon.setColorFilter(ctx.getColor(R.color.ink));
            stText.setText(R.string.tool_waiting);
        } else if (busy) {
            pb.setVisibility(View.VISIBLE);
            stIcon.setVisibility(View.GONE);
            stText.setText(R.string.tool_running);
        } else {
            pb.setVisibility(View.GONE);
            stIcon.setVisibility(View.VISIBLE);
            stIcon.setImageResource(R.drawable.ic_clock);
            stIcon.setColorFilter(ctx.getColor(R.color.ink_faint));
            stText.setText(R.string.tool_not_run);
        }

        // write tools: a row with the numbers and the buttons
        View changeRow = card.findViewById(R.id.toolChangeRow);
        if (rec != null) {
            changeRow.setVisibility(View.VISIBLE);
            TextView stat = card.findViewById(R.id.tvChangeStat);
            View btnDiff = card.findViewById(R.id.btnToolDiff);
            View btnUndo = card.findViewById(R.id.btnToolUndo);
            if (ChangeRecord.DENIED.equals(rec.status)) {
                stat.setText(rec.note.isEmpty() ? ctx.getString(R.string.tool_not_changed) : ctx.getString(R.string.tool_denied_note, rec.note));
            } else if (rec.diff || Change.WRITE.equals(rec.kind) || Change.EDIT.equals(rec.kind)) {
                stat.setText("+" + rec.added + "  \u2212" + rec.removed);
            } else if (rec.files > 0) {
                stat.setText(ctx.getString(R.string.perm_files_info, rec.files, com.sentia.ai.app.util.Fmt.bytes(rec.bytes)));
            } else {
                stat.setText(rec.path2.isEmpty() ? rec.path : rec.path + " \u2192 " + rec.path2);
            }
            btnDiff.setVisibility(rec.diff ? View.VISIBLE : View.GONE);
            btnDiff.setOnClickListener(v -> actions.onDiff(result));
            btnUndo.setVisibility(rec.canUndo() ? View.VISIBLE : View.GONE);
            btnUndo.setOnClickListener(v -> actions.onUndo(result));
            boolean openable = !ChangeRecord.DENIED.equals(rec.status) && !Change.DELETE.equals(rec.kind) && !ChangeRecord.UNDONE.equals(rec.status);
            if (openable) {
                final String target = rec.path2.isEmpty() ? rec.path : rec.path2;
                summary.setOnClickListener(v -> actions.onOpenPath(target));
            } else {
                summary.setOnClickListener(null);
                summary.setClickable(false);
            }
        } else {
            changeRow.setVisibility(View.GONE);
            summary.setOnClickListener(null);
            summary.setClickable(false);
        }

        final boolean open = call.id != null && opened.contains(call.id);
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        chevron.setRotation(open ? 180f : 0f);
        final String fPretty = pretty;
        final MessageEntity fResult = result;
        final Context fCtx = ctx;
        if (open) fillBody(fCtx, card, fPretty, fResult);
        card.findViewById(R.id.toolHeader).setOnClickListener(v -> {
            if (call.id == null) return;
            boolean nowOpen = !opened.contains(call.id);
            if (nowOpen) opened.add(call.id);
            else opened.remove(call.id);
            card.findViewById(R.id.toolBody).setVisibility(nowOpen ? View.VISIBLE : View.GONE);
            ((ImageView) card.findViewById(R.id.ivToolChevron)).setRotation(nowOpen ? 180f : 0f);
            if (nowOpen) fillBody(fCtx, card, fPretty, fResult);
        });
    }

    /** The details are built only for open cards. */
    private static void fillBody(Context ctx, View card, String input, MessageEntity result) {
        ((TextView) card.findViewById(R.id.tvToolIn)).setText(input);
        TextView tvOut = card.findViewById(R.id.tvToolOut);
        if (result == null) {
            tvOut.setText(R.string.tool_no_output);
            return;
        }
        String out = result.content == null ? "" : result.content;
        if (out.length() > SHOW_CHARS) out = out.substring(0, SHOW_CHARS) + "\n" + ctx.getString(R.string.tool_cut);
        tvOut.setText(out.isEmpty() ? ctx.getString(R.string.tool_no_output) : out);
    }

    private static int iconFor(String tool) {
        switch (tool) {
            case "Read":
                return R.drawable.ic_file_code;
            case "ListDir":
                return R.drawable.ic_folder;
            case "Glob":
            case "Grep":
                return R.drawable.ic_search;
            case "Edit":
            case "MultiEdit":
                return R.drawable.ic_edit;
            case "Write":
                return R.drawable.ic_new_file;
            case "Delete":
                return R.drawable.ic_trash;
            case "Move":
                return R.drawable.ic_move;
            case "Copy":
                return R.drawable.ic_duplicate;
            case "CreateDir":
                return R.drawable.ic_new_folder;
            default:
                return R.drawable.ic_workspace;
        }
    }
}
